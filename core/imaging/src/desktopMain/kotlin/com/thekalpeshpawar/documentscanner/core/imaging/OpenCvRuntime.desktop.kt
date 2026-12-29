package com.thekalpeshpawar.documentscanner.core.imaging

import com.thekalpeshpawar.documentscanner.core.imaging.opencv.OpenCvInfo
import nu.pattern.OpenCV

actual fun loadOpenCv(): String {
    OpenCV.loadLocally()
    return OpenCvInfo.nativeVersion()
}
