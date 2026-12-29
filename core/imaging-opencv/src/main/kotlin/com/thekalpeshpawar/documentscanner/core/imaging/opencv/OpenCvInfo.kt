package com.thekalpeshpawar.documentscanner.core.imaging.opencv

import org.opencv.core.Core

/** OpenCV code shared by Android and Desktop, compiled against the OpenCV 4.9 Java API; each platform supplies the native runtime. */
object OpenCvInfo {
    /** Version reported by the loaded native library, for example `"4.14.0"`. */
    fun nativeVersion(): String = Core.getVersionString()
}
