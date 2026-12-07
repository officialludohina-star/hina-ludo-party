# appguard — chhoti native (.so) library jo signature / package check karti hai,
# taake ye logic decompiled Kotlin source mein seedha na dikhe (jadx / apktool se).
# Asal rok ab bhi SERVER par hai (app_gate.go) — ye sirf app ke andar ki offline check ko chhupata hai.
cmake_minimum_required(VERSION 3.22.1)
project(appguard LANGUAGES C)

add_library(appguard SHARED appguard.c sha256.c)

find_library(log-lib log)
target_link_libraries(appguard ${log-lib})

# Symbol chhupao: sirf JNI_OnLoad / Java_... exported rahen, baaqi (sha256 helpers waghera) .so mein nazar na aayen
set_target_properties(appguard PROPERTIES C_VISIBILITY_PRESET hidden)
target_compile_options(appguard PRIVATE -fvisibility=hidden -O2)
