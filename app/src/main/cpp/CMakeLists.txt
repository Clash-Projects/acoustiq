cmake_minimum_required(VERSION 3.22.1)
project(acoustiq_native LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# Support 16 KB page sizes on Android 15+ (e.g. Galaxy S25 / Pixel 9+)
add_link_options("-Wl,-z,max-page-size=16384")

find_package(oboe REQUIRED CONFIG)

# Direct Oboe Exclusive (MMAP) AAudio output stream
# (USB DAC output is handled by :decent-usb-audio-driver)
add_library(
    acoustiq_audio
    SHARED
    DirectOutputStream.cpp
    DirectOutputBridge.cpp
    DspChain.cpp
    DspBridge.cpp
    DsdDecimator.cpp
    DsdBridge.cpp
)
target_include_directories(acoustiq_audio PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_options(
    acoustiq_audio
    PRIVATE
    $<$<CONFIG:Debug>:-O2>
    -Wall
    -Wextra
)
target_link_libraries(acoustiq_audio PRIVATE oboe::oboe log)
