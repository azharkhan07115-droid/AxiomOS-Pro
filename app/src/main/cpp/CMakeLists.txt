cmake_minimum_required(VERSION 3.22.1)
project(axiom_render LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(axiom_render SHARED axiom_render.cpp)

target_compile_options(axiom_render PRIVATE
    -O3
    -ffast-math
    -fno-exceptions
    -fno-rtti
    -fvisibility=hidden
    -Wall
    -Wextra
)

# Android 15/16/17 mandatory 16 KB ELF page alignment
target_link_options(axiom_render PRIVATE
    -Wl,-z,max-page-size=16384
    -Wl,--gc-sections
)

find_library(log-lib log)
find_library(jnigraphics-lib jnigraphics)

target_link_libraries(axiom_render
    ${log-lib}
    ${jnigraphics-lib}
)
