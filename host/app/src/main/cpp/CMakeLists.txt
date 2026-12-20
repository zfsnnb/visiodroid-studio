cmake_minimum_required(VERSION 3.10.2)

# The project is built from shared storage on Android. Ninja's mtime based
# regeneration can loop forever there when filesystem timestamps are unstable.
set(CMAKE_SUPPRESS_REGENERATION ON)

project(vds_native LANGUAGES C CXX ASM)

# AndroidIDE can launch Gradle with a stale or missing TMPDIR. Clang needs a
# writable temporary directory when preprocessing PRoot's assembly loader.
set(VDS_NATIVE_TMP_DIR "${CMAKE_CURRENT_BINARY_DIR}/vds-native-tmp")
file(MAKE_DIRECTORY "${VDS_NATIVE_TMP_DIR}")
set(VDS_NATIVE_COMPILER_LAUNCHER
    "${CMAKE_COMMAND};-E;env;TMPDIR=${VDS_NATIVE_TMP_DIR};TMP=${VDS_NATIVE_TMP_DIR};TEMP=${VDS_NATIVE_TMP_DIR}")
set(CMAKE_C_COMPILER_LAUNCHER "${VDS_NATIVE_COMPILER_LAUNCHER}")
set(CMAKE_CXX_COMPILER_LAUNCHER "${VDS_NATIVE_COMPILER_LAUNCHER}")
set(CMAKE_ASM_COMPILER_LAUNCHER "${VDS_NATIVE_COMPILER_LAUNCHER}")

add_library(vds_node_embed SHARED vds_node_embed.cpp)
add_library(termux SHARED termux.c)

# ── VDS 编译加固 ────────────────────────────────────────────────────────────
# -O3 + -flto（Link Time Optimization）：跨 TU 内联 + 消除可识别函数边界，
#   显著提高静态分析（IDA/Ghidra/AI）的还原成本。
# -fno-ident / -fno-asynchronous-unwind-tables：剔除编译器版本标识与
#   .eh_frame 中的大量地址信息，降低符号化与回溯可读性。
# 若目标 NDK 对 -flto 支持异常，可回退为 -O3（移除 -flto 与 -flto=auto）。
set(VDS_HARDEN_COMPILE
    -O3
    -flto=auto
    -fvisibility=hidden
    -fvisibility-inlines-hidden
    -fstack-protector-strong
    -D_FORTIFY_SOURCE=2
    -ffunction-sections
    -fdata-sections
    -fno-ident
    -fno-asynchronous-unwind-tables)
set(VDS_HARDEN_LINK
    -Wl,-z,relro
    -Wl,-z,now
    -Wl,-z,noexecstack
    -Wl,--gc-sections
    -Wl,--exclude-libs,ALL
    -Wl,--strip-all)
target_compile_options(vds_node_embed PRIVATE ${VDS_HARDEN_COMPILE})
target_link_options(vds_node_embed PRIVATE ${VDS_HARDEN_LINK})
target_link_options(termux PRIVATE ${VDS_HARDEN_LINK} -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384)

find_library(log-lib log)
find_library(dl-lib dl)

target_compile_features(vds_node_embed PRIVATE cxx_std_17)

target_link_libraries(vds_node_embed ${log-lib} ${dl-lib})

add_subdirectory(proot)