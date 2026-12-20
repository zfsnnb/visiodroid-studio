LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := vdswebres
LOCAL_SRC_FILES := vdswebres.cpp
LOCAL_CPPFLAGS := -O3 -flto -fvisibility=hidden -fvisibility-inlines-hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2 -ffunction-sections -fdata-sections -fno-ident -fno-asynchronous-unwind-tables
LOCAL_CFLAGS := -O3 -flto -fvisibility=hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2 -ffunction-sections -fdata-sections
LOCAL_LDLIBS := -llog -ldl -lz
LOCAL_LDFLAGS := -flto -Wl,--exclude-libs,ALL -Wl,--gc-sections -Wl,-z,relro -Wl,-z,now -Wl,-z,noexecstack -Wl,--strip-all
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := vdsnode
LOCAL_SRC_FILES := vdsnode.cpp
LOCAL_CPPFLAGS := -O3 -flto -fvisibility=hidden -fvisibility-inlines-hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2 -ffunction-sections -fdata-sections -fno-ident -fno-asynchronous-unwind-tables
LOCAL_CFLAGS := -O3 -flto -fvisibility=hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2 -ffunction-sections -fdata-sections
LOCAL_LDLIBS := -llog -ldl
LOCAL_LDFLAGS := -flto -Wl,--exclude-libs,ALL -Wl,--gc-sections -Wl,-z,relro -Wl,-z,now -Wl,-z,noexecstack -Wl,--strip-all
include $(BUILD_SHARED_LIBRARY)
