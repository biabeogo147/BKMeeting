#include <dlfcn.h>
#include <stdint.h>
#include <stdio.h>

#include "QNN/HTP/QnnHtpDevice.h"
#include "QNN/QnnInterface.h"

namespace {

#define QNN_IFACE(qnn) ((qnn)->QNN_INTERFACE_VER_NAME)

void DefaultQnnLogCallback(const char* fmt, QnnLog_Level_t level, uint64_t timestamp, va_list args) {
  printf("[qnn][level=%d][ts=%llu] ",
         static_cast<int>(level),
         static_cast<unsigned long long>(timestamp));
  vprintf(fmt, args);
  printf("\n");
}

void PrintQnnResult(const char* label, const QnnInterface_t* qnn, Qnn_ErrorHandle_t result) {
  const char* message = nullptr;
  if (qnn != nullptr && QNN_IFACE(qnn).errorGetMessage != nullptr) {
    QNN_IFACE(qnn).errorGetMessage(result, &message);
  }

  if (message != nullptr) {
    printf("%s => %u (%s)\n", label, static_cast<unsigned>(result), message);
  } else {
    printf("%s => %u\n", label, static_cast<unsigned>(result));
  }
}

void PrintDeviceInfo(const QnnDevice_HardwareDeviceInfo_t& hw_device) {
  if (hw_device.version != QNN_DEVICE_HARDWARE_DEVICE_INFO_VERSION_1) {
    printf("  hardware device version=%d\n", static_cast<int>(hw_device.version));
    return;
  }

  printf("  deviceId=%u numCores=%u\n",
         static_cast<unsigned>(hw_device.v1.deviceId),
         static_cast<unsigned>(hw_device.v1.numCores));

  if (hw_device.v1.deviceInfoExtension == nullptr) {
    printf("  deviceInfoExtension=<null>\n");
    return;
  }

  auto* htp_info =
      reinterpret_cast<QnnHtpDevice_DeviceInfoExtension_t*>(hw_device.v1.deviceInfoExtension);
  printf("  devType=%d\n", static_cast<int>(htp_info->devType));
  if (htp_info->devType == QNN_HTP_DEVICE_TYPE_ON_CHIP) {
    printf("  socModel=%u arch=%d signedPdSupport=%s dlbcSupport=%s vtcmSizeMb=%zu\n",
           static_cast<unsigned>(htp_info->onChipDevice.socModel),
           static_cast<int>(htp_info->onChipDevice.arch),
           htp_info->onChipDevice.signedPdSupport ? "true" : "false",
           htp_info->onChipDevice.dlbcSupport ? "true" : "false",
           htp_info->onChipDevice.vtcmSize);
  }
}

void AttemptDeviceCreate(
    const char* label,
    const QnnInterface_t* qnn,
    Qnn_LogHandle_t log_handle,
    const QnnDevice_Config_t** configs
) {
  Qnn_DeviceHandle_t device = nullptr;
  Qnn_ErrorHandle_t result = QNN_IFACE(qnn).deviceCreate(log_handle, configs, &device);
  PrintQnnResult(label, qnn, result);
  if (result == QNN_SUCCESS && device != nullptr && QNN_IFACE(qnn).deviceFree != nullptr) {
    Qnn_ErrorHandle_t free_result = QNN_IFACE(qnn).deviceFree(device);
    PrintQnnResult("deviceFree", qnn, free_result);
  }
}

const QnnInterface_t* SelectQnnInterface(const QnnInterface_t** providers, uint32_t count) {
  if (providers == nullptr || count == 0) {
    return nullptr;
  }

  const QnnInterface_t* selected = providers[0];
  for (uint32_t index = 1; index < count; ++index) {
    const QnnInterface_t* candidate = providers[index];
    if (candidate == nullptr) {
      continue;
    }
    if (candidate->apiVersion.coreApiVersion.major > selected->apiVersion.coreApiVersion.major) {
      selected = candidate;
      continue;
    }
    if (candidate->apiVersion.coreApiVersion.major == selected->apiVersion.coreApiVersion.major &&
        candidate->apiVersion.coreApiVersion.minor > selected->apiVersion.coreApiVersion.minor) {
      selected = candidate;
      continue;
    }
    if (candidate->apiVersion.coreApiVersion.major == selected->apiVersion.coreApiVersion.major &&
        candidate->apiVersion.coreApiVersion.minor == selected->apiVersion.coreApiVersion.minor &&
        candidate->apiVersion.coreApiVersion.patch > selected->apiVersion.coreApiVersion.patch) {
      selected = candidate;
    }
  }

  return selected;
}

}  // namespace

int main(int argc, char** argv) {
  const char* backend_library = argc > 1 ? argv[1] : "libQnnHtp.so";
  printf("backend_library=%s\n", backend_library);

  void* handle = dlopen(backend_library, RTLD_NOW | RTLD_GLOBAL);
  if (handle == nullptr) {
    printf("dlopen failed: %s\n", dlerror());
    return 1;
  }

  using GetProvidersFn = Qnn_ErrorHandle_t (*)(const QnnInterface_t***, uint32_t*);
  auto get_providers = reinterpret_cast<GetProvidersFn>(dlsym(handle, "QnnInterface_getProviders"));
  if (get_providers == nullptr) {
    printf("dlsym(QnnInterface_getProviders) failed: %s\n", dlerror());
    dlclose(handle);
    return 2;
  }

  const QnnInterface_t** providers = nullptr;
  uint32_t num_providers = 0;
  Qnn_ErrorHandle_t result = get_providers(&providers, &num_providers);
  printf("QnnInterface_getProviders => %u providers=%u\n",
         static_cast<unsigned>(result),
         static_cast<unsigned>(num_providers));
  if (result != QNN_SUCCESS || providers == nullptr || num_providers == 0) {
    dlclose(handle);
    return 3;
  }

  const QnnInterface_t* qnn = SelectQnnInterface(providers, num_providers);
  if (qnn == nullptr) {
    printf("No valid QNN interface selected.\n");
    dlclose(handle);
    return 4;
  }

  printf("coreApiVersion=%u.%u.%u backendApiVersion=%u.%u.%u\n",
         static_cast<unsigned>(qnn->apiVersion.coreApiVersion.major),
         static_cast<unsigned>(qnn->apiVersion.coreApiVersion.minor),
         static_cast<unsigned>(qnn->apiVersion.coreApiVersion.patch),
         static_cast<unsigned>(qnn->apiVersion.backendApiVersion.major),
         static_cast<unsigned>(qnn->apiVersion.backendApiVersion.minor),
         static_cast<unsigned>(qnn->apiVersion.backendApiVersion.patch));

  Qnn_LogHandle_t log_handle = nullptr;
  if (QNN_IFACE(qnn).logCreate != nullptr) {
    result = QNN_IFACE(qnn).logCreate(DefaultQnnLogCallback, QNN_LOG_LEVEL_VERBOSE, &log_handle);
    PrintQnnResult("logCreate", qnn, result);
  } else {
    printf("logCreate unavailable on selected provider\n");
  }

  if (QNN_IFACE(qnn).backendGetBuildId != nullptr) {
    const char* build_id = nullptr;
    result = QNN_IFACE(qnn).backendGetBuildId(&build_id);
    PrintQnnResult("backendGetBuildId", qnn, result);
    if (result == QNN_SUCCESS && build_id != nullptr) {
      printf("backendBuildId=%s\n", build_id);
    }
  }

  Qnn_BackendHandle_t backend = nullptr;
  if (QNN_IFACE(qnn).backendCreate != nullptr) {
    result = QNN_IFACE(qnn).backendCreate(log_handle, nullptr, &backend);
    PrintQnnResult("backendCreate", qnn, result);
    if (result != QNN_SUCCESS) {
      if (QNN_IFACE(qnn).logFree != nullptr && log_handle != nullptr) {
        Qnn_ErrorHandle_t free_log_result = QNN_IFACE(qnn).logFree(log_handle);
        PrintQnnResult("logFree", qnn, free_log_result);
      }
      dlclose(handle);
      return 5;
    }
  } else {
    printf("backendCreate unavailable on selected provider\n");
  }

  const QnnDevice_PlatformInfo_t* platform_info = nullptr;
  if (QNN_IFACE(qnn).deviceGetPlatformInfo != nullptr) {
    result = QNN_IFACE(qnn).deviceGetPlatformInfo(log_handle, &platform_info);
    PrintQnnResult("deviceGetPlatformInfo", qnn, result);
  }

  uint32_t first_device_id = 0;
  uint32_t first_soc_model = 0;
  QnnHtpDevice_Arch_t first_arch = QNN_HTP_DEVICE_ARCH_NONE;
  bool signed_pd_supported = false;

  if (platform_info != nullptr && platform_info->version == QNN_DEVICE_PLATFORM_INFO_VERSION_1) {
    printf("numHwDevices=%u\n", static_cast<unsigned>(platform_info->v1.numHwDevices));
    for (uint32_t index = 0; index < platform_info->v1.numHwDevices; ++index) {
      printf("hwDevice[%u]\n", static_cast<unsigned>(index));
      const QnnDevice_HardwareDeviceInfo_t& hw_device = platform_info->v1.hwDevices[index];
      PrintDeviceInfo(hw_device);
      if (index == 0 && hw_device.version == QNN_DEVICE_HARDWARE_DEVICE_INFO_VERSION_1 &&
          hw_device.v1.deviceInfoExtension != nullptr) {
        auto* htp_info =
            reinterpret_cast<QnnHtpDevice_DeviceInfoExtension_t*>(hw_device.v1.deviceInfoExtension);
        first_device_id = hw_device.v1.deviceId;
        if (htp_info->devType == QNN_HTP_DEVICE_TYPE_ON_CHIP) {
          first_soc_model = htp_info->onChipDevice.socModel;
          first_arch = htp_info->onChipDevice.arch;
          signed_pd_supported = htp_info->onChipDevice.signedPdSupport;
        }
      }
    }

    QnnDevice_Config_t platform_info_config = QNN_DEVICE_CONFIG_INIT;
    platform_info_config.option = QNN_DEVICE_CONFIG_OPTION_PLATFORM_INFO;
    platform_info_config.hardwareInfo = const_cast<QnnDevice_PlatformInfo_t*>(platform_info);
    const QnnDevice_Config_t* platform_info_configs[] = {&platform_info_config, nullptr};
    AttemptDeviceCreate("deviceCreate(platformInfo)", qnn, log_handle, platform_info_configs);
  }

  AttemptDeviceCreate("deviceCreate(null)", qnn, log_handle, nullptr);

  QnnHtpDevice_CustomConfig_t soc_custom = {};
  QnnDevice_Config_t soc_config = QNN_DEVICE_CONFIG_INIT;
  const QnnDevice_Config_t* soc_configs[] = {&soc_config, nullptr};
  if (first_soc_model > 0) {
    soc_custom.option = QNN_HTP_DEVICE_CONFIG_OPTION_SOC;
    soc_custom.socModel = first_soc_model;
    soc_config.option = QNN_DEVICE_CONFIG_OPTION_CUSTOM;
    soc_config.customConfig = &soc_custom;
    AttemptDeviceCreate("deviceCreate(soc)", qnn, log_handle, soc_configs);
  }

  QnnHtpDevice_CustomConfig_t arch_custom = {};
  QnnDevice_Config_t arch_config = QNN_DEVICE_CONFIG_INIT;
  const QnnDevice_Config_t* arch_configs[] = {&arch_config, nullptr};
  if (first_arch != QNN_HTP_DEVICE_ARCH_NONE) {
    arch_custom.option = QNN_HTP_DEVICE_CONFIG_OPTION_ARCH;
    arch_custom.arch.deviceId = first_device_id;
    arch_custom.arch.arch = first_arch;
    arch_config.option = QNN_DEVICE_CONFIG_OPTION_CUSTOM;
    arch_config.customConfig = &arch_custom;
    AttemptDeviceCreate("deviceCreate(arch)", qnn, log_handle, arch_configs);
  }

  QnnHtpDevice_CustomConfig_t soc_and_arch_custom[2] = {};
  QnnDevice_Config_t soc_and_arch_config[2] = {QNN_DEVICE_CONFIG_INIT, QNN_DEVICE_CONFIG_INIT};
  const QnnDevice_Config_t* soc_and_arch_configs[] = {
      &soc_and_arch_config[0], &soc_and_arch_config[1], nullptr};
  if (first_soc_model > 0 && first_arch != QNN_HTP_DEVICE_ARCH_NONE) {
    soc_and_arch_custom[0].option = QNN_HTP_DEVICE_CONFIG_OPTION_SOC;
    soc_and_arch_custom[0].socModel = first_soc_model;
    soc_and_arch_config[0].option = QNN_DEVICE_CONFIG_OPTION_CUSTOM;
    soc_and_arch_config[0].customConfig = &soc_and_arch_custom[0];

    soc_and_arch_custom[1].option = QNN_HTP_DEVICE_CONFIG_OPTION_ARCH;
    soc_and_arch_custom[1].arch.deviceId = first_device_id;
    soc_and_arch_custom[1].arch.arch = first_arch;
    soc_and_arch_config[1].option = QNN_DEVICE_CONFIG_OPTION_CUSTOM;
    soc_and_arch_config[1].customConfig = &soc_and_arch_custom[1];

    AttemptDeviceCreate("deviceCreate(soc+arch)", qnn, log_handle, soc_and_arch_configs);
  }

  QnnHtpDevice_CustomConfig_t signed_pd_custom = {};
  QnnDevice_Config_t signed_pd_config = QNN_DEVICE_CONFIG_INIT;
  const QnnDevice_Config_t* signed_pd_configs[] = {&signed_pd_config, nullptr};
  signed_pd_custom.option = QNN_HTP_DEVICE_CONFIG_OPTION_SIGNEDPD;
  signed_pd_custom.useSignedProcessDomain.deviceId = first_device_id;
  signed_pd_custom.useSignedProcessDomain.useSignedProcessDomain = false;
  signed_pd_config.option = QNN_DEVICE_CONFIG_OPTION_CUSTOM;
  signed_pd_config.customConfig = &signed_pd_custom;
  AttemptDeviceCreate("deviceCreate(signedPd=false)", qnn, log_handle, signed_pd_configs);

  if (signed_pd_supported) {
    signed_pd_custom.useSignedProcessDomain.useSignedProcessDomain = true;
    AttemptDeviceCreate("deviceCreate(signedPd=true)", qnn, log_handle, signed_pd_configs);
  } else {
    printf("signedPdSupport=false on first device\n");
  }

  if (platform_info != nullptr && QNN_IFACE(qnn).deviceFreePlatformInfo != nullptr) {
    result = QNN_IFACE(qnn).deviceFreePlatformInfo(nullptr, platform_info);
    PrintQnnResult("deviceFreePlatformInfo", qnn, result);
  }

  if (backend != nullptr && QNN_IFACE(qnn).backendFree != nullptr) {
    result = QNN_IFACE(qnn).backendFree(backend);
    PrintQnnResult("backendFree", qnn, result);
  }

  if (log_handle != nullptr && QNN_IFACE(qnn).logFree != nullptr) {
    result = QNN_IFACE(qnn).logFree(log_handle);
    PrintQnnResult("logFree", qnn, result);
  }

  dlclose(handle);
  return 0;
}
