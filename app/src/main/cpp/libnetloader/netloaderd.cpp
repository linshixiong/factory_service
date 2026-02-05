#include "netloader_server.h"
#include "netloader.h"
#include "config.h"
#include "utility.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <sys/vfs.h>
#include <sys/time.h>
#include <unistd.h>
#include <mutex>
#include <condition_variable>
#include <android/log.h>

#define HAVE_WHITELIST 0

using namespace std;

class NetLoaderDaemon : public NetLoaderServer {
public:
    NetLoaderDaemon();

    string sendFile(IO &io,
                    const string &filename,
                    size_t size,
                    unsigned mask,
                    const string &user,
                    const string &group,
                    int type);

    string reset();

    string stopServer();

    //string getNetLoaderVersion() // use default
    string setDateTime(const string &datetime);

    string displayMessage(const string &message);

    string getTerminalInfo(TerminalInfo &info);

    string getSoftwareInfo(vector<Bundle> &bundles, vector<Package> &packages);

    string restartApplication();

    string stopApplication();
};

#if HAVE_WHITELIST
// directory white list for file download. Make sure, the path ends in '/'
static const char *whitelist[]={
   "/tmp/"
};
#endif

#define array_size(a) (sizeof(a)/sizeof(a[0]))


static string download_dir; // must end in '/'
static void (*terminfo_cb)(void *data,
                           enum NetLoaderTerminalInfo info_id,
                           char *info,
                           size_t size);

static mutex server_mutex;
static NetLoaderDaemon *server;

static void status_dummy(void *data, enum NetLoaderStatus status, const char *msg, int progress) {}

static enum NetLoaderInstallResult
install_dummy(void *data, const char **files) { return NETINST_OK; }

static void (*status_cb)(void *data,
                         enum NetLoaderStatus status,
                         const char *msg,
                         int progress) =status_dummy;

static enum NetLoaderInstallResult (*install_cb)(void *data, const char **files) =install_dummy;

static void *callback_data;

static string getInfo(enum NetLoaderTerminalInfo id) {
    char buffer[256];
    terminfo_cb(callback_data, id, buffer, sizeof(buffer));
    return buffer;
}

enum NetLoaderResult netloader_start(
        const char *download_d,
        void (*info_cb)(void *data,
                        enum NetLoaderTerminalInfo info_id,
                        char *info,
                        size_t size),
        void (*stat_cb)(void *data,
                        enum NetLoaderStatus status,
                        const char *msg,
                        int progress),
        enum NetLoaderInstallResult (*inst_cb)(void *data,
                                               const char **files),
        void *data
) {
    if (!download_d || !download_d[0] || !info_cb) return NETLD_ERROR;
    lock_guard<mutex> g(server_mutex);
    if (server) return NETLD_RUNNING;

    download_dir = download_d;
    if (download_dir.back() != '/') download_dir += '/';

    terminfo_cb = info_cb;
    status_cb = stat_cb ? stat_cb : status_dummy;
    install_cb = inst_cb ? inst_cb : install_dummy;
    callback_data = data;

    server = new NetLoaderDaemon();
    if (!server->start()) {
        NetLoaderClient cl("localhost");
        cl.stop();
        sleep(1); // give netloader some time to stop
        if (!server->start()) {
            return NETLD_ERROR;
        }
    }
    return NETLD_OK;
}

void netloader_stop() {
    lock_guard<mutex> g(server_mutex);
    if (server) {
        server->stop();
        delete server;
        server = 0;
    }
}

////////////////////////////////////////////////////////////////////////////////
////////////////////////////////////////////////////////////////////////////////
////////////////////////////////////////////////////////////////////////////////
////////////////////////////////////////////////////////////////////////////////

NetLoaderDaemon::NetLoaderDaemon()
        : NetLoaderServer(NETLOADER_VERSION,
                          getInfo(NETINFO_SERIAL),
                          getInfo(NETINFO_MODEL_NAME),
                          getInfo(NETINFO_SOFTWARE_VERSION)) {
}

string NetLoaderDaemon::sendFile(IO &io,
                                 const string &filename,
                                 size_t size,
                                 unsigned mask,
                                 const string &user,
                                 const string &group,
                                 int type) {
    if (filename.empty()) return "BADARGS";

    status_cb(callback_data, NETLD_DOWNLOAD_FILE, filename.c_str(), 0);

    string fname;
    if (filename[0] == '/') {
#if HAVE_WHITELIST
        // either we have an absolute path, which matches whitelist
        size_t i;
        for(i=0;i<array_size(whitelist);i++) {
           if(!strncmp(filename.c_str(),whitelist[i],strlen(whitelist[i]))) break;
        }
        if(i>=array_size(whitelist)) {
           status_cb(callback_data,NETLD_DOWNLOAD_ERROR,filename.c_str(),0);
           return "BADARGS";
        }
        fname=filename;
#else
        status_cb(callback_data, NETLD_DOWNLOAD_ERROR, "Invalid path", 0);
        return "BADARGS";
#endif
    } else {
        // or we have a name without path, which goes to the default location
        if (filename.find('/') != string::npos) {
            status_cb(callback_data, NETLD_DOWNLOAD_ERROR, "Invalid path", 0);
            return "BADARGS";
        }
        fname = normalizePath(download_dir + filename);
    }

    string dir = dirname(fname);
    __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER",
                        "sendFile download_dir=%s,fname=%s, dir =%s", download_dir.c_str(),
                        fname.c_str(), dir.c_str());
    struct statfs fs;
    if (statfs(dir.c_str(), &fs) == -1) {
        status_cb(callback_data, NETLD_DOWNLOAD_ERROR, "Cannot create", 0);
        return "BADARGS";
    }
    if (fs.f_bavail < (size + 511) / 512) {
        //status_cb(callback_data,NETLD_DOWNLOAD_ERROR,"No space",0);
        //__android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "sendFile NOSPACE %lu ",fs.f_bavail);
        //return "NOSPACE";
    }

    string tempname = normalizePath(dir + "/netload-XXXXXX");

    int fd = mkstemp(&tempname[0]); // mkstemp will update tempname!
    if (fd == -1) {
        return "BADARGS";
    }

    FILE *fp = fdopen(fd, "wb");

    if (!fp) {
        close(fd);
        status_cb(callback_data, NETLD_DOWNLOAD_ERROR, "Cannot create", 0);
        return "BADARGS";
    }

    // signal that download may continue

    io.send("OK", 3);
    char buffer[IO_BUFFER_SIZE];
    ssize_t n;
    size_t orig_size = size;
    while (size) {
        ssize_t cnt = sizeof(buffer) < size ? sizeof(buffer) : size;
        n = io.receive(buffer, cnt);
        if (cnt != n || (n > 0 && fwrite(buffer, 1, n, fp) != (size_t) n)) {
            fclose(fp);
            status_cb(callback_data, NETLD_DOWNLOAD_ERROR, "Download failed", 0);
            return "DNLD_FAIL";
        }
        size -= n;
        status_cb(callback_data, NETLD_DOWNLOAD_FILE, filename.c_str(),
                  int(100.0 * (orig_size - size) / orig_size));
    }

    fclose(fp);
    status_cb(callback_data, NETLD_DOWNLOAD_FILE, filename.c_str(), 100);

    if (chmod(tempname.c_str(), mask) == -1) {
        // ignore
    }

    if (rename(tempname.c_str(), fname.c_str()) == -1) {
        remove(tempname.c_str());
        status_cb(callback_data, NETLD_DOWNLOAD_ERROR, "Download error", 0);
        return "DNLD_FAIL";
    }

    status_cb(callback_data, NETLD_DOWNLOAD_OK, filename.c_str(), 100);

    const char *files[] = {fname.c_str(), 0};

    enum NetLoaderInstallResult nr = install_cb(callback_data, files);
    //return nr ? "INST_FAIL" : "INST_DONE"; // Listed in the specification, but does not work
    return nr ? "DNLD_FAIL" : "DNLD_DONE";
}

string NetLoaderDaemon::reset() {
    status_cb(callback_data, NETLD_REBOOT_REQUESTED, "", 0);
    return "OK";
}

string NetLoaderDaemon::stopServer() {
    status_cb(callback_data, NETLD_STOP_REQUESTED, "", 0);
    return "OK";
}

string NetLoaderDaemon::setDateTime(const string &datetime) {
    if (datetime.length() != 14) return "";

    char cleartext[32];
    const char *d = datetime.c_str();
    snprintf(cleartext, sizeof(cleartext), "%.4s-%.2s-%.2s %.2s:%.2s:%.2s", d, d + 4, d + 6, d + 8,
             d + 10, d + 12);

    status_cb(callback_data, NETLD_SET_TIME, cleartext, 0);

#ifndef _VOS3
    printf("SETTIME %s\n", cleartext);
#else
    struct tm tm={0};
    tm.tm_sec=(d[12]-'0')*10+d[13]-'0';
    tm.tm_min=(d[10]-'0')*10+d[11]-'0';
    tm.tm_hour=(d[8]-'0')*10+d[9]-'0';
    tm.tm_mday=(d[6]-'0')*10+d[17]-'0';
    tm.tm_mon=(d[4]-'0')*10+d[5]-'0'-1;
    tm.tm_year=(d[0]-'0')*1000+(d[1]-'0')*100+(d[2]-'0')*10+d[3]-'0'-1900;

    time_t t=mktime(&tm);
    if(t==(time_t)-1) return ""; // invalid data

    struct timeval tv={t,0};
    if(settimeofday(&tv,0)==-1) return ""; // failed to set time
#endif
    return "OK";
}

string NetLoaderDaemon::displayMessage(const string &message) {
    status_cb(callback_data, NETLD_DISPLAY_MESSAGE, message.c_str(), 0);

    return "OK";
}

string NetLoaderDaemon::getTerminalInfo(TerminalInfo &info) {
    info.netloaderVersion = NETLOADER_VERSION;
    info.serialNumber = getInfo(NETINFO_SERIAL);
    info.model = getInfo(NETINFO_MODEL_NAME);
    info.softwareRelease = getInfo(NETINFO_SOFTWARE_VERSION);
    info.rootFSVersion = getInfo(NETINFO_ROOTFS_VERSION);

    info.partNumber = getInfo(NETINFO_PART_NUMBER);
    info.hwRevision = getInfo(NETINFO_HW_REVISION);

    info.component.emplace_back("Kernel", getInfo(NETINFO_KERNEL_VERSION));
    info.component.emplace_back("Uboot", getInfo(NETINFO_UBOOT_VERSION));
    info.component.emplace_back("Vault", getInfo(NETINFO_VAULT_VERSION));
    info.component.emplace_back("SBI", getInfo(NETINFO_SBI_VERSION));
    info.component.emplace_back("AppM", getInfo(NETINFO_RFS_SECURITY_VERSION));
    info.component.emplace_back("SRED", getInfo(NETINFO_SRED_VERSION));
    info.component.emplace_back("OpenProtocol", getInfo(NETINFO_OPEN_PROTOCOL_VERSION));

    info.discretionary = getInfo(NETINFO_DISCRETIONARY_DATA);
    info.keyStatus = getInfo(NETINFO_KEY_STATUS);
    info.msrHTdesStatus = getInfo(NETINFO_MSR_HTDES_STATUS);

    return "OK";
}

string NetLoaderDaemon::getSoftwareInfo(vector<Bundle> &bundles, vector<Package> &packages) {
    FILE *fp = popen("/usr/bin/dpkg -l", "r");
    if (!fp) return "";
    char buffer[256];
    while (fgets(buffer, sizeof(buffer), fp)) {
        if (strncmp(buffer, "ii  ", 4)) continue;
        char *a, *b, *c, *d;
        a = buffer + 4;
        b = a;
        while (*b && !isspace((unsigned char) *b)) b++;
        c = b;
        while (*c && isspace((unsigned char) *c)) c++;
        d = c;
        while (*d && !isspace((unsigned char) *d)) d++;
        bundles.emplace_back(string(a, b), string(c, d), "root");
    }
    pclose(fp);

    return "OK";
}


string NetLoaderDaemon::stopApplication() {
    status_cb(callback_data, NETLD_STOP_APPLICATION, NULL, 0);
    return "OK";
}


string NetLoaderDaemon::restartApplication() {
    status_cb(callback_data, NETLD_RESTART_APPLICATION, NULL, 0);

    return "OK";
}


