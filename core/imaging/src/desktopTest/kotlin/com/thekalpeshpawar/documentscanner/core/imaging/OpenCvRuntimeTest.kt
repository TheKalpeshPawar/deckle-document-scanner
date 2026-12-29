package com.thekalpeshpawar.documentscanner.core.imaging

import kotlin.test.Test
import kotlin.test.assertTrue

class OpenCvRuntimeTest {

    @Test
    fun loadOpenCv_onDesktop_reportsTheBundledNativeVersion() {
        val version = loadOpenCv()

        assertTrue(version.startsWith("4."), "unexpected OpenCV version $version")
    }
}
