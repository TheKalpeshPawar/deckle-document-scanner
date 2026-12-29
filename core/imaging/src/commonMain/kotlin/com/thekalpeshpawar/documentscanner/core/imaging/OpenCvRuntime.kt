package com.thekalpeshpawar.documentscanner.core.imaging

/** Loads the platform's OpenCV native library and returns its version, for example `"4.14.0"`. */
expect fun loadOpenCv(): String
