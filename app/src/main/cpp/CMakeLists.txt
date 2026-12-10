cmake_minimum_required(VERSION 3.22)
project(ndijni CXX)

# Passed in from app/build.gradle.kts
if(NOT DEFINED NDI_SDK_DIR)
    message(FATAL_ERROR "NDI_SDK_DIR not set")
endif()

add_library(ndi SHARED IMPORTED)
set_target_properties(ndi PROPERTIES
    IMPORTED_LOCATION "${NDI_SDK_DIR}/Lib/${ANDROID_ABI}/libndi.so")

add_library(ndijni SHARED ndi_jni.cpp)
target_include_directories(ndijni PRIVATE "${NDI_SDK_DIR}/Include")
target_compile_features(ndijni PRIVATE cxx_std_17)
target_link_libraries(ndijni ndi jnigraphics log)
