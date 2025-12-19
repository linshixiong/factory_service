#!/usr/bin/env python
import os
import socket
import sys

gr = '\033[92m'
yw = '\033[93m'
bl = '\033[94m'
df = '\033[0m'
rd = '\033[91m'


class NetLoader:
    def __init__(self, ip):
        self.DLM = "\x00"
        self.ip = ip
        self.port = 5142
        self.rsp_size = 2048
        self.dld_packet_size = 2048
        self.s = None

    def connect(self):
        self.s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        self.s.connect((self.ip, self.port))

    def request(self, r):
        self.s.send(r.encode())
        return self.s.recv(self.rsp_size)

    def h0(self, m):
        sys.stderr.write(bl + m + df)

    def h1(self, m):
        sys.stderr.write(yw + m + df)

    def h2(self, m):
        sys.stderr.write(df + m + df)

    def err(self, m):
        sys.stderr.write(rd + m + df)

    def simple(self, c):
        self.connect()
        data = self.request(c + ":" + self.DLM)
        self.s.close()
        if data[0:2] != "OK":
            self.err("Command failed: " + data.decode() + "\n")
            return
        self.h0("Success!\n")

    def msg(self, m):
        self.connect()
        data = self.request("MSG:" + m + self.DLM)
        self.s.close()
        if data[0:2] != "OK":
            self.err("Message sending failed: " + data.decode() + "\n")
            return
        self.h0("Success!\n")

    def rtc(self):
        self.connect()
        #
        data = self.request("RTC:111716132025.00" + self.DLM)
        self.s.close()
        if data[0:2] != "OK":
            self.err("Message sending failed: " + data.decode() + "\n")
            return
        self.h0("Success!\n")

    def who(self):
        self.connect()
        data = self.request("WHO:" + self.DLM)
        self.s.close()
        x = data.decode().split("\x1c")
        print(data)
        self.h0("Net loader deamon version: ")
        self.h2(str(x[0]) + "\n")
        self.h0("Serial number: ")
        self.h2(str(x[1]) + "\n")
        self.h0("Model: ")
        self.h2(str(x[2]) + "\n")
        self.h0("Release Version: ")
        self.h2(str(x[3]) + "\n")
        self.h0("RFS Version: ")
        self.h2(str(x[4]) + "\n")
        self.h0("Base system components:\n")
        y = x[5].split("\x1d")
        for z in y:
            self.h2(str(z) + "\n")
        self.h0("Discretionary: ")
        self.h2(str(x[6]) + "\n")


    def dld(self, src, perm, usr, group):
        st = os.stat(src)
        self.connect()
        data = self.request("DLD:" + src + self.DLM + str(
            st.st_size) + self.DLM + perm + self.DLM + usr + self.DLM + group + self.DLM + "F" + self.DLM)
        if data[0:2] != "OK":
            self.err("DLD failed: " + data.decode() + "\n")
            return
        offset = 0
        fh = open(src, "rb")
        sys.stderr.write(src + yw + " : " + df + str(st.st_size) + yw + " , " + df + '{0:>10}'.format(
            offset) + gr + " ( " + '{0:>3}'.format(100 * offset / st.st_size) + "% )" + df)
        while offset < st.st_size:
            data = fh.read(self.dld_packet_size)
            data_len = len(data)
            if data_len <= 0: break
            self.s.send(data)
            offset += data_len
            sys.stderr.write("\b" * 19 + '{0:>10}'.format(offset) + gr + " ( " + '{0:>3}'.format(
                100 * offset / st.st_size) + "% )" + df)
        self.h0("\nWait...")
        data = self.s.recv(self.rsp_size)
        sys.stderr.write("\b" * 7)
        if data[0:9] == "DNLD_DONE":
            self.h0("Success!\n")
        else:
            self.err("Error: " + data + "\n")
        self.s.close()


def main(arg):
    sys.stderr.write(gr + "Netloader client for Linux [Karlis Ogsts], 2014\n" + df)
    if len(arg) < 2:
        sys.stderr.write("net.py {ip addres} {command} [command params]")
        return
    arg.pop(0)
    u = NetLoader(arg.pop(0))
    cmd = arg.pop(0)
    print(cmd)
    if cmd == "w":
        u.who()
    elif cmd == "d":
        u.dld(arg.pop(0), "644", arg.pop(0), arg.pop(0))
    elif cmd == "m":
        u.msg(arg.pop(0))
    elif cmd == "t":
        u.rtc()
    elif cmd == "r":
        u.simple("RST")
    elif cmd == "a":
        u.simple("ART")
    elif cmd == "s":
        u.simple("ASP")


if __name__ == "__main__":
    main(sys.argv)
