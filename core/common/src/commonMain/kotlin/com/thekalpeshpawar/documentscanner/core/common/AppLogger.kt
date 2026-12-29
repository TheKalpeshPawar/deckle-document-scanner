package com.thekalpeshpawar.documentscanner.core.common

import co.touchlab.kermit.Logger

/** Creates the app's logger for one component, tagged with [tag], for example `"Imaging"`. */
fun appLogger(tag: String): Logger = Logger.withTag(tag)
