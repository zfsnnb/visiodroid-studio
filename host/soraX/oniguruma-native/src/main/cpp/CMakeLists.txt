cmake_minimum_required(VERSION 3.22.1)

# Shared storage can report unstable mtimes to Ninja. Android Gradle Plugin
# already regenerates this build tree when its inputs change; disabling Ninja's
# timestamp-based regeneration prevents endless "manifest still dirty" loops.
set(CMAKE_SUPPRESS_REGENERATION ON)

project("oniguruma-binding")

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -ffile-prefix-map=${CMAKE_CURRENT_SOURCE_DIR}=. -ffile-prefix-map=${CMAKE_CURRENT_BINARY_DIR}=. -g0")
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -fvisibility=hidden -ffile-prefix-map=${CMAKE_CURRENT_SOURCE_DIR}=. -ffile-prefix-map=${CMAKE_CURRENT_BINARY_DIR}=. -g0")

set(BUILD_TEST OFF CACHE BOOL "Disable oniguruma tests" FORCE)
# Build onig as a STATIC library. Shared onig triggers CMake's
# cmake_symlink_library step (libonig.so. -> libonig.so), which cannot
# create symlinks on Android shared storage (/storage/emulated/0 FUSE)
# -> "Permission denied". Static onig has no symlink at all and is only
# consumed by oniguruma-binding, so behavior is unchanged.
set(BUILD_SHARED_LIBS OFF CACHE BOOL "Build onig as static" FORCE)
add_subdirectory(oniguruma EXCLUDE_FROM_ALL)

add_library("oniguruma-binding" SHARED binding.cpp)

target_link_libraries("oniguruma-binding" PUBLIC onig)