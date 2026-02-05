#ifndef NETLOADER_SERVER_H_20220916
#define NETLOADER_SERVER_H_20220916

/** \file netloader_server.h */

#include <string>
#include <vector>
#include "netloader.h"


/** Netloader server */
class  NetLoaderServer {
 public:
   typedef NetLoaderClient::TerminalInfo TerminalInfo;
   typedef NetLoaderClient::Bundle Bundle;
   typedef NetLoaderClient::Package Package;

 private:

   struct PrivateData;
   PrivateData *d;

   void broadcast_main();
   void server_main();

 public:
   /** constructor
    * \param[in] nv netloader version to be reported
    * \param[in] sn terminal serial number
    * \param[in] m model name
    * \param[in] rel software version
    */
   NetLoaderServer(const std::string &nv, const std::string &sn, const std::string &m, const std::string &rel);

   NetLoaderServer(const NetLoaderServer &)=delete;
   NetLoaderServer &operator=(const NetLoaderServer &)=delete;

   /** destructor */
   virtual ~NetLoaderServer();

   /** start netloader server. This starts sending broadcasts and installs a server listening for incoming connections */
   bool start();

   /** stop netloader server */
   void stop();

   /** check if server is running */
   bool running() const;

   /** IO class for receiving transmitted data and sending intermediate status */
   class IO {
    public:
      /** send data
       * \param[out] buffer data to be sent
       * \param[in] size number of bytes to send
       * \return number of bytes sent. A short send indicates timeout or error.
       */
      virtual ssize_t send(const void *buffer, ssize_t size)=0;
      /** read data
       * \param[out] buffer buffer for receiving data
       * \param[in] size size of \a data in bytes
       * \return number of bytes received. A short receive indicates timeout, EOF or error.
       * If no byte was received, 0 indicates EOF and -1 indicates error and -2 indicates timeout.
       */
      virtual ssize_t receive(void *buffer, ssize_t size)=0;
   };

   /** pure virtual member to be implemented by netloader for receiving a file. After checking the parameters and
    * before receiving data sendFile needs to send "OK\000" over the IO handle
    * \param[in] io IO handle for sending "OK\000" and receiving data
    * \param[in] filename destination file name
    * \param[in] size file size
    * \param[in] mask file permissions
    * \param[in] user file user
    * \param[in] group file group
    * \param[in] type transfer type: 'F' full software download, 'P' partial software update, 'B' transfer only
    * \return Result string to be sent to netloader client
    */
   virtual std::string sendFile(IO &io,
                                const std::string &filename,
                                size_t size,
                                unsigned mask,
                                const std::string &user,
                                const std::string &group,
                                int type)=0;

   /** pure virtual member to be implemented by netloader for reset
    * \return Result string to be sent to netloader client
    */
   virtual std::string reset()=0;

   /** virtual member to handle received stop server command.
    * \return Result string to be sent to netloader client
    */
   virtual std::string stopServer()=0;

   /** pure virtual member to be implemented by netloader for set date/time
    * \param[in] datetime date an time in the format YYYYMMDDHHMMSS
    * \return Result string to be sent to netloader client
    */
   virtual std::string setDateTime(const std::string &datetime)=0;

   /** pure virtual member to be implemented by netloader for displaying a message
    * \param[in] message display message
    * \return Result string to be sent to netloader client
    */
   virtual std::string displayMessage(const std::string &message)=0;

   /** virtual member to be overloaded by netloader for getLoaderVersion
    * A default implementation is provided.
    * \return Netloader version
    */
   virtual std::string getNetLoaderVersion();

   /** pure virtual member to be implemented by netloader for terminal information
    * \param[out] info terminal info
    * \return Error code to be sent to the netloader client or "OK" to send content of \a info
    */
   virtual std::string getTerminalInfo(TerminalInfo &info)=0;

   /** pure virtual member to be implemented by netloader for terminal software information
    * \param[out] info terminal info
    * \return Error code to be sent to the netloader client or "OK" to send
    * content of \a bundles and \a packages
    */
   virtual std::string getSoftwareInfo(std::vector<Bundle> &bundles, std::vector<Package> &packages)=0;


    virtual std::string stopApplication()=0;

    virtual std::string restartApplication()=0;

};


#endif
