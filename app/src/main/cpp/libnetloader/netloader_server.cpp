#include "netloader_server.h"
#include "tcputil.h"
#include "utility.h"
#include "config.h"

#include <unistd.h>
#include <errno.h>

#include <stdio.h>
#include <string>
#include <string.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <mutex>
#include <condition_variable>
#include <thread>
#include <android/log.h>

using namespace std;
typedef NetLoaderClient::TerminalInfo TerminalInfo;
typedef NetLoaderClient::Bundle Bundle;
typedef NetLoaderClient::Package Package;
typedef NetLoaderClient::ComponentInfo ComponentInfo;

static bool read_to_null(int fd, string &s, int timeout = NETLOADER_TIMEOUT);

struct NetLoaderServer::PrivateData {
    std::string netloader_version, serial_no, model, release_version;

    std::mutex server_mutex;
    std::condition_variable server_cond;
    bool running;
    std::thread broadcast_thread, server_thread;

    int lfd;
};


NetLoaderServer::NetLoaderServer(const string &nv, const string &sn, const string &m,
                                 const string &rel) {
    d = new PrivateData;
    d->netloader_version = nv;
    d->serial_no = sn;
    d->model = m;
    d->release_version = rel;
    d->running = false;
}

NetLoaderServer::~NetLoaderServer() {
    stop();
    delete d;
}

bool NetLoaderServer::start() {
    unique_lock<mutex> l(d->server_mutex);
    if (d->running) return true;

    d->lfd = tcp_listen("5142", 0);
    if (d->lfd == -1) return false;

    d->running = true;
    d->broadcast_thread = thread(&NetLoaderServer::broadcast_main, this);
    d->server_thread = thread(&NetLoaderServer::server_main, this);
    l.unlock();
    return true;
}

void NetLoaderServer::stop() {
    unique_lock<mutex> l(d->server_mutex);
    if (!d->running) return;
    d->running = false;
    d->server_cond.notify_all();
    shutdown(d->lfd, SHUT_RDWR);
    thread b, s;
    b.swap(d->broadcast_thread);
    s.swap(d->server_thread);
    l.unlock();
    b.join();
    s.join();
}

bool NetLoaderServer::running() const {
    return d->running;
}

void NetLoaderServer::broadcast_main() {
    unique_lock<mutex> l(d->server_mutex);

    int udp;
    udp = socket(AF_INET, SOCK_DGRAM, 0);
    if (udp == -1) return; // failed to open socket

    CloseGuard cr(udp);

    int on = 1;
    if (setsockopt(udp, SOL_SOCKET, SO_BROADCAST, &on, sizeof(on)) == -1)
        return; // failed to enable broadcast
    string msg = d->netloader_version;
    msg += FS;
    msg += d->serial_no;
    msg += FS;
    msg += d->model;
    msg += FS;
    msg += d->release_version;
    msg += FS;

    struct sockaddr_in dest = {AF_INET, htons(5143), {INADDR_BROADCAST}};

    sendto(udp, msg.data(), msg.length(), 0, (const sockaddr *) &dest, sizeof(dest));
    while (d->running) {
        if (d->server_cond.wait_for(l, chrono::seconds(15)) == cv_status::timeout) {
            sendto(udp, msg.data(), msg.length(), 0, (const sockaddr *) &dest, sizeof(dest));
        }
    }
}

// read 0-terminated string from fd
// the string is returned with \0 stripped.
// return true in successful, false in case of failure
static bool read_to_null(int fd, string &s, int timeout) {
    s.clear();
    while (1) {
        char buffer[1024];
        ssize_t i, n;
        // peek into input queue
        n = tcp_peek(fd, buffer, sizeof(buffer), timeout);
        if (n <= 0) return false;

        for (i = 0; i < n && buffer[i]; i++); // scan for 0-bytes
        bool found = (i < n); // null-byte found
        // remove from input, including null byte
        if (tcp_recv(fd, buffer, i + found, 0) != i + found) {
            return false; // should never happen
        }
        s.append(buffer, buffer + i); // do not append null byte

        if (found) {
            __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "received cmd >> %s", s.c_str());
            return true;
        }
        if (s.length() > COMMAND_SIZE_LIMIT) return false; // someone tries to flood us with data.
    }
}

static void send_reply(int fd, const char *r) {
    __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "send reply >> %s", r);
    tcp_send(fd, r, strlen(r) + 1, NETLOADER_TIMEOUT); // send reply with null terminator
}


void NetLoaderServer::server_main() {
    unique_lock<mutex> l(d->server_mutex, defer_lock);

    while (l.lock(), d->running) {
        l.unlock();
        int fd = tcp_accept(d->lfd);
        if (fd == -1) break;

        CloseGuard cr(fd);

        string cmd;
        if (!read_to_null(fd, cmd)) continue;

        string result;
        if (cmd.compare(0, 4, "DLD:") == 0) {
            string filename = cmd.substr(4);
            string size, mask, user, group, type;
            if (!read_to_null(fd, size)
                || !read_to_null(fd, mask)
                || !read_to_null(fd, user)
                || !read_to_null(fd, group)
                || (read_to_null(fd, type, NETLOADER_OPT_TIMEOUT)
                    , (type != "F" && type != "P" && type != ""))) {
                result = "BADARGS";
            } else {

                class NetIO : public IO {
                    NetLoaderServer *server;
                    int fd;
                public:
                    NetIO(NetLoaderServer *s, int f) : server(s), fd(f) {}

                    ssize_t send(const void *buffer, ssize_t s) {
                        return tcp_send(fd, buffer, s, NETLOADER_TIMEOUT);
                    }

                    ssize_t receive(void *buffer, ssize_t s) {
                        if (!server->running()) return 0; // speed up stopping the server by signalling EOF
                        return tcp_recv(fd, buffer, s, NETLOADER_TIMEOUT);
                    }
                };

                // clean up provided path
                filename = normalizePath(filename);

                NetIO io(this, fd);
                result = sendFile(io,
                                  filename,
                                  strtoul(size.c_str(), 0, 10),
                                  strtoul(mask.c_str(), 0, 8),
                                  user, group, type == "F");
            }
        } else if (cmd == "RST:") {
            result = reset();
        } else if (cmd == "STP:") {
            char peer[46];
            unsigned short port;
            if (tcp_peername(fd, peer, sizeof(peer), &port) == 0
                && (!strcmp(peer, "127.0.0.1") || !strcmp(peer, "::1"))) {
                result = stopServer();
            }
        } else if (cmd == "VER:") {
            result = getNetLoaderVersion();
        } else if (cmd.compare(0, 4, "RTC:") == 0 && cmd.length() >= 19) {
            //RTC:MMDDhhmmYYYY.ss
            string t = cmd.substr(12, 4) + cmd.substr(4, 8) + cmd.substr(17, 2);
            result = setDateTime(t);
        } else if (cmd.compare(0, 4, "MSG:") == 0) {
            result = displayMessage(cmd.substr(4));
        } else if (cmd == "WHO:") {
            TerminalInfo info;
            result = getTerminalInfo(info);
            if (result == "OK") {
                result = info.netloaderVersion;
                result += FS;
                result += info.serialNumber;
                result += FS;
                result += info.model;
                result += FS;
                result += info.softwareRelease;
                result += FS;
                result += info.rootFSVersion;
                result += FS;

                result += info.partNumber + ";" + info.hwRevision;
                for (size_t i = 0; i < info.component.size(); i++) {
                    ComponentInfo &c = info.component[i];
                    result += GS;
                    result += c.name + ";" + c.version;
                }

                result += FS;
                result += info.discretionary;
                result += FS;
                result += info.keyStatus;
                result += FS;
                result += info.msrHTdesStatus;
                result += FS;
            }
        } else if (cmd == "WHO2:") {
            vector<Bundle> bundle;
            vector<Package> package;
            result = getSoftwareInfo(bundle, package);
            if (result == "OK") {
                result.clear();
                for (size_t i = 0; i < bundle.size(); i++) {
                    Bundle &b = bundle[i];
                    if (i) result += GS;
                    result += b.name + ";" + b.version + ";" + b.owner;
                }
                result += FS;
                for (size_t i = 0; i < package.size(); i++) {
                    Package &p = package[i];
                    if (i) result += GS;
                    result += p.name + ";" + p.version + ";" + p.bundle;
                }
                result += FS;
            }
        } else if (cmd == "ART:") {
            result = restartApplication();
        } else if (cmd == "ASP:") {
            result = stopApplication();
        }
        send_reply(fd, result.c_str());
    }
}

string NetLoaderServer::getNetLoaderVersion() {
    return d->netloader_version;
}

//string NetLoaderServer::stopServer()
//{
//   // run stop from separate thread to avoid deadlock
//   thread([this]{
//      stop();
//   }).detach();
//   return "OK";
//}

#if 0
int main()
{
   int r=netloaderSend("/tmp/foo2.txt","Hallo Welt!",11,"10.217.12.188");
   printf("%d\n",r);
   return 0;
}
#endif
