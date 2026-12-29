package com.thekalpeshpawar.documentscanner.feature.settings

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.thekalpeshpawar.documentscanner.core.common.AppVersion
import com.thekalpeshpawar.documentscanner.core.common.Result
import com.thekalpeshpawar.documentscanner.core.data.SettingsRepository
import com.thekalpeshpawar.documentscanner.core.drive.SignInError
import com.thekalpeshpawar.documentscanner.core.model.settings.AppPreferences
import com.thekalpeshpawar.documentscanner.core.model.settings.DocumentSortOrder
import com.thekalpeshpawar.documentscanner.core.model.settings.ExportFormat
import com.thekalpeshpawar.documentscanner.core.model.settings.SyncConnection
import com.thekalpeshpawar.documentscanner.core.model.settings.TelemetryConsent
import com.thekalpeshpawar.documentscanner.core.model.transform.PageFilter
import com.thekalpeshpawar.documentscanner.core.sync.SyncError
import com.thekalpeshpawar.documentscanner.core.ui.toUiText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone

private class FakeSettings : SettingsRepository {
    override val appPreferences = MutableStateFlow(AppPreferences())
    override val telemetryConsent = MutableStateFlow(TelemetryConsent())

    override suspend fun updateAppPreferences(change: (AppPreferences) -> AppPreferences) = appPreferences.update(change)

    override suspend fun setTelemetryConsent(consent: TelemetryConsent) {
        telemetryConsent.value = consent
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val settings = FakeSettings()
    private val sync = FakeDriveSync()
    private val now = Instant.fromEpochSeconds(100)
    private val clock = object : Clock {
        override fun now() = this@SettingsViewModelTest.now
    }

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun viewModel() = SettingsViewModel(settings, AppVersion("0.1.0 (1)"), clock, { TimeZone.UTC }, sync)

    @Test
    fun `every choice is saved without changing the others`() {
        val viewModel = viewModel()
        listOf(
            SettingsAction.OnFilterClick(PageFilter.SHARPEN),
            SettingsAction.OnExportFormatClick(ExportFormat.IMAGES),
            SettingsAction.OnSortOrderClick(DocumentSortOrder.NAME_ASC),
            SettingsAction.OnDetectEdgesChange(false),
            SettingsAction.OnSyncConnectionClick(SyncConnection.WIFI_AND_MOBILE_DATA),
        ).forEach(viewModel::onAction)
        val expected = AppPreferences(
            PageFilter.SHARPEN,
            ExportFormat.IMAGES,
            DocumentSortOrder.NAME_ASC,
            detectsEdges = false,
            syncConnection = SyncConnection.WIFI_AND_MOBILE_DATA,
        )
        assertThat(settings.appPreferences.value).isEqualTo(expected)
        assertThat(viewModel.state.value.preferences).isEqualTo(expected)
    }

    @Test
    fun `both answers count as an answer and can be changed`() {
        val viewModel = viewModel()
        listOf(false, true, false).forEach { answer ->
            viewModel.onAction(SettingsAction.OnCrashReportsChange(answer))
            assertThat(settings.telemetryConsent.value).isEqualTo(TelemetryConsent(answer, TelemetryConsent.CURRENT_VERSION, now))
            assertThat(viewModel.state.value.sendsCrashReports).isEqualTo(answer)
        }
        assertThat(settings.telemetryConsent.value.needsPrompt(TelemetryConsent.CURRENT_VERSION)).isFalse()
    }

    @Test
    fun `connecting fetches the documents of the account`() {
        val viewModel = viewModel()
        viewModel.onAction(SettingsAction.OnConnectClick)
        assertThat(sync.calls).containsExactly("connect", "refresh")
        sync.lastSync.value = Instant.fromEpochSeconds(1_800_000_000)
        val drive = viewModel.state.value.drive
        assertThat(drive.email to drive.lastSync).isEqualTo("name@example.com" to "2027-01-15 08:00")
        assertThat(drive.isConnecting).isFalse()
        viewModel.onAction(SettingsAction.OnDisconnectClick)
        assertThat(viewModel.state.value.drive).isEqualTo(DriveState(lastSync = "2027-01-15 08:00"))
    }

    @Test
    fun `connection can only be chosen where mobile data exists`() {
        assertThat(viewModel().state.value.drive.connection).isNull()
        sync.canChooseConnection = true
        assertThat(viewModel().state.value.drive.connection).isEqualTo(SyncConnection.WIFI)
    }

    @Test
    fun `failed sign-in is explained unless the user closed it`() {
        val viewModel = viewModel()
        listOf(SignInError.NO_CONNECTION, SignInError.CANCELLED).forEach { error ->
            sync.signInResult = Result.Error(error)
            viewModel.onAction(SettingsAction.OnConnectClick)
            assertThat(viewModel.state.value.drive).isEqualTo(DriveState(error = error.toUiText()))
        }
        assertThat(sync.calls).containsExactly("connect", "connect")
    }

    @Test
    fun `expired sign-in offers to sign in again`() {
        sync.signedIn()
        val viewModel = viewModel()
        sync.refreshResult = Result.Error(SyncError.SIGN_IN_REQUIRED)
        viewModel.onAction(SettingsAction.OnRefreshClick)
        assertThat(viewModel.state.value.drive.needsSignIn).isTrue()
        sync.refreshResult = Result.Success(Unit)
        viewModel.onAction(SettingsAction.OnConnectClick)
        assertThat(viewModel.state.value.drive).isEqualTo(DriveState(email = "name@example.com"))
    }

    @Test
    fun `consent to an older text is shown as off and asked again`() {
        settings.telemetryConsent.value = TelemetryConsent(true, TelemetryConsent.CURRENT_VERSION - 1, now)
        assertThat(viewModel().state.value.sendsCrashReports).isFalse()
        assertThat(settings.telemetryConsent.value.needsPrompt(TelemetryConsent.CURRENT_VERSION)).isTrue()
    }
}
