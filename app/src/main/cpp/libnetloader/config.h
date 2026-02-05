#ifndef CONFIG_H_20221010
#define CONFIG_H_20221010

#define NETLOADER_VERSION "1.4.0"
#define NETLOADER_TIMEOUT 15000
#define NETLOADER_OPT_TIMEOUT 1000 // timeout for fields that may not be sent
#define COMMAND_SIZE_LIMIT 4096

#define IO_BUFFER_SIZE (32*1024)

#ifdef _VOS3
#define DOWNLOAD_DIR "/mnt/sysdata/data/sys_netloader/download"
#define USB_BASE_DIR "/mnt"
// restrict files shown in BASE_DIR to those prefixes:
#define USB_BASE_PATTERN {"usbstor","sdcard"}
#else
#define DOWNLOAD_DIR "/data/ota_package/"
#define USB_BASE_DIR "/media"
// restrict files shown in BASE_DIR to those prefixes:
#define USB_BASE_PATTERN {}
#endif
#endif
