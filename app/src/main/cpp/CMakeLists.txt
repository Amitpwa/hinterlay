cmake_minimum_required(VERSION 3.22.1)
project(hinterlay_audio C)

# RNNoise (xiph, BSD licence; see rnnoise/COPYING): the on-device neural noise remover for voice-overs
# and clip sound. Its weights are loaded from assets/audio/rnnoise.bin at run time.
file(GLOB RNNOISE_SRC rnnoise/src/*.c)
add_library(hlaudio SHARED hl_audio.c ${RNNOISE_SRC})
target_include_directories(hlaudio PRIVATE rnnoise/include rnnoise/src)
target_compile_definitions(hlaudio PRIVATE HAVE_CONFIG_H)
target_compile_options(hlaudio PRIVATE -O3 -ffast-math -fvisibility=hidden -Wno-unused-parameter -Wno-unused-function)
target_link_libraries(hlaudio m log)
target_link_options(hlaudio PRIVATE -Wl,--gc-sections -Wl,-z,max-page-size=16384)
