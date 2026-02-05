
#include "netloader.h"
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

using namespace std;

struct NetLoaderClient::PrivateData {
   std::string host;
};

NetLoaderClient::NetLoaderClient(const string &h)
{
   d=new PrivateData;
   d->host=h;
}


NetLoaderClient::~NetLoaderClient()
{
   delete d;
}

NetLoaderClient::Result NetLoaderClient::sendFile(const void *data, size_t size,
                                                const string &dstfilename,
                                                unsigned mask,
                                                const string &user,
                                                const string &group,
                                                int type)
{
   int fd=tcp_connect(d->host.c_str(),"5142",NETLOADER_TIMEOUT);
   if(fd==-1) return ERR_CONNECT;
   CloseGuard cr(fd);

   string cmd="DLD:";
   cmd+=dstfilename;
   cmd.append(1,0);

   char buffer[32];
   snprintf(buffer,sizeof(buffer),"%zu",size);
   cmd.append(buffer);
   cmd.append(1,0);

   snprintf(buffer,sizeof(buffer),"%o",mask);
   cmd.append(buffer);
   cmd.append(1,0);

   cmd+=user;
   cmd.append(1,0);

   cmd+=group;
   cmd.append(1,0);

   cmd.append(1,type);
   cmd.append(1,0);

   // DLD:<filename><null><size><null><mask><null><user><null><group><null><type><null>
   // type is one of 'F'ull or 'P'artial

   if(tcp_send(fd,cmd.data(),cmd.length(),NETLOADER_TIMEOUT)!=(ssize_t)cmd.length()) return ERR_SEND;

   // in case of success "OK\000" is returned

   if(tcp_recv(fd,buffer,3,NETLOADER_TIMEOUT)!=3 || strncmp(buffer,"OK",3)!=0) {
      if(!strncmp(buffer,"NOS",3)) {
         if(tcp_recv(fd,buffer+3,5,NETLOADER_TIMEOUT)==5
            && !strncmp(buffer,"NOSPACE",7)) return ERR_NOSPACE;
         return ERR_DOWNLOAD;
      }
      if(!strncmp(buffer,"BAD",3)) {
         if(tcp_recv(fd,buffer+3,5,NETLOADER_TIMEOUT)==5
            && !strncmp(buffer,"BADARGS",7)) return ERR_PARAM;
         return ERR_DOWNLOAD;
      }
      return ERR_DOWNLOAD;
   }

   if(tcp_send(fd,data,size,NETLOADER_TIMEOUT)!=(ssize_t)size) {
      return ERR_SEND;
   }

   shutdown(fd,SHUT_WR); // shutdown the sending direction to make the other side send the result faster

   int n=tcp_recv(fd,buffer,sizeof(buffer)-1,NETLOADER_TIMEOUT);
   if(n<0) return ERR_DOWNLOAD;
   buffer[n]=0;

   if(!strcmp(buffer,"") || !strcmp(buffer,"DNLD_DONE")) return OK_DOWNLOAD;
   if(!strcmp(buffer,"DNLD_EXP")) return OK_EXPANSION;
   if(!strcmp(buffer,"DNLD_FAIL")) return ERR_DOWNLOAD;
   if(!strcmp(buffer,"INST_DONE")) return OK_INSTALL;
   if(!strcmp(buffer,"INST_FAIL")) return ERR_INSTALL;
   if(!strcmp(buffer,"DNLD_RBOOT")) return OK_REBOOT;

   // unknown result
   return ERR_DOWNLOAD;
}


NetLoaderClient::Result NetLoaderClient::sendFile(const string &srcfile,
                                                const string &dstfilename,
                                                unsigned mask,
                                                const string &user,
                                                const string &group,
                                                int type)
{
   FILE *fp=fopen(srcfile.c_str(),"rb");
   if(!fp) return ERR_READ;
   FCloseGuard cg(fp);

   fseek(fp,0,SEEK_END);
   long size=ftell(fp);
   fseek(fp,0,SEEK_SET);

   int fd=tcp_connect(d->host.c_str(),"5142",NETLOADER_TIMEOUT);
   if(fd==-1) return ERR_CONNECT;

   CloseGuard cr(fd);

   string cmd="DLD:";
   cmd+=dstfilename;
   cmd.append(1,0);

   char buffer[IO_BUFFER_SIZE];
   snprintf(buffer,sizeof(buffer),"%ld",size);
   cmd.append(buffer);
   cmd.append(1,0);

   snprintf(buffer,sizeof(buffer),"%o",mask);
   cmd.append(buffer);
   cmd.append(1,0);

   cmd+=user;
   cmd.append(1,0);

   cmd+=group;
   cmd.append(1,0);

   cmd.append(1,type);
   cmd.append(1,0);

   // DLD:<filename><null><size><null><mask><null><user><null><group><null><type><null>
   // type is one of 'F'ull or 'P'artial

   if(tcp_send(fd,cmd.data(),cmd.length(),NETLOADER_TIMEOUT)!=(ssize_t)cmd.length()) return ERR_SEND;

   // in case of success "OK\000" is returned

   if(tcp_recv(fd,buffer,3,NETLOADER_TIMEOUT)!=3 || strncmp(buffer,"OK",3)!=0) {
      if(!strncmp(buffer,"NOS",3)) {
         if(tcp_recv(fd,buffer+3,5,NETLOADER_TIMEOUT)==5
            && !strncmp(buffer,"NOSPACE",7)) return ERR_NOSPACE;
         return ERR_DOWNLOAD;
      }
      if(!strncmp(buffer,"BAD",3)) {
         if(tcp_recv(fd,buffer+3,5,NETLOADER_TIMEOUT)==5
            && !strncmp(buffer,"BADARGS",7)) return ERR_PARAM;
         return ERR_DOWNLOAD;
      }
      return ERR_DOWNLOAD;
   }

   while(size>0) {
      int cnt=(ssize_t)sizeof(buffer)<size?sizeof(buffer):size;
      ssize_t n;
      n=fread(buffer,1,cnt,fp);
      if(n!=cnt) return ERR_READ;
      n=tcp_send(fd,buffer,cnt,NETLOADER_TIMEOUT);
      if(n!=cnt) return ERR_SEND;
      size-=n;
   }

   shutdown(fd,SHUT_WR); // shutdown the sending direction to make the other side send the result faster

   int n=tcp_recv(fd,buffer,sizeof(buffer)-1,NETLOADER_TIMEOUT);
   if(n<0) return ERR_DOWNLOAD;
   buffer[n]=0;

   if(!strcmp(buffer,"") || !strcmp(buffer,"DNLD_DONE")) return OK_DOWNLOAD;
   if(!strcmp(buffer,"DNLD_EXP")) return OK_EXPANSION;
   if(!strcmp(buffer,"DNLD_FAIL")) return ERR_DOWNLOAD;
   if(!strcmp(buffer,"INST_DONE")) return OK_INSTALL;
   if(!strcmp(buffer,"INST_FAIL")) return ERR_INSTALL;
   if(!strcmp(buffer,"DNLD_RBOOT")) return OK_REBOOT;

   // unknown result
   return ERR_DOWNLOAD;
}


// send a single command, shutdown the sending direction and receive result
static bool sendReceive(int fd, const char *cmd, int len, string &reply)
{
   reply.clear();

   if(tcp_send(fd,cmd,len,NETLOADER_TIMEOUT)!=len) return false;

   shutdown(fd,SHUT_WR); // shutdown the sending direction to make the other side send the result faster

   char buffer[1024];
   int n;

   do {
      n=tcp_recv(fd,buffer,sizeof(buffer),NETLOADER_TIMEOUT);
      if(n>0) reply.append(buffer,buffer+n);
   } while(n==sizeof(buffer));

   string::size_type p=reply.find((char)0);
   if(p!=string::npos) reply.resize(p); // truncate at first null byte

   return true;
}

NetLoaderClient::Result NetLoaderClient::reset()
{
   int fd=tcp_connect(d->host.c_str(),"5142",NETLOADER_TIMEOUT);
   if(fd==-1) return ERR_CONNECT;
   CloseGuard cr(fd);

   // RST:<null>
   string r;
   if(!sendReceive(fd,"RST:",5,r)) return ERR_SEND;

   if(r=="" || r=="OK") return OK;
   return ERR_SEND;
}

NetLoaderClient::Result NetLoaderClient::stop()
{
   int fd=tcp_connect(d->host.c_str(),"5142",NETLOADER_TIMEOUT);
   if(fd==-1) return ERR_CONNECT;
   CloseGuard cr(fd);

   // STP:<null>
   string r;
   if(!sendReceive(fd,"STP:",5,r)) return ERR_SEND;

   if(r=="" || r=="OK") return OK;
   return ERR_SEND;
}

NetLoaderClient::Result NetLoaderClient::getNetLoaderVersion(string &version)
{
   int fd=tcp_connect(d->host.c_str(),"5142",NETLOADER_TIMEOUT);
   if(fd==-1) return ERR_CONNECT;
   CloseGuard cr(fd);

   // VER:<null>
   if(!sendReceive(fd,"VER:",5,version)) return ERR_SEND;

   return version.length() ? OK : ERR_FAIL;
}

NetLoaderClient::Result NetLoaderClient::setDateTime(const string &yyyymmddhhmmss)
{
   if(yyyymmddhhmmss.length()!=14) return ERR_PARAM;

   int fd=tcp_connect(d->host.c_str(),"5142",NETLOADER_TIMEOUT);
   if(fd==-1) return ERR_CONNECT;
   CloseGuard cr(fd);

   char buffer[]="RTC:MMDDhhmmYYYY.ss";

   buffer[4]=yyyymmddhhmmss[4]; // MM
   buffer[5]=yyyymmddhhmmss[5];
   buffer[6]=yyyymmddhhmmss[6]; // DD
   buffer[7]=yyyymmddhhmmss[7];
   buffer[8]=yyyymmddhhmmss[8]; // hh
   buffer[9]=yyyymmddhhmmss[9];
   buffer[10]=yyyymmddhhmmss[10]; // mm
   buffer[11]=yyyymmddhhmmss[11];
   buffer[12]=yyyymmddhhmmss[0]; // YYYY
   buffer[13]=yyyymmddhhmmss[1];
   buffer[14]=yyyymmddhhmmss[2];
   buffer[15]=yyyymmddhhmmss[3];
   // .
   buffer[17]=yyyymmddhhmmss[12]; // ss
   buffer[18]=yyyymmddhhmmss[13];

   string r;
   if(!sendReceive(fd,buffer,sizeof(buffer),r)) return ERR_SEND;

   return r=="OK" ? OK : ERR_FAIL;
}

NetLoaderClient::Result NetLoaderClient::display(const string &message)
{
   int fd=tcp_connect(d->host.c_str(),"5142",NETLOADER_TIMEOUT);
   if(fd==-1) return ERR_CONNECT;
   CloseGuard cr(fd);

   string cmd="MSG:"+message;
   string r;
   // MSG:<message to display><null>
   if(!sendReceive(fd,cmd.c_str(),cmd.length()+1,r)) return ERR_SEND;

   return r=="OK" ? OK : ERR_FAIL;
}



NetLoaderClient::Result NetLoaderClient::getTerminalInfo(TerminalInfo &info)
{
   int fd=tcp_connect(d->host.c_str(),"5142",NETLOADER_TIMEOUT);
   if(fd==-1) return ERR_CONNECT;
   CloseGuard cr(fd);

   string r;
   if(!sendReceive(fd,"WHO:",5,r)) return ERR_SEND;
   if(r.empty()) return ERR_FAIL;

   vector<string> v;
   split(v,r,FS);
   if(v.size()<9) return ERR_FAIL;
   info.netloaderVersion.swap(v[0]);
   info.serialNumber.swap(v[1]);
   info.model.swap(v[2]);
   info.softwareRelease.swap(v[3]);
   info.rootFSVersion.swap(v[4]);

   // split component info into parts
   vector<string> w;
   split(w,v[5],GS);
   if(w.empty()) return ERR_FAIL;
   string::size_type p,q;
   p=w[0].find(';');
   if(p==string::npos) p=q=w[0].length();
   else q=p+1;
   info.partNumber=w[0].substr(0,p);
   info.hwRevision=w[0].substr(q);

   info.component.clear();
   for(size_t i=1;i<w.size();i++) {
      p=w[i].find(';');
      if(p==string::npos) p=q=w[i].length();
      else q=p+1;
      info.component.emplace_back(w[i].substr(0,p),w[i].substr(q));
   }

   info.discretionary.swap(v[6]);
   info.keyStatus.swap(v[7]);
   info.msrHTdesStatus.swap(v[8]);

   return OK;
}

NetLoaderClient::Result NetLoaderClient::getSoftwareInfo(vector<Bundle> &bundles, vector<Package> &packages)
{
   int fd=tcp_connect(d->host.c_str(),"5142",NETLOADER_TIMEOUT);
   if(fd==-1) return ERR_CONNECT;
   CloseGuard cr(fd);

   string r;
   if(!sendReceive(fd,"WHO2:",6,r)) return ERR_SEND;

   vector<string> v;
   split(v,r,FS);
   if(r.size()<2) return ERR_FAIL;

   vector<string> p;

   // extract bundles;
   split(p,v[0],GS);
   bundles.clear();

   for(unsigned i=0;i<p.size();i++) {
      vector<string> q;
      split(q,p[i],';');
      if(q.size()>=3) {
         bundles.emplace_back(q[0],q[1],q[2]);
      }
   }

   // extract packages
   split(p,v[1],GS);
   packages.clear();

   for(unsigned i=0;i<p.size();i++) {
      vector<string> q;
      split(q,p[i],';');
      if(q.size()>=3) {
         packages.emplace_back(q[0],q[1],q[2]);
      }
   }

   return OK;
}

