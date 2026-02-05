#include "netloader.h"
#include "config.h"
#include "utility.h"
#include <string.h>
#include <sys/types.h>
#include <sys/stat.h>
#include <unistd.h>
#include <sys/utsname.h>

#include <thread>
#include <mutex>
#include <condition_variable>

#define WAIT_FOR_USB 10 // wait 10s for USB stick to be detected

using namespace std;

static mutex mtx;
static enum { Run, Stop, Reboot} status;
static condition_variable cond;
int r;

static string getSerial();
static string getModel();
static string getSoftwareVersion();
static string getRootFSVersion();
static string getPartNumber();
static string getHWRevision();
static string getKernel();
static string getUBoot();
static string getVault();
static string getSBI();
static string getRFSSecurity();
static string getSRED();
static string getOpenProtocol();
static string getDiscretionary();
static string getKeyStatus();
static string getMsrHTdesStatus();

static void terminfo_cb(void *data, enum NetLoaderTerminalInfo id, char *buffer, size_t size)
{
   string s;

   switch(id) {
      case NETINFO_SERIAL:                s=getSerial();            break;
      case NETINFO_MODEL_NAME:            s=getModel();             break;
      case NETINFO_SOFTWARE_VERSION:      s=getSoftwareVersion();   break;
      case NETINFO_ROOTFS_VERSION:        s=getRootFSVersion();     break;
      case NETINFO_PART_NUMBER:           s=getPartNumber();        break;
      case NETINFO_HW_REVISION:           s=getHWRevision();        break;
      case NETINFO_KERNEL_VERSION:        s=getKernel();            break;
      case NETINFO_UBOOT_VERSION:         s=getUBoot();             break;
      case NETINFO_VAULT_VERSION:         s=getVault();             break;
      case NETINFO_SBI_VERSION:           s=getSBI();               break;
      case NETINFO_RFS_SECURITY_VERSION:  s=getRFSSecurity();       break;
      case NETINFO_SRED_VERSION:          s=getSRED();              break;
      case NETINFO_OPEN_PROTOCOL_VERSION: s=getOpenProtocol();      break;
      case NETINFO_DISCRETIONARY_DATA:    s=getDiscretionary();     break;
      case NETINFO_KEY_STATUS:            s=getKeyStatus();         break;
      case NETINFO_MSR_HTDES_STATUS:      s=getMsrHTdesStatus();    break;
   }

   strncpy(buffer,s.c_str(),size-1);
   buffer[size-1]=0;
}

static void status_cb(void *data,
                     enum NetLoaderStatus st,
                     const char *msg,
                     int progress)
{
   unique_lock<mutex> l(mtx);
   switch(st) {
      case NETLD_REBOOT_REQUESTED:
         status=Reboot;
         cond.notify_one();
         break;
      case NETLD_STOP_REQUESTED:
         status=Stop;
         cond.notify_one();
         break;
      default:
         if(st>=NETLD_DOWNLOAD_FILE) printf("%s (%d%%)\n",msg,progress);
         else printf("%s\n",msg);
         break;
   }
}


static enum NetLoaderInstallResult install_cb(void *data, const char **files)
{
   vector<string> swlist;
   for(unsigned cnt=0;files[cnt];cnt++) swlist.push_back(files[cnt]);
   string dispfile;
   for(auto &&i:swlist) {
      if(!dispfile.empty()) dispfile+=", ";
      dispfile+=basename(i);
   }
   
   // implement the SW installation here
   //... r=.... your installation method
 
   
   status_cb(0,r ? NETLD_INSTALL_ERROR : NETLD_INSTALL_OK,dispfile.c_str(),100);
   return r ? NETINST_FAIL : NETINST_OK;
}


int main()
{
   // remove old, broken downloads 
   // ...


   netloader_start(DOWNLOAD_DIR,terminfo_cb, status_cb,install_cb,0);
   // // wait for reboot or stop requested

   // netloader_stop();

   // if(status==Reboot) {
	//    /// reboot your system
      
   //    (void)r;
   // }

   return 0;
}


////////////////////////////////////////////////////////////////////////////////
////////////////////////////////////////////////////////////////////////////////
////////////////// Provide the specific access functions      //////////////////
////////////////////////////////////////////////////////////////////////////////
////////////////////////////////////////////////////////////////////////////////

static string readFile(const char *filename)
{
   FILE *fp=fopen(filename,"rb");
   if(!fp) return "";
   string r;
   size_t n;
   char buffer[1024];
   do {
      n=fread(buffer,1,sizeof(buffer),fp);
      if(n) r.append(buffer,buffer+n);
   } while(n==sizeof(buffer));
   fclose(fp);
   return r;
}

static string getSerial()
{
   // get the device serial number
   // ...
   //return info.serialNumber;
   return "";
}

static string getModel()
{
   // get the device model name
   // ...
   //return info.modelName;
   return "";
}

static string getSoftwareVersion()
{
   // get the device SW version
   // ...	
   //return info.swversion;
   return "";
}

static string getRootFSVersion()
{
   // get the device root fs version
   // ...	
   //return info.rootfsversion;
   return "";
}

static string getPartNumber()
{
   // get the device part number
   // ...	
   //return info.partNumber;
   return "";
}

static string getHWRevision()
{
   // get the device HW revision
   // ...	
   //return info.hwRevision;
   return "";
}

static string getKernel()
{
   // get the Linux kernel version
   // ...	
   //return info.kernelVersion;
   return "";
}

static string getUBoot()
{
   // get the boot loader version
   // ...	   
   //return info.bootloaderVersion;
   return "";
}

static string getVault()
{
   // no vault on the ff base
   return "";
}

static string getSBI()
{
   // no SBI on the ff base
   return "";
}

static string getRFSSecurity()
{
   // no vault on the ff base
   return "";
}

static string getSRED()
{
   // no SRED on the ff base
   return "";
}

static string getOpenProtocol()
{
   // no openProtocol on the ff base
   return "";
}

static string getDiscretionary()
{
   // provide netloader broadcast Discretionary Number
   return "";
}

static string getKeyStatus()
{
   // no keys on the ff base
   return ""; 
}
static string getMsrHTdesStatus()
{
   // no msr on the ff base
   return "";
}