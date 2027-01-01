cmake_minimum_required(VERSION 3.22.1)
project(filesctrl_nfs C)

# libnfs (BSD/LGPL-2.1) is fetched at build time and linked statically into one .so.
include(FetchContent)
FetchContent_Declare(
    libnfs
    GIT_REPOSITORY https://github.com/sahlberg/libnfs.git
    # Pinned to an exact commit (a tag can be moved): libnfs 8.1.0. A server can no longer write into freed memory
    # or past the end of a buffer through a READ reply. Not 8.0.1: its branch lacks "ZDR: enforce the maxsize
    # bound", without which a malicious server could overflow fixed-size buffers such as NFSv4 file handles.
    GIT_TAG 5c48d277783073a1be5aa3ce8ff1ca9a690c20a0
    # Three later upstream repairs for answers of a malicious or broken server; each file names its commit. The files of
    # libnfs are put back first, so that this also works a second time. A patch that doesn't apply fails the build.
    # Left for the next libnfs release: 4530914 (a pending connect isn't cancelled on closing), d213ffa (a leak when a
    # folder is listed) and 9888a18 (one refused nested export makes the whole mount fail).
    PATCH_COMMAND git checkout -q -- .
    COMMAND git apply
        ${CMAKE_CURRENT_SOURCE_DIR}/patches/1-empty-file-handle.patch
        ${CMAKE_CURRENT_SOURCE_DIR}/patches/2-wrong-free-after-create.patch
        ${CMAKE_CURRENT_SOURCE_DIR}/patches/3-check-nfs4-operation-status.patch
)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(ENABLE_TLS OFF CACHE STRING "" FORCE)
set(ENABLE_KRB5 OFF CACHE STRING "" FORCE)
set(ENABLE_RDMA OFF CACHE STRING "" FORCE)
set(ENABLE_TESTS OFF CACHE BOOL "" FORCE)
set(ENABLE_UTILS OFF CACHE BOOL "" FORCE)
set(ENABLE_EXAMPLES OFF CACHE BOOL "" FORCE)
set(ENABLE_DOCUMENTATION OFF CACHE BOOL "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
FetchContent_MakeAvailable(libnfs)

add_library(filesctrl_nfs SHARED nfs_jni.c)
target_include_directories(filesctrl_nfs PRIVATE
    ${libnfs_SOURCE_DIR}/include
    ${libnfs_SOURCE_DIR}/include/nfsc
    ${libnfs_SOURCE_DIR}/mount
    ${libnfs_BINARY_DIR})
target_compile_options(filesctrl_nfs PRIVATE -Wall -Wno-unused-parameter)
target_link_libraries(filesctrl_nfs PRIVATE nfs)
if(ANDROID)
    target_link_libraries(filesctrl_nfs PRIVATE log)
endif()
# 16 KB page alignment (required for new apps on Android 15+ devices).
target_link_options(filesctrl_nfs PRIVATE "-Wl,-z,max-page-size=16384")
