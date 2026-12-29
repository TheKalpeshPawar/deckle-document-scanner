package com.thekalpeshpawar.documentscanner.core.model.settings

import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import kotlin.time.Instant

/** Format a document is exported in. */
enum class ExportFormat { PDF, IMAGES }

/** Order of the document list. */
enum class DocumentSortOrder { LAST_MODIFIED_DESC, NAME_ASC }

/** Connections over which a phone or tablet syncs documents. */
enum class SyncConnection { WIFI, WIFI_AND_MOBILE_DATA }

/** User preferences; kept on this device only. */
data class AppPreferences(
    val defaultFilter: PageFilter = PageFilter.ORIGINAL,
    val defaultExportFormat: ExportFormat = ExportFormat.PDF,
    val documentSortOrder: DocumentSortOrder = DocumentSortOrder.LAST_MODIFIED_DESC,
    /** True when the corners of new pages are detected; otherwise they keep the full frame. */
    val detectsEdges: Boolean = true,
    val syncConnection: SyncConnection = SyncConnection.WIFI,
)

/**
 * The user's crash-reporting consent; kept on this device only.
 * [consentVersion] is the version of the consent text the user answered; [decidedAt] is null until they answered.
 */
data class TelemetryConsent(
    val crashReportingEnabled: Boolean = false,
    val consentVersion: Int = 0,
    val decidedAt: Instant? = null,
) {
    /** True when the user must be asked, because they never answered or the consent text changed. */
    fun needsPrompt(currentVersion: Int): Boolean = decidedAt == null || consentVersion != currentVersion

    /** True when crash reports may be sent under consent text [currentVersion]. */
    fun allowsCrashReporting(currentVersion: Int): Boolean =
        crashReportingEnabled && !needsPrompt(currentVersion)

    companion object {
        /** Version of the consent text that the app shows now; a changed text asks every user again. */
        const val CURRENT_VERSION = 1
    }
}
