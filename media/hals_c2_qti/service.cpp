//
// Reconstructed 64-bit QTI Media Codec2 1.0 HAL Service
// Based on stock sunstone vendor.qti.media.c2@1.0-service
//

#define LOG_TAG "vendor.qti.media.c2@1.0-service"

#include <dlfcn.h>
#include <signal.h>
#include <string.h>

#include <memory>
#include <string>

#include <C2Component.h>
#include <android/hardware/media/c2/1.0/IComponentStore.h>
#include <binder/ProcessState.h>
#include <codec2/hidl/1.0/ComponentStore.h>
#include <hidl/HidlTransportSupport.h>
#include <log/log.h>
#include <minijail.h>

namespace {

constexpr const char* kBaseSeccompPolicyPath =
#ifdef __LP64__
    "/vendor/etc/seccomp_policy/codec2.vendor.base-arm64.policy";
#else
    "/vendor/etc/seccomp_policy/codec2.vendor.base-arm.policy";
#endif

constexpr const char* kExtSeccompPolicyPath =
#ifdef __LP64__
    "/vendor/etc/seccomp_policy/codec2.vendor.ext-arm64.policy";
#else
    "/vendor/etc/seccomp_policy/codec2.vendor.ext-arm.policy";
#endif

constexpr const char* kCoreLibName = "libqcodec2_core.so";
constexpr const char* kFactoryGetterSymbol = "QC2ComponentStoreFactoryGetter";

class QC2ComponentStoreFactory {
public:
    virtual ~QC2ComponentStoreFactory() = default;
    virtual std::shared_ptr<C2ComponentStore> getStore() = 0;
};

using QC2ComponentStoreFactoryGetter_t = QC2ComponentStoreFactory* (*)(int major, int minor);

}  // namespace

int main(int argc, char** argv) {
    signal(SIGPIPE, SIG_IGN);

#ifdef __LP64__
    ALOGD("media HW codec (64-bit) service starting...");
#else
    ALOGD("media HW codec (32-bit) service starting...");
#endif

    android::SetUpMinijail(kBaseSeccompPolicyPath, kExtSeccompPolicyPath);

    if (argc > 0 && argv != nullptr && argv[0] != nullptr) {
        strlcpy(argv[0], "media.hwcodec", strlen(argv[0]));
    }

    android::ProcessState::initWithDriver("/dev/vndbinder");
    android::ProcessState::self()->startThreadPool();
    android::hardware::configureRpcThreadpool(8, true);

    void* handle = dlopen(kCoreLibName, RTLD_LAZY);
    if (handle == nullptr) {
        ALOGE("QC2HALService: failed to open %s: %s", kCoreLibName, dlerror());
        return 0;
    }

    auto getter = reinterpret_cast<QC2ComponentStoreFactoryGetter_t>(
        dlsym(handle, kFactoryGetterSymbol));
    if (getter == nullptr) {
        ALOGE("QC2HALService: failed to load symbol %s: %s", kFactoryGetterSymbol, dlerror());
        dlclose(handle);
        return 0;
    }

    QC2ComponentStoreFactory* factory = getter(1, 0);
    if (factory == nullptr) {
        ALOGE("QC2HALService: failed to get Store factory !");
        dlclose(handle);
        return 0;
    }

    using android::hardware::media::c2::V1_0::IComponentStore;
    using android::hardware::media::c2::V1_0::utils::ComponentStore;

    android::sp<IComponentStore> service = new ComponentStore(factory->getStore());
    if (service == nullptr) {
        ALOGE("Cannot create Codec2's IComponentStore default service.");
        dlclose(handle);
        return 0;
    }

    if (service->registerAsService("default") != android::OK) {
        ALOGE("Cannot register Codec2's IComponentStore default service...");
        dlclose(handle);
        return 0;
    }

    ALOGI("Codec2's IComponentStore default service created.");
    android::hardware::joinRpcThreadpool();
    return 0;
}
