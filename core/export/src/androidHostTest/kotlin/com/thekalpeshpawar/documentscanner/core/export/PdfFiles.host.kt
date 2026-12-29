package com.thekalpeshpawar.documentscanner.core.export

import okio.Path

actual fun shownPages(path: Path): List<ShownPage> = error("PDF tests run on Desktop or on an Android device")
