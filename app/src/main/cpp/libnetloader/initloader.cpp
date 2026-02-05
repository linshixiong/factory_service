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
#include <jni.h>
#include <sys/system_properties.h>
#include <android/log.h>


#define WAIT_FOR_USB 10 // wait 10s for USB stick to be detected

using namespace std;

static mutex mtx;
static enum {
    Run, Stop, Reboot
} status;
static condition_variable cond;
int r;
static JavaVM *mJvm;
static jclass mClazz;
static jmethodID mSystemUpdateMethod;
static jmethodID mPackageInstallMethod;
static jmethodID mRebootSystemMethod;
static jmethodID mGetSerialNumberMethod;
static jmethodID mGetKernelVersionMethod;
static jmethodID mSetDateTimeMethod;
static jmethodID mRestartApplicationMethod;
static jmethodID mStopApplicationMethod;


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

static JNIEnv *get_env() {
    if (mJvm == NULL) return NULL;
    JNIEnv *env = NULL;

    int status = mJvm->GetEnv((void **) &env, JNI_VERSION_1_4);
    if (status == JNI_EDETACHED || env == NULL) {
        status = mJvm->AttachCurrentThread(&env, NULL);
        if (status < 0) {
            env = NULL;
        }
    }
    return env;
}

static void reboot_system() {
    JNIEnv *env = get_env();
    env->CallStaticVoidMethod(mClazz, mRebootSystemMethod);
}

static void set_date_time(const string &datetime) {
    JNIEnv *env = get_env();
    env->CallStaticVoidMethod(mClazz, mSetDateTimeMethod, env->NewStringUTF(datetime.c_str()));
}

static void restart_application() {
    JNIEnv *env = get_env();
    env->CallStaticVoidMethod(mClazz, mRestartApplicationMethod);
}

/**
 * Stop the application via JNI call
 */
static void stop_application() {
    JNIEnv *env = get_env();
    env->CallStaticVoidMethod(mClazz, mStopApplicationMethod);
}

/**
 * Get device serial number via JNI call
 * @return Serial number as string
 */
static string get_serial_number() {
    JNIEnv *env = get_env();
    jstring result = (jstring) env->CallStaticObjectMethod(mClazz, mGetSerialNumberMethod);
    const char *c_str = env->GetStringUTFChars(result, NULL);
    __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "get_serial_number %s", c_str);
    env->ReleaseStringUTFChars(result, c_str);
    return std::string(c_str);
}

/**
 * Get kernel version via JNI call
 * @return Kernel version as string
 */
static string get_kernel_version() {
    JNIEnv *env = get_env();
    jstring result = (jstring) env->CallStaticObjectMethod(mClazz, mGetKernelVersionMethod);
    const char *c_str = env->GetStringUTFChars(result, NULL);
    __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "get_kernel_version %s", c_str);
    env->ReleaseStringUTFChars(result, c_str);
    return std::string(c_str);
}

/**
 * Callback function to provide terminal information based on requested ID
 * @param data User data pointer (unused)
 * @param id Terminal information type identifier
 * @param buffer Output buffer to store the information
 * @param size Size of the output buffer
 */
static void terminfo_cb(void *data, enum NetLoaderTerminalInfo id, char *buffer, size_t size) {
    string s;

    switch (id) {
        case NETINFO_SERIAL:
            s = getSerial();
            break;
        case NETINFO_MODEL_NAME:
            s = getModel();
            break;
        case NETINFO_SOFTWARE_VERSION:
            s = getSoftwareVersion();
            break;
        case NETINFO_ROOTFS_VERSION:
            s = getRootFSVersion();
            break;
        case NETINFO_PART_NUMBER:
            s = getPartNumber();
            break;
        case NETINFO_HW_REVISION:
            s = getHWRevision();
            break;
        case NETINFO_KERNEL_VERSION:
            s = getKernel();
            break;
        case NETINFO_UBOOT_VERSION:
            s = getUBoot();
            break;
        case NETINFO_VAULT_VERSION:
            s = getVault();
            break;
        case NETINFO_SBI_VERSION:
            s = getSBI();
            break;
        case NETINFO_RFS_SECURITY_VERSION:
            s = getRFSSecurity();
            break;
        case NETINFO_SRED_VERSION:
            s = getSRED();
            break;
        case NETINFO_OPEN_PROTOCOL_VERSION:
            s = getOpenProtocol();
            break;
        case NETINFO_DISCRETIONARY_DATA:
            s = getDiscretionary();
            break;
        case NETINFO_KEY_STATUS:
            s = getKeyStatus();
            break;
        case NETINFO_MSR_HTDES_STATUS:
            s = getMsrHTdesStatus();
            break;
    }

    strncpy(buffer, s.c_str(), size - 1);
    buffer[size - 1] = 0;
}

static void status_cb(void *data,
                      enum NetLoaderStatus st,
                      const char *msg,
                      int progress) {
    unique_lock<mutex> l(mtx);
    switch (st) {
        case NETLD_REBOOT_REQUESTED:
            status = Reboot;
            reboot_system();
            cond.notify_one();
            break;
        case NETLD_STOP_REQUESTED:
            status = Stop;
            netloader_stop();
            cond.notify_one();
            break;
        case NETLD_SET_TIME:
            __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "NETLD_SET_TIME time=%s ", msg);
            set_date_time(msg);
            break;
        case NETLD_RESTART_APPLICATION:
            __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "restart application");
            restart_application();
            break;
        case NETLD_STOP_APPLICATION:
            __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "stop application");
            stop_application();
            break;
        default:
            if (st >= NETLD_DOWNLOAD_FILE) printf("%s (%d%%)\n", msg, progress);
            else printf("%s\n", msg);
            break;
    }
}

static enum NetLoaderInstallResult install_cb(void *data, const char **files) {
    vector<string> swlist;
    for (unsigned cnt = 0; files[cnt]; cnt++) swlist.push_back(files[cnt]);
    string dispfile;
    for (auto &&i: swlist) {
        if (!dispfile.empty()) dispfile += ", ";
        dispfile += basename(i);
    }

    JNIEnv *env = get_env();

    __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "install_cb file=%s ", dispfile.c_str());


    jstring file = env->NewStringUTF(dispfile.c_str());
    string suffixStr = dispfile.substr(dispfile.find_last_of('.') + 1);

    if (suffixStr == "apk") {
        jboolean result = env->CallStaticBooleanMethod(mClazz, mPackageInstallMethod, file);
        __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "install_cb result=%d", result);

        status_cb(0, !result ? NETLD_INSTALL_ERROR : NETLD_INSTALL_OK, dispfile.c_str(),
                  100);
        return !result ? NETINST_FAIL : NETINST_OK;
    } else if (suffixStr == "zip") {
        jboolean result = env->CallStaticBooleanMethod(mClazz, mSystemUpdateMethod, file);
        __android_log_print(ANDROID_LOG_DEBUG, "NETLOADER", "install_cb result=%d", result);


        status_cb(0, !result ? NETLD_INSTALL_ERROR : NETLD_INSTALL_OK, dispfile.c_str(), 100);
        return !result ? NETINST_FAIL : NETINST_OK;
    } else {
        return NETINST_INVALID_PARAM;
    }
}


JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    mJvm = vm;
    JNIEnv *env = NULL;
    jint result = -1;
    jclass tmpClazz = NULL;
    if (vm->GetEnv((void **) &env, JNI_VERSION_1_4) != JNI_OK) {
        goto bail;
    }
    tmpClazz = env->FindClass("com/verifone/maintenance/NetLoaderApi");

    mClazz = (jclass) env->NewGlobalRef(tmpClazz);
    mSystemUpdateMethod = env->GetStaticMethodID(mClazz, "startSystemUpdate",
                                                 "(Ljava/lang/String;)Z");
    mPackageInstallMethod = env->GetStaticMethodID(mClazz, "startInstallPackage",
                                                   "(Ljava/lang/String;)Z");
    mRebootSystemMethod = env->GetStaticMethodID(mClazz, "rebootSystem",
                                                 "()V");
    mGetSerialNumberMethod = env->GetStaticMethodID(mClazz, "getSerialNumber",
                                                    "()Ljava/lang/String;");
    mSetDateTimeMethod = env->GetStaticMethodID(mClazz, "setDateTime",
                                                "(Ljava/lang/String;)V");
    mRestartApplicationMethod = env->GetStaticMethodID(mClazz, "restartApplication",
                                                       "()V");
    mStopApplicationMethod = env->GetStaticMethodID(mClazz, "stopApplication",
                                                    "()V");
    mGetKernelVersionMethod = env->GetStaticMethodID(mClazz, "getKernelVersion",
                                                     "()Ljava/lang/String;");
    return JNI_VERSION_1_6;
    bail:
    return JNI_VERSION_1_6;
}


extern "C"
JNIEXPORT jint JNICALL
Java_com_verifone_maintenance_NetLoaderApi_startNetloaderServer(JNIEnv *env, jobject thiz) {
    // TODO: implement startNetloaderServer()

    return netloader_start(DOWNLOAD_DIR, terminfo_cb, status_cb, install_cb, 0);;
}
extern "C"
JNIEXPORT jint JNICALL
Java_com_verifone_maintenance_NetLoaderApi_stopNetloaderServer(JNIEnv *env, jobject thiz) {
    // TODO: implement stopNetloaderServer()
    netloader_stop();
    return status == Stop;
}

////////////////////////////////////////////////////////////////////////////////
////////////////////////////////////////////////////////////////////////////////
////////////////// Provide the specific access functions      //////////////////
////////////////////////////////////////////////////////////////////////////////
////////////////////////////////////////////////////////////////////////////////
static string readFile(const char *filename) {
    FILE *fp = fopen(filename, "rb");
    if (!fp) return "";
    string r;
    size_t n;
    char buffer[1024];
    do {
        n = fread(buffer, 1, sizeof(buffer), fp);
        if (n) r.append(buffer, buffer + n);
    } while (n == sizeof(buffer));
    fclose(fp);
    return r;
}

static string getSerial() {
    return get_serial_number();
}

static string getModel() {
    char value[PROP_VALUE_MAX] = {0};
    int ret = __system_property_get("ro.product.model", value);
    string result = value;
    return result;
}

static string getSoftwareVersion() {
    char value[PROP_VALUE_MAX] = {0};
    int ret = __system_property_get("ro.build.display.id", value);
    string result = value;
    return result;
}

static string getRootFSVersion() {
    // get the device root fs version
    // ...
    //return info.rootfsversion;
    return "";
}

static string getPartNumber() {
    // get the device part number
    // ...
    //return info.partNumber;
    char value[PROP_VALUE_MAX] = {0};
    int ret = __system_property_get("persist.vendor.sys.mib.part_number", value);
    string result = value;
    return result;
}

static string getHWRevision() {
    // get the device HW revision
    // ...
    //return info.hwRevision;
    char value[PROP_VALUE_MAX] = {0};
    int ret = __system_property_get("persist.vendor.sys.mib.hw_revision", value);
    string result = value;
    return result;
}

static string getKernel() {
    // get the Linux kernel version
    // ...
    //return info.kernelVersion;
    return get_kernel_version();
}

static string getUBoot() {
    // get the boot loader version
    // ...
    //return info.bootloaderVersion;
    return "";
}

static string getVault() {
    // no vault on the ff base
    return "";
}

static string getSBI() {
    // no SBI on the ff base
    return "";
}

static string getRFSSecurity() {
    // no vault on the ff base
    return "";
}

static string getSRED() {
    // no SRED on the ff base
    return "";
}

static string getOpenProtocol() {
    // no openProtocol on the ff base
    return "";
}

static string getDiscretionary() {
    // provide netloader broadcast Discretionary Number
    return "";
}

static string getKeyStatus() {
    // no keys on the ff base
    return "";
}

static string getMsrHTdesStatus() {
    // no msr on the ff base
    return "";
}
