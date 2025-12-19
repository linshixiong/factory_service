#!/usr/bin/env python3
"""
MX downloader
Copyright (c) 2012-2017 Lucjan Bryndza, Tomasz Sowinski of Verifone
"""

import socket, time, datetime
import sys, os, os.path, argparse
import struct
import ipaddress
from functools import partial

class mxdownload:
    def __init__(self, host, port, progress_handler = None, verbose = False):
        self.__host = host
        self.__port = port
        self.__progress_handler = progress_handler
        self.__verbose = verbose
        self.__send_hello()

    def __del(self):
        self.__disconnect()

    def __connect(self):
        try:
            addr = ipaddress.IPv6Address(self.__host)
            self.__sock = socket.socket(socket.AF_INET6, socket.SOCK_STREAM)
        except ipaddress.AddressValueError:
            self.__sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        self.__sock.connect((self.__host, self.__port))
        self.__sock.settimeout(5*60)

    def __disconnect(self):
        self.__sock.close()

    def __send_command_no_connect( self, cmdline ):
        b = bytes(cmdline,'ascii')
        b += bytes.fromhex('00')
        self.__sock.sendall( b )
        return self.__sock.recv(1024)

    def __send_hello( self, ver = '1.02.00' ):
        self.__connect()
        self.__sock.sendall( bytes('VER:','ascii') )
        self.__send_command_no_connect( ver )
        self.__disconnect( )

    def __send_command( self, cmdline ):
        self.__connect()
        data = self.__send_command_no_connect( cmdline )
        if data != b'OK\x00':
            raise Exception('Invalid terminal response ' + str(data,'ascii'))
        self.__disconnect( )

    def send_file( self, filename, user="usr1" , mode="644", full_mode = False):
        if self.__verbose:
            print('Uploading %s:' % filename)
        with open( filename, "rb") as f:
            NUM_CHUNKS = 100
            f.seek( 0, 2 )
            fsize = f.tell();
            f.seek( 0, 0 )
            chunk_size = fsize // NUM_CHUNKS
            if chunk_size == 0: chunk_size = fsize
            self.__progress_handler(0)
            self.__connect()
            ret = self.__send_command_no_connect("DLD:" +
                                           os.path.basename(filename) +
                                           "\x00" + str(fsize) +
                                           "\x00" + mode +
                                           "\x00" + user +
                                           "\x00users" +
                                           "\x00" + ("F" if full_mode else "P")
                                           )
            strret = ret.split(b'\0', 1)[0].decode('utf8')
            if strret != 'OK':
                raise Exception('Invalid terminal response ' + str(ret,'ascii'))
            while f.tell() < fsize:
                buffer = f.read(chunk_size)
                self.__sock.sendall( buffer )
                self.__progress_handler( f.tell() / fsize )
            ret =  self.__sock.recv(1024)
            strret = ret.split(b'\0', 1)[0].decode('utf8')
            self.__disconnect()
            if self.__verbose:
                print()
            if strret not in ('DNLD_EXP', 'DNLD_DONE', 'DNLD_OK', 'DNLD_RBOOT', 'DNLD_FAIL'):
                raise Exception('Invalid terminal response ' + str(ret,'ascii'))
            if ret == 'DNLD_RBOOT':
                if self.__verbose:
                    print('Terminal performed required reboot.')
                return 0
            if ret == 'DNLD_FAIL':
                if self.__verbose:
                    print('Download failed.')
                return 1
            return 0

    def kill_running_apps( self ):
        if self.__verbose:
            print('Killing running apps...')
        self.__send_command('ASP:')

    def set_rtc( self ):
        dt = datetime.datetime.today()
        if self.__verbose:
            print('Syncing RTC with host time (%s)...' % dt)
        dt_str = "RTC:" + dt.strftime('%m%d%H%M%Y.%S')
        self.__send_command(dt_str)

    def execute_app( self ):
        if self.__verbose:
            print('Executing app...')
        self.__send_command('ART:')

    def reset_terminal( self ):
        if self.__verbose:
            print('Resetting terminal...')
        self.__send_command('RST:')


def get_term_width():
    if sys.platform.startswith('win'):
        try:
            h = windll.kernel32.GetStdHandle(-12)
            csbi = create_string_buffer(22)
            res = windll.kernel32.GetConsoleScreenBufferInfo(h, csbi)
            if res:
                (bufx, bufy, curx, cury, wattr,
                 left, top, right, bottom, maxx, maxy) = struct.unpack("hhhhHhhhhhh", csbi.raw)
                width = right - left + 1
        except:
            width = 80
    else:
        try:
            import fcntl, termios
            hw = struct.unpack('hh', fcntl.ioctl(1, termios.TIOCGWINSZ, '1234'))
            width = hw[1]
        except:
            width = os.getenv('COLUMNS', 80)
    return width


def progress_handler(term_width , percent):
    term_width -= 10
    sys.stdout.write('[')
    for p in range(term_width):
        if int(term_width * percent + 0.5) > p: sys.stdout.write('=')
        else: sys.stdout.write(' ')
    sys.stdout.write('] ')
    sys.stdout.write(str(int(percent*100)) + '%\r')
    sys.stdout.flush()


def chmod_str_is_valid(str):
    if len(str) != 3: raise Exception('Invalid chmod length')
    if str[0] < '0' or str[0]>'7': raise Exception('Invalid chmod U permission valid range 0-7')
    if str[1] < '0' or str[1]>'7': raise Exception('Invalid chmod G permission valid range 0-7')
    if str[2] < '0' or str[2]>'7': raise Exception('Invalid chmod O permission valid range 0-7')


def mxdownload_main():
    try:
        parser = argparse.ArgumentParser( description = __doc__,
            formatter_class=argparse.RawTextHelpFormatter )
        parser.add_argument('-k','--kill', action='store_true', help='Kill running apps before download')
        parser.add_argument('-e','--execute', action='store_true', help='Execute after download')
        parser.add_argument('-t','--sync-rtc', action='store_true', help='Sync real-time clock with host computer')
        parser.add_argument('-r','--reset', action='store_true', help='Reset terminal')
        parser.add_argument('-l','--list', action='append',
            help='List file(s) with bundles (each in separate line) to upload on terminal')
        parser.add_argument('host', help='Terminal hostname or IP')
        parser.add_argument('file', nargs='*', help='File(s) to upload on terminal')

        filegrp = parser.add_argument_group('upload','Upload file optional attributes')
        filegrp.add_argument('--mode', help='Set file mode(default: %(default)s)', default='644')
        filegrp.add_argument('--user', help='Set file owner (default: %(default)s)',  default='usr1')
        filegrp.add_argument('--full', help='Full download mode', action='store_true')

        args = parser.parse_args()

        chmod_str_is_valid( args.mode )

        files = []
        if args.list:
            for listfile in args.list:
                if not os.path.isfile(listfile):
                    sys.exit('Error: List file ' + listfile + " doesn't exist\r\n")
                dirname = os.path.dirname(listfile)
                with open(listfile, 'r') as lf:
                    files.extend(os.path.join(dirname, line.rstrip()) for line in lf.readlines())

        files.extend(args.file)

        for f in files:
            if not os.path.isfile(f):
                sys.exit('Error: File ' + f + " doesn't exist")

        dld_port = 5142
        dld = mxdownload( args.host, dld_port, partial(progress_handler, get_term_width()) )

        if args.kill: dld.kill_running_apps()
        if args.sync_rtc: dld.set_rtc()

        for f in files:
            rc = dld.send_file(f, args.user , args.mode, args.full)
            if rc != 0:
                sys.exit(rc)

        if args.execute: dld.execute_app()
        if args.reset: dld.reset_terminal()
    except Exception as exc:
        sys.exit(str(exc))


if __name__ == "__main__":
    mxdownload_main()
