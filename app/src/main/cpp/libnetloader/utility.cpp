#include "utility.h"
#include <string.h>
#include <arpa/inet.h>
#include <sys/socket.h>
#include <netdb.h>
#include <ifaddrs.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/types.h>
#include <sys/stat.h>
#include <unistd.h>
#include <string.h>
#include <net/if.h>
#include <dirent.h>

using namespace std;

void split(vector<string> &out, const string &in, char splitchar)
{
   out.clear();
   string::size_type s,e;
   for(s=0;s<=in.length();s=e+1) {
      e=in.find(splitchar,s);
      if(e==string::npos) e=in.length();
      out.emplace_back(in.begin()+s,in.begin()+e);
   }
}

string normalizePath(const string &inpath)
{
   if(inpath.empty()) return ".";
   // make a copy of the input
   string result(inpath);

   // since the resulting path is no longer than the input,
   // cleanup can happen in place
   // treat absolute paths as relative ones for now by skipping the first '/'
   char *path=result[0]=='/' ? &result[1] : &result[0];
   char *in;   // point to next sub-path
   char *next; // point to end of sub-path
   char *out;  // point to current output position

   // split path into components
   for(in=out=path;*in;in=next+!!*next) {
      for(next=in;*next && *next!='/';next++);

      if(next==in || (next-in==1 && in[0]=='.')) {
         // skip "" and "."
         continue;
      }

      if(next-in==2 && in[0]=='.' && in[1]=='.') {
         // found "..", remove last pushed directory unless it is ".."
         char *n;
         for(n=out;n>path && n[-1]!='/';n--);
         if(out-n==2 && n[0]=='.' && n[1]=='.') n=out; // must not remove '..'
         if(n!=out) {
            out=n;
            if(out>path) out--;
            continue;
         }
      }

      // push path component to result
      if(out>path) *out++='/';
      memmove(out,in,next-in);
      out+=next-in;
   }
   result.resize(out-&result[0]);

   // tweak the result to consider absolute paths
   if(result.empty()) result=".";
   else {
      while(result.compare(0,4,"/../")==0) result.erase(0,3);
      if(result=="/..") result="/";
   }
   return result;
}

bool cleanupDir(const string &dir)
{
   struct stat s;
   if(stat(dir.c_str(),&s)==-1) {
      mkdir(dir.c_str(),0750);
   }

   DIR *d=opendir(dir.c_str());
   if(!d) return true;
   struct dirent *e;
   bool empty=true;
   while((e=readdir(d))!=0) {
      if(!strcmp(e->d_name,".")) continue;
      if(!strcmp(e->d_name,"..")) continue;
      if(remove(normalizePath(dir+"/"+e->d_name).c_str())!=0) empty=false;
   }
   closedir(d);
   return empty;
}

string basename(const string &path)
{
   auto p=path.rfind('/');
   if(p==string::npos) return path;
   return path.substr(p+1);
}

string dirname(const string &path)
{
   auto p=path.rfind('/');
   if(p==string::npos) return ".";
   if(p==0) return "/";
   return path.substr(0,p);
}

string getIpAddress()
{
   struct ifaddrs *ifaddr, *ifa;
   int family, s;
   char host[NI_MAXHOST];

   if(getifaddrs(&ifaddr)==-1) return "";

   for(ifa=ifaddr; ifa!=NULL; ifa=ifa->ifa_next) {
      if(ifa->ifa_addr == NULL) continue;
      if(!(ifa->ifa_flags & IFF_UP)) continue; // not up
      if(ifa->ifa_flags & IFF_LOOPBACK) continue; // loopback device
      if(ifa->ifa_flags & IFF_NOARP) continue; // no ethernet port
      //printf("name: %s flags: %x\n",ifa->ifa_name,ifa->ifa_flags);

      family=ifa->ifa_addr->sa_family;

      if(family==AF_INET || family==AF_INET6) {
         s=getnameinfo(ifa->ifa_addr,
                         (family==AF_INET) ? sizeof(struct sockaddr_in) :
                         sizeof(struct sockaddr_in6),
                         host, NI_MAXHOST, NULL, 0, NI_NUMERICHOST);
         if(s!=0) continue;
         if(!strcmp("127.0.0.1",host) || !strcmp("::1",host)) continue;
         freeifaddrs(ifaddr);
         return host;
      }
   }
   freeifaddrs(ifaddr);

   return "";
}
