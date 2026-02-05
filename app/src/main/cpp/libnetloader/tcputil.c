#include "tcputil.h"
#include <sys/types.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <netinet/tcp.h>
#include <netdb.h>
#include <arpa/inet.h>
#include <poll.h>
#include <unistd.h>
#include <fcntl.h>
#include <errno.h>


static int connect_timeout(int fd,const struct sockaddr *addr, socklen_t addrlen, int timeout_msec)
{
   if(timeout_msec<0) return connect(fd,addr,addrlen);

   // switch to nonblocking
   fcntl(fd,F_SETFL,O_NONBLOCK);

   int result=0;
   if(connect(fd,addr,addrlen)==-1) {
      if(errno==EINPROGRESS) {
         struct pollfd p={fd,POLLOUT,0};
         int r;
         while((r=poll(&p,1,timeout_msec))==-1 && errno==EINTR);

         if(r==1) {
            socklen_t len=sizeof(r);
            getsockopt(fd,SOL_SOCKET,SO_ERROR,(char *)&r,&len);
            if(r) result=-1;
         } else {
            result=-1;
         }
      } else {
         result=-1;
      }
   }

   // revert to blocking
   fcntl(fd,F_SETFL,0);
   return result;
}


int tcp_connect(const char *hostname, const char *port, int timeout_msec)
{
   if(!hostname || !port) return -1;

   /* Obtain address(es) matching host/port */

   struct addrinfo hints={0};
   hints.ai_family=AF_UNSPEC;    /* Allow IPv4 or IPv6 */
   hints.ai_socktype=SOCK_STREAM;
   hints.ai_flags=0;
   hints.ai_protocol=0;          /* Any protocol */

   struct addrinfo *result, *rp;
   int s=getaddrinfo(hostname, port, &hints, &result);
   if(s!=0) return -1;

   int fd=-1;
   for(rp=result; rp!=NULL; rp=rp->ai_next) {
      fd=socket(rp->ai_family, rp->ai_socktype, rp->ai_protocol);
      if(fd==-1) continue;
      if(connect_timeout(fd, rp->ai_addr, rp->ai_addrlen,timeout_msec)!=-1) break; // success
      close(fd);
      fd=-1;
   }
   freeaddrinfo(result);

   if(fd==-1) return -1;
   int on=1;
   setsockopt(fd,IPPROTO_TCP,TCP_NODELAY,&on,sizeof(on));
   return fd;
}


int tcp_listen(const char *port, const char *listen_address)
{
   if(!port) return -1;
   int fd=-1;

 retry:

   // listen on IPV6 address but also allow IPV4 addresses via AI_V4MAPPED
   struct addrinfo hints={0};
   hints.ai_family = listen_address ? AF_UNSPEC : AF_INET6;
   hints.ai_socktype = SOCK_STREAM;
   hints.ai_flags = AI_PASSIVE;
   hints.ai_protocol = 0;
   hints.ai_canonname = NULL;
   hints.ai_addr = NULL;
   hints.ai_next = NULL;

   struct addrinfo *result, *rp;
   int s=getaddrinfo(listen_address, port, &hints, &result);
   if(s!=0) return -1;

   fd=-1;
   for(rp=result; rp != NULL; rp=rp->ai_next) {
      fd=socket(rp->ai_family, rp->ai_socktype, rp->ai_protocol);
      if(fd==-1) continue;

      int on=1;
      setsockopt(fd,SOL_SOCKET,SO_REUSEADDR,(const char *)&on,sizeof(on));

      if(bind(fd, rp->ai_addr, rp->ai_addrlen)==0) break; /* Success */

      close(fd);
      fd=-1;
   }

   freeaddrinfo(result); /* No longer needed */

   if(!listen_address && fd==-1) {
      listen_address="0.0.0.0"; // IPADDR_ANY
      goto retry; // we need to retry in case we are running on a host with disabled IPV6 support.
                  // since on them setting ai_family to AF_INET6 will not find an IPV4 address
   }

   if(fd==-1) return -1;

   if(listen(fd,SOMAXCONN)==-1) {
      close(fd);
      return -1;
   }
   return fd;
}

int tcp_accept(int lfd)
{
   int fd;
   while((fd=accept(lfd,0,0))==-1 && errno==EINTR);
   if(fd!=-1) {
      int on=1;
      setsockopt(fd,IPPROTO_TCP,TCP_NODELAY,&on,sizeof(on));
   }
   return fd;
}

int tcp_peername(int fd, char *ip, size_t size, unsigned short *port)
{
   if(!ip || size<=0 || !port) return -1;

   struct sockaddr_storage sock_addr={0};
   socklen_t l=sizeof(sock_addr);
   if(getpeername(fd,(struct sockaddr *)&sock_addr,&l)==-1) return -1;

   struct sockaddr *sa=(struct sockaddr *)&sock_addr;
   struct sockaddr_in mapped={0};

   // print IPV6 IPV4-mapped addresses as regular IPV4 address
   if(sa->sa_family==AF_INET6 && IN6_IS_ADDR_V4MAPPED(&((struct sockaddr_in6 *)sa)->sin6_addr)) {
      mapped.sin_family=AF_INET;
      mapped.sin_addr.s_addr=((struct sockaddr_in6 *)sa)->sin6_addr.s6_addr32[3];
      mapped.sin_port=((struct sockaddr_in6 *)sa)->sin6_port;
      sa=(struct sockaddr *)&mapped;
   }

   switch(sa->sa_family) {
      case AF_INET: {
         const struct sockaddr_in *s=(struct sockaddr_in *)sa;
         *port=ntohs(s->sin_port);
         return inet_ntop(AF_INET,(void *)&s->sin_addr,ip,size)==0 ? -1 : 0;
      }
      case AF_INET6: {
         const struct sockaddr_in6 *s=(struct sockaddr_in6 *)sa;
         *port=ntohs(s->sin6_port);
         return inet_ntop(AF_INET6,(void *)&s->sin6_addr,ip,size)==0 ? -1 : 0;
      }
      default:
         ip[0]=0;
         return -1;
   }
}

ssize_t tcp_send(int fd, const void *buffer, ssize_t size, int timeout_msec)
{
   if(fd==-1) return -1;
   if(size<=0) return 0;
   if(!buffer) return -1;

   const char *buf=(const char *)buffer;

   while(size>0) {
      if(timeout_msec>=0) {
         struct pollfd p={fd,POLLOUT};

         int r=poll(&p,1,timeout_msec);
         if(r==-1 && errno==EINTR) continue;
         if(r!=1) break; // timeout or error
         if(!(p.revents & POLLOUT)) break; //error
      }

      ssize_t n=send(fd,buf,size,MSG_NOSIGNAL);
      if(n==-1 && errno==EINTR) continue;
      if(n==-1) break;
      buf+=n;
      size-=n;
   }
   return buf-(const char *)buffer;
}

ssize_t tcp_recv(int fd, void *buffer, ssize_t size, int timeout_msec)
{
   if(fd==-1) return -1;
   if(size<=0) return 0;
   if(!buffer) return -1;

   char *buf=(char *)buffer;

   while(size>0) {
      if(timeout_msec>=0) {
         struct pollfd p={fd,POLLIN};

         int r=poll(&p,1,timeout_msec);
         if(r==-1 && errno==EINTR) continue;
         if(r==0) { // timeout
            if(buf==(char *)buffer) return -2;
            break;
         }
         if(r!=1 || !(p.revents & POLLIN)) { // error
            if(buf==(char *)buffer) return -1;
            break;
         }
      }

      ssize_t n=recv(fd,buf,size,0);
      if(n==-1 && errno==EINTR) continue;
      if(n==-1) {
         if(buf==(char *)buffer) return -1;
         break; // error
      }
      if(n==0) break; // EOF
      buf+=n;
      size-=n;
   }
   return buf-(char *)buffer;
}

ssize_t tcp_peek(int fd, void *buffer, ssize_t size, int timeout_msec)
{
   if(fd==-1) return -1;
   if(size<=0) return 0;
   if(!buffer) return -1;

   char *buf=(char *)buffer;

   if(size>0) {
      if(timeout_msec>=0) {
         struct pollfd p={fd,POLLIN};

         int r;
         while((r=poll(&p,1,timeout_msec))==-1 && errno==EINTR);
         if(r==0) { // timeout
            if(buf==(char *)buffer) return -2;
            return buf-(char *)buffer;
         }
         if(r!=1 || !(p.revents & POLLIN)) { // error
            if(buf==(char *)buffer) return -1;
            return buf-(char *)buffer;
         }
      }

      ssize_t n;
      while((n=recv(fd,buf,size,MSG_PEEK))==-1 && errno==EINTR);
      if(n==-1) {
         if(buf==(char *)buffer) return -1;
         return buf-(char *)buffer; // error
      }
      if(n==0) return buf-(char *)buffer; // EOF
      buf+=n;
   }
   return buf-(char *)buffer;
}
