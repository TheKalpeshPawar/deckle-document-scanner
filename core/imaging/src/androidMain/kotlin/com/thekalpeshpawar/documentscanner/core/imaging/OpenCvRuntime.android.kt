package com.thekalpeshpawar.documentscanner.core.imaging

import com.thekalpeshpawar.documentscanner.core.imaging.opencv.OpenCvInfo
import org.opencv.android.OpenCVLoader

actual fun loadOpenCv(): String {
    check(OpenCVLoader.initLocal()) { "OpenCV native library failed to load" }
    return OpenCvInfo.nativeVersion()
}
