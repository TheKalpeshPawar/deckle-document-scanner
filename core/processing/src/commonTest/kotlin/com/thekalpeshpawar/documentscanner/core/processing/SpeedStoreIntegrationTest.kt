package com.thekalpeshpawar.documentscanner.core.processing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.SYSTEM

class SpeedStoreIntegrationTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "speeds-${Uuid.random()}"

    @AfterTest
    fun deleteFolder() = FileSystem.SYSTEM.deleteRecursively(folder)

    @Test
    fun averageFollowsNewPagesSeparatelyForEachKind() = runTest {
        val file = PreferenceDataStoreFactory.createWithPath(scope = backgroundScope) { folder / "test.preferences_pb" }
        val speeds = DataStoreSpeedStore(file)
        assertThat(speeds.averages.first()).isEmpty()
        speeds.add(WorkKind.OCR, 1.seconds)
        speeds.add(WorkKind.OCR, 2.seconds)
        speeds.add(WorkKind.WARP, 150.milliseconds)
        val expected = mapOf(WorkKind.OCR to 1200.milliseconds, WorkKind.WARP to 150.milliseconds)
        assertThat(speeds.averages.first()).isEqualTo(expected)
        assertThat(DataStoreSpeedStore(file).averages.first()).isEqualTo(expected)
    }
}
