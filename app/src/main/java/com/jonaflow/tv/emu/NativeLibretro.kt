package com.jonaflow.tv.emu

import android.view.Surface

object NativeLibretro {
    init {
        System.loadLibrary("jonaflow_jni")
    }

    external fun nativeLoadCoreAndGame(
        coreLibName: String,
        romPath: String,
        romBytes: ByteArray?,
        saveDir: String
    ): Boolean

    external fun nativeSetSurface(surface: Surface?)
    external fun nativeSetInputMasks(p1Mask: Int, p2Mask: Int)
    external fun nativeStepFrame(): ShortArray?
    external fun nativeGetSampleRate(): Double
    external fun nativeGetFps(): Double
    external fun nativeReset()
    external fun nativeSaveState(path: String): Boolean
    external fun nativeLoadState(path: String): Boolean
    external fun nativeUnload()
}
