cmake_minimum_required(VERSION 3.10)
project(daylit_ppocrv5)

if(NOT DEFINED OpenCV_DIR)
    set(OpenCV_DIR ${CMAKE_CURRENT_SOURCE_DIR}/thirdparty/opencv-mobile-4.14.0-android/sdk/native/jni)
endif()
find_package(OpenCV REQUIRED core imgproc)

if(NOT DEFINED ncnn_DIR)
    set(ncnn_DIR ${CMAKE_CURRENT_SOURCE_DIR}/thirdparty/ncnn-20261020-android/${ANDROID_ABI}/lib/cmake/ncnn)
endif()
find_package(ncnn REQUIRED)

add_library(daylit_ppocrv5 SHARED
    ppocrv5.cpp
    ppocrv5_jni.cpp
)

target_link_libraries(daylit_ppocrv5
    ncnn
    ${OpenCV_LIBS}
    jnigraphics
    android
    log
)
