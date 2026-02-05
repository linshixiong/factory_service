#ifndef UTILITY_H_20221010
#define UTILITY_H_20221010

// -*- Mode: C++; -*-

#include <string>
#include <vector>
#include <stdio.h>
#include <unistd.h>

// separators
enum { FS=0x1c, GS=0x1d };

class CloseGuard {
   int fd;
 public:
   CloseGuard(int fd_) :fd(fd_) {}
   CloseGuard(const CloseGuard &)=delete;
   void operator=(const CloseGuard &)=delete;
   ~CloseGuard() { close(fd); }
};

class FCloseGuard {
   FILE *fp;
 public:
   FCloseGuard(FILE *fp_) :fp(fp_) {}
   FCloseGuard(const CloseGuard &)=delete;
   void operator=(const CloseGuard &)=delete;
   ~FCloseGuard() { fclose(fp); }
};

void split(std::vector<std::string> &out, const std::string &in, char splitchar);

/** \return normalized path without '..', '.' or duplicate '/' */
std::string normalizePath(const std::string &inpath);

/** remove all files from the directory, if the directory does not exist, create it
 * \param[in] dir directory to be cleaned up
 * \return true if directory is empty,
 * false if it contained directories or files that could not be removed
 */
bool cleanupDir(const std::string &dir);

/** \return file name without path */
std::string basename(const std::string &path);

/** \return directory part of path */
std::string dirname(const std::string &path);

/** \return first Ethernet IP address on that is not localhost */
std::string getIpAddress();

#endif
