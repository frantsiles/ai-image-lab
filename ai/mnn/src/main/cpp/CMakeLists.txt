cmake_minimum_required(VERSION 3.22)
project(mnn_jni CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# libMNN.so y sus encabezados los deja la tarea buildMnn (ver ai/mnn/build.gradle.kts)
add_library(MNN SHARED IMPORTED)
set_target_properties(MNN PROPERTIES IMPORTED_LOCATION ${MNN_LIB_DIR}/${ANDROID_ABI}/libMNN.so)

add_library(mnn_jni SHARED mnn_jni.cpp)
target_include_directories(mnn_jni PRIVATE ${MNN_INCLUDE_DIR})
target_link_libraries(mnn_jni MNN log)
