cmake_minimum_required(VERSION 3.22.1)

project(vdswebres)

add_library(vdswebres SHARED vdswebres.cpp)

set(VDS_HARDEN_COMPILE -fvisibility=hidden -fvisibility-inlines-hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2 -ffunction-sections -fdata-sections)
set(VDS_HARDEN_LINK -Wl,-z,relro -Wl,-z,now -Wl,-z,noexecstack -Wl,--gc-sections -Wl,--exclude-libs,ALL -Wl,--strip-all)
target_compile_options(vdswebres PRIVATE ${VDS_HARDEN_COMPILE})
target_link_options(vdswebres PRIVATE ${VDS_HARDEN_LINK})

find_library(log-lib log)
find_library(dl-lib dl)
find_library(z-lib z)

target_link_libraries(vdswebres ${log-lib} ${dl-lib} ${z-lib})
