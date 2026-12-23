cmake_minimum_required(VERSION 3.22.1)
project("ligerconnect")

add_library(
        ligerconnect
        SHARED
        liger_connect.cpp
)

find_library(log-lib log)

target_link_libraries(
        ligerconnect
        ${log-lib}
)
