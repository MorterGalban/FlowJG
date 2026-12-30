cmake_minimum_required(VERSION 3.22.1)
project(jonaflow_native LANGUAGES C CXX ASM)

set(THIRD_PARTY_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party")
set(SNES9X_DIR "${THIRD_PARTY_DIR}/snes9x2010-master")
set(QUICKNES_DIR "${THIRD_PARTY_DIR}/QuickNES_Core-master")
set(GPSP_DIR "${THIRD_PARTY_DIR}/gpsp-master")

# ------------------------------------------------------------------------------
# 1. SNES Core: Snes9x 2010 (libsnes9x2010.so)
# ------------------------------------------------------------------------------
set(SNES9X_COMM "${SNES9X_DIR}/libretro/libretro-common")
set(SNES9X_SOURCES
    ${SNES9X_DIR}/src/apu.c
    ${SNES9X_DIR}/src/hdpack.c
    ${SNES9X_DIR}/src/bsx.c
    ${SNES9X_DIR}/src/bsflash.c
    ${SNES9X_DIR}/src/c4emu.c
    ${SNES9X_DIR}/src/cheats.c
    ${SNES9X_DIR}/src/controls.c
    ${SNES9X_DIR}/src/cpu.c
    ${SNES9X_DIR}/src/cpuexec.c
    ${SNES9X_DIR}/src/dsp.c
    ${SNES9X_DIR}/src/fxemu.c
    ${SNES9X_DIR}/src/fxhires.c
    ${SNES9X_DIR}/src/globals.c
    ${SNES9X_DIR}/src/memmap.c
    ${SNES9X_DIR}/src/obc1.c
    ${SNES9X_DIR}/src/msu1.c
    ${SNES9X_DIR}/src/msu1_pack.c
    ${SNES9X_DIR}/src/ppu.c
    ${SNES9X_DIR}/src/sa1.c
    ${SNES9X_DIR}/src/sdd1.c
    ${SNES9X_DIR}/src/seta.c
    ${SNES9X_DIR}/src/snapshot.c
    ${SNES9X_DIR}/src/spc7110.c
    ${SNES9X_DIR}/src/srtc.c
    ${SNES9X_DIR}/src/tile.c
    ${SNES9X_DIR}/src/hwregisters.c
    ${SNES9X_DIR}/filter/snes_ntsc.c
    ${SNES9X_DIR}/libretro/libretro.c
    ${SNES9X_COMM}/streams/memory_stream.c
    ${SNES9X_COMM}/rthreads/rthreads.c
    ${SNES9X_COMM}/rthreads/retro_eventcount.c
    ${SNES9X_COMM}/formats/png/rpng.c
    ${SNES9X_COMM}/formats/png/rpng_encode.c
    ${SNES9X_COMM}/formats/png/rpng_apng.c
    ${SNES9X_COMM}/file/rpng_file.c
    ${SNES9X_COMM}/features/features_cpu.c
    ${SNES9X_COMM}/formats/image_transfer.c
    ${SNES9X_COMM}/formats/webp/rwebp.c
    ${SNES9X_COMM}/formats/vp8/rvp8.c
    ${SNES9X_COMM}/formats/dds/rdds.c
    ${SNES9X_COMM}/streams/trans_stream.c
    ${SNES9X_COMM}/streams/trans_stream_pipe.c
    ${SNES9X_COMM}/streams/trans_stream_deflate.c
    ${SNES9X_COMM}/encodings/encoding_deflate.c
    ${SNES9X_COMM}/encodings/encoding_crc32.c
    ${SNES9X_COMM}/streams/interface_stream.c
    ${SNES9X_COMM}/streams/rzip_stream.c
    ${SNES9X_COMM}/compat/compat_posix_string.c
    ${SNES9X_COMM}/compat/compat_strcasestr.c
    ${SNES9X_COMM}/compat/compat_snprintf.c
    ${SNES9X_COMM}/compat/compat_strl.c
    ${SNES9X_COMM}/compat/fopen_utf8.c
    ${SNES9X_COMM}/encodings/encoding_utf.c
    ${SNES9X_COMM}/file/file_path.c
    ${SNES9X_COMM}/file/file_path_io.c
    ${SNES9X_COMM}/memmap/memalign.c
    ${SNES9X_COMM}/streams/file_stream.c
    ${SNES9X_COMM}/streams/file_stream_transforms.c
    ${SNES9X_COMM}/string/stdstring.c
    ${SNES9X_COMM}/string/rstrtod.c
    ${SNES9X_COMM}/time/rtime.c
    ${SNES9X_COMM}/vfs/vfs_implementation.c
    ${SNES9X_COMM}/vfs/vfs_hybrid.c
    ${SNES9X_COMM}/file/retro_dirent.c
)

add_library(snes9x2010 SHARED ${SNES9X_SOURCES})
target_include_directories(snes9x2010 PRIVATE
    ${SNES9X_DIR}/libretro
    ${SNES9X_DIR}/src
    ${SNES9X_COMM}/include
)
target_compile_definitions(snes9x2010 PRIVATE
    __LIBRETRO__
    FRONTEND_SUPPORTS_RGB565
    INLINE=inline
    HAVE_THREADS
    HAVE_RPNG
    HAVE_RWEBP
    HAVE_RDDS
)
target_compile_options(snes9x2010 PRIVATE -O2 -ffast-math -funroll-loops -Wno-everything)
target_link_libraries(snes9x2010 log android m)

# ------------------------------------------------------------------------------
# 2. NES Core: QuickNES (libquicknes.so)
# ------------------------------------------------------------------------------
set(QUICKNES_COMM "${QUICKNES_DIR}/libretro/libretro-common")
set(QUICKNES_SOURCES
    ${QUICKNES_DIR}/libretro/libretro.c
    ${QUICKNES_DIR}/nes_emu/Blip_Buffer.c
    ${QUICKNES_DIR}/nes_emu/Effects_Buffer.c
    ${QUICKNES_DIR}/nes_emu/Multi_Buffer.c
    ${QUICKNES_DIR}/nes_emu/Nes_Apu.c
    ${QUICKNES_DIR}/nes_emu/Nes_Buffer.c
    ${QUICKNES_DIR}/nes_emu/Nes_Cart.c
    ${QUICKNES_DIR}/nes_emu/Nes_Core.c
    ${QUICKNES_DIR}/nes_emu/Nes_Cpu.c
    ${QUICKNES_DIR}/nes_emu/Nes_Cpu_Vt.c
    ${QUICKNES_DIR}/nes_emu/Nes_Emu.c
    ${QUICKNES_DIR}/nes_emu/Nes_Fds_Apu.c
    ${QUICKNES_DIR}/nes_emu/Nes_Fme7_Apu.c
    ${QUICKNES_DIR}/nes_emu/Nes_Mapper.c
    ${QUICKNES_DIR}/nes_emu/Nes_Mmc5_Apu.c
    ${QUICKNES_DIR}/nes_emu/Nes_Namco_Apu.c
    ${QUICKNES_DIR}/nes_emu/Nes_Ppu.c
    ${QUICKNES_DIR}/nes_emu/Nes_Ppu_Rendering.c
    ${QUICKNES_DIR}/nes_emu/Nes_State.c
    ${QUICKNES_DIR}/nes_emu/Nes_Vrc6_Apu.c
    ${QUICKNES_DIR}/nes_emu/Nes_Vrc7.c
    ${QUICKNES_DIR}/nes_emu/Nes_Vs.c
    ${QUICKNES_DIR}/nes_emu/Nes_Vt.c
    ${QUICKNES_DIR}/nes_emu/Nes_Vt369.c
    ${QUICKNES_DIR}/nes_emu/emu2413.c
    ${QUICKNES_DIR}/nes_emu/nes_ntsc.c
    ${QUICKNES_DIR}/nes_emu/nes_util.c
)

add_library(quicknes SHARED ${QUICKNES_SOURCES})
target_include_directories(quicknes PRIVATE
    ${QUICKNES_DIR}
    ${QUICKNES_DIR}/nes_emu
    ${QUICKNES_DIR}/libretro
    ${QUICKNES_COMM}/include
)
target_compile_definitions(quicknes PRIVATE
    ANDROID
    __LIBRETRO__
)
target_compile_options(quicknes PRIVATE -O2 -Wno-everything)
target_link_libraries(quicknes log m)

# ------------------------------------------------------------------------------
# 3. GBA Core: gpSP (libgpsp.so) - ARMv7 Dynarec + RGB565
# ------------------------------------------------------------------------------
set(GPSP_COMM "${GPSP_DIR}/libretro/libretro-common")
set(GPSP_SOURCES
    ${GPSP_DIR}/bios_data.S
    ${GPSP_DIR}/arm/arm_stub.S
    ${GPSP_DIR}/main.c
    ${GPSP_DIR}/cpu.c
    ${GPSP_DIR}/cpu_threaded.c
    ${GPSP_DIR}/gba_memory.c
    ${GPSP_DIR}/video.c
    ${GPSP_DIR}/savestate.c
    ${GPSP_DIR}/input.c
    ${GPSP_DIR}/sound.c
    ${GPSP_DIR}/cheats.c
    ${GPSP_DIR}/memmap.c
    ${GPSP_DIR}/serial.c
    ${GPSP_DIR}/gbp.c
    ${GPSP_DIR}/rfu.c
    ${GPSP_DIR}/serial_proto.c
    ${GPSP_DIR}/link_bus.c
    ${GPSP_DIR}/link_sio.c
    ${GPSP_DIR}/libretro/libretro.c
    ${GPSP_DIR}/gba_cc_lut.c
    ${GPSP_COMM}/compat/compat_posix_string.c
    ${GPSP_COMM}/compat/compat_strl.c
    ${GPSP_COMM}/compat/fopen_utf8.c
    ${GPSP_COMM}/encodings/encoding_utf.c
    ${GPSP_COMM}/file/file_path.c
    ${GPSP_COMM}/file/file_path_io.c
    ${GPSP_COMM}/streams/file_stream.c
    ${GPSP_COMM}/string/stdstring.c
    ${GPSP_COMM}/time/rtime.c
    ${GPSP_COMM}/vfs/vfs_implementation.c
)

add_library(gpsp SHARED ${GPSP_SOURCES})
target_include_directories(gpsp PRIVATE
    ${GPSP_DIR}
    ${GPSP_DIR}/libretro
    ${GPSP_COMM}/include
)
target_compile_definitions(gpsp PRIVATE
    __LIBRETRO__
    FRONTEND_SUPPORTS_RGB565
    INLINE=inline
    ARM_ARCH
    MMAP_JIT_CACHE
    HAVE_DYNAREC
)
target_compile_options(gpsp PRIVATE
    $<$<COMPILE_LANGUAGE:C>:-O2 -marm -Wno-everything>
    $<$<COMPILE_LANGUAGE:ASM>:-marm>
)
target_link_libraries(gpsp log m)

# ------------------------------------------------------------------------------
# 4. JonaFlow JNI Libretro Host (libjonaflow_jni.so)
# ------------------------------------------------------------------------------
add_library(jonaflow_jni SHARED jonaflow_jni.cpp)
target_include_directories(jonaflow_jni PRIVATE
    ${SNES9X_COMM}/include
)
target_link_libraries(jonaflow_jni log android dl)
