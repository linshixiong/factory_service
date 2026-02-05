#ifndef NETLOADER_H_20220916
#define NETLOADER_H_20220916

/** \file netloader.h */

#include <string>
#include <vector>

#if defined _WIN32 && defined NETLOADER_SHARED_EXPORT
#    define DllSpec __declspec(dllexport)
#elif defined __GNUC__ && defined NETLOADER_SHARED_EXPORT
#  define DllSpec  __attribute__((visibility ("default")))
#else
#  define DllSpec
#endif

//////////////////////////// netloader server C-API ////////////////////////////

#ifdef __cplusplus
extern "C" {
#endif

/** NetLoader error code */
enum NetLoaderResult {
   NETLD_OK,      /**< no error */
   NETLD_RUNNING, /**< netloader server is already running */
   NETLD_ERROR    /**< generic error */
};

/** NetLoader status for status callback */
enum NetLoaderStatus {
   NETLD_REBOOT_REQUESTED,   /**< reboot is requested (msg is empty) */
   NETLD_STOP_REQUESTED,     /**< stopping the server is requested (msg is empty)*/
   NETLD_DISPLAY_MESSAGE,    /**< display message (msg contains message) */
   NETLD_SET_TIME,           /**< set date / time, (msg contains date/time) */
   NETLD_RESTART_APPLICATION,/**< restart application (msg is empty) */
   NETLD_STOP_APPLICATION,   /**< stop application (msg is empty) */

   NETLD_DOWNLOAD_FILE=0x10, /**< file download (msg contains file name) */
   NETLD_INSTALL_FILE,       /**< install file (msg contains file name) */
   NETLD_DOWNLOAD_OK,        /**< download is complete, no installation required (also indicates end of file download, msg contains file name) */
   NETLD_DOWNLOAD_ERROR,     /**< download failed (also indicates end of file download, msg contains error) */
   NETLD_INSTALL_OK,         /**< installation done (also indicates end of file download, msg contains file name) */
   NETLD_INSTALL_ERROR,      /**< installation failed (also indicates end of file download, msg contains error) */
};

/** Install callback result */
enum NetLoaderInstallResult {
   NETINST_OK,            /**< installation successful */
   NETINST_INVALID_PARAM, /**< invalid parameters */
   NETINST_NO_SOFTWARE,   /**< no software download file provided */
   NETINST_FAIL           /**< software installation failed */
};

enum NetLoaderTerminalInfo {
   NETINFO_SERIAL,                /**< terminal serial number (from MIB) */
   NETINFO_MODEL_NAME,            /**< terminal model name (from MIB) */
   NETINFO_SOFTWARE_VERSION,      /**< software version (/etc/rel_ver) */
   NETINFO_ROOTFS_VERSION,        /**< root FS version (/etc/rfs-version) */
   NETINFO_PART_NUMBER,           /**< part number (from MIB) */
   NETINFO_HW_REVISION,           /**< HW revision (from MIB) */
   NETINFO_KERNEL_VERSION,        /**< kernel release (from uname) */
   NETINFO_UBOOT_VERSION,         /**< U-boot version (/etc/uboot-version) */
   NETINFO_VAULT_VERSION,         /**< vault version (/etc/vault-version) */
   NETINFO_SBI_VERSION,           /**< SBI version (/etc/sbi-version) */
   NETINFO_RFS_SECURITY_VERSION,  /**< RFSSecurity version (/etc/rfs-security-version) */
   NETINFO_SRED_VERSION,          /**< SRED version (/etc/sred-version) */
   NETINFO_OPEN_PROTOCOL_VERSION, /**< open protocol version (/etc/openprotocol-version) */
   NETINFO_DISCRETIONARY_DATA,    /**< discretionary data */
   NETINFO_KEY_STATUS,            /**< key status */
   NETINFO_MSR_HTDES_STATUS,      /**<  MSR HTDES status */
};

/** start the netloader server
 * \param[in] download_dir directory to which files are downloaded
 * \param[in] terminfo_cb callback for obtaining terminal information
 * \param[in] status_cb callback for status updates or NULL
 * \param[in] install_cb callback to be invoked or NULL
 * \param[in] data data pointer for terminfo_cb, status_cb and install_cb
 * \return error code
 * \par
 * terminfo_cb is invoked by netloader to obtain terminal information, which has to
 * be provided by the caller.
 * \param[in] info_id information that is to be obtained
 * \param[out] info info 0-terminated string containing the desired information or
 *                  empty string if unknown.
 * \param[in] size sizeof \a info in bytes.
 * \note if the information does not fit into info, truncate it but make sure that
 * info is 0-terminated.
 * \par
 * The status_cb callback is invoked with the following parameters:
 * \param[in] data data pointer as provided to netloader_set_callback()
 * \param[in] status netloader status as above
 * \param[in] msg display message, file name or error code (see #NetLoaderStatus)
 * \param[in] progress progress in % (0..100) for NETLD_DOWN_LOAD_FILE and NETLD_INSTALL_FILE
 * \par
 * The install_cb callback is invoked for installing files with the following parameters:
 * \param[in] data data pointer as provided to netloader_set_callback()
 * \param[in] files array of file names to be installed, terminated by NULL pointer
 * \return NETINST_OK or error code
 */
DllSpec enum NetLoaderResult netloader_start(
   const char *download_dir,
   void (*terminfo_cb)(void*data,
                       enum NetLoaderTerminalInfo info_id,
                       char *info,
                       size_t size),
   void (*status_cb)(void *data,
                     enum NetLoaderStatus status,
                     const char *msg,
                     int progress),
   enum NetLoaderInstallResult (*install_cb)(void *data,
                                             const char **files),
   void *data
);

/** stop the netloader server
 */
DllSpec void netloader_stop();

#ifdef __cplusplus
} // extern "C"

/////////////////////////// netloader client C++ API ///////////////////////////

/** Netloader client */
class DllSpec NetLoaderClient {
 public:
   /** Operation result */
   enum Result {
      // positive results (check with result < ERR_FAIL)
      OK,           /**< operation was successful */
      OK_DOWNLOAD,  /**< download successful with no files to expand/install. */
      OK_EXPANSION, /**< download and expansion successful */
      OK_INSTALL,   /**< download and install successful */
      OK_REBOOT,    /**< download successful, terminal rebooting */

      // error results
      ERR_FAIL=0x100, /**< generic error, this is also the error with the lowest value */
      ERR_CONNECT,    /**< cannot connect to host */
      ERR_READ,       /**< cannot read file */
      ERR_SEND,       /**< failed to send data */
      ERR_NOSPACE,    /**< not enought space for download */
      ERR_PARAM,      /**< invalid parameters */
      ERR_DOWNLOAD,   /**< download failed */
      ERR_INSTALL,     /**< installation failed */
   };

   /** bundle information */
   struct Bundle {
      std::string name;    /**< bundle name */
      std::string version; /**< bundle version */
      std::string owner;   /**< bundle owner (user) */
      Bundle(const std::string &n, const std::string &v, const std::string &o=std::string()) :name(n),version(v),owner(o) {}
   };

   /** package information */
   struct Package {
      std::string name;     /**< package name */
      std::string version;  /**< package version */
      std::string bundle;   /**< package bundle this package belongs to */
      Package(const std::string &n, const std::string &v, const std::string &b=std::string()) :name(n),version(v),bundle(b) {}
   };

   /** Component information */
   struct ComponentInfo {
      std::string name;    /**< component name */
      std::string version; /**< component version */
      ComponentInfo(const std::string &n, const std::string &v) :name(n),version(v) {}
   };

   /** Terminal information */
   struct TerminalInfo {
      std::string netloaderVersion; /**< netloader version */
      std::string serialNumber;     /**< terminal serial number (with '-') */
      std::string model;            /**< terminal model */
      std::string softwareRelease;  /**< software release*/
      std::string rootFSVersion;    /**< root file system version */
      std::string partNumber;       /**< terminal part number */
      std::string hwRevision;       /**< hardware revision */
      std::vector<ComponentInfo> component;/**< component versions */
      std::string discretionary;    /**< discretionary data */
      std::string keyStatus;        /**< key status */
      std::string msrHTdesStatus;   /**< msr HTdes status */
   };

 private:

   struct PrivateData;
   PrivateData *d;
 public:
   /** constructor
    * \param[in] h host name or IP address of the netloader server
    */
   NetLoaderClient(const std::string &h);

   NetLoaderClient(const NetLoaderClient &)=delete;
   NetLoaderClient &operator=(const NetLoaderClient &)=delete;

   /** Destructor */
   virtual ~NetLoaderClient();

   /** send file
    * \param[in] data data to be sent
    * \param[in] size number of bytes to send
    * \param[in] dstfilename destination file name in terminal file system
    * \param[in] mask file permissions
    * \param[in] user user (e.g. usr1)
    * \param[in] group group (e.g. users)
    * \param[in] type type of transfer: 'P' partial software update, 'F' full system update,
    *            'B' transfer only (depending on the host more types may be available)
    * \return Error code
    */
   Result sendFile(const void *data, size_t size, const std::string &dstfilename, unsigned mask,
                   const std::string &user, const std::string &group, int type='P');

   /** send file
    * \param[in] srcfilename name of the file to be sent
    * \param[in] dstfilename destination file name in terminal file system
    * \param[in] mask file permissions
    * \param[in] user user (e.g. usr1)
    * \param[in] group group (e.g. users)
    * \param[in] type type of transfer: 'P' partial software update, 'F' full system update,
    *            'B' transfer only (depending on the host more types may be available)
    * \return Error code
    */
   Result sendFile(const std::string &srcfilename, const std::string &dstfilename, unsigned mask,
                   const std::string &user, const std::string &group, int type='P');

   /** trigger reset
    * \return Error code
    */
   Result reset();

   /** signal netloader daemon to stop */
   Result stop();

   /** set date and time
    * \param[in] yyyymmddhhmmss date/time string in the format YYYYMMDDHHMMDDSS
    * \return Error code
    */
   Result setDateTime(const std::string &yyyymmddhhmmss);

   /** display a message. Displaying a message may not be supported by the device.
    * \param[in] message message to be displayed
    * \return Error code
    */
   Result display(const std::string &message);

   /** read netloader version
    * \param[out] version netloader version
    * \return Error code
    */
   Result getNetLoaderVersion(std::string &version);

   /** read terminal information
    * \param[out] info terminal information
    * \return Error code
    */
   Result getTerminalInfo(TerminalInfo &info);

   /** read terminal software information
    * \param[out] bundles installed bundles
    * \param[out] packages installed packages
    * \return Error code
    */
   Result getSoftwareInfo(std::vector<Bundle> &bundles, std::vector<Package> &packages);
};

#endif // __cplusplus

#undef DllSpec

#endif
