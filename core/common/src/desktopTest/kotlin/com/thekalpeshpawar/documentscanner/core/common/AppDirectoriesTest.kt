package com.thekalpeshpawar.documentscanner.core.common

import assertk.assertThat
import assertk.assertions.isEqualTo
import java.io.File
import kotlin.test.Test

class AppDirectoriesTest {
    private val home = File("home").absoluteFile
    private val custom = File("custom").absoluteFile

    @Test
    fun linuxSeparatesDataAndConfig() {
        val directories = AppDirectories("Linux", home) { null }
        assertThat(directories.data).isEqualTo(home.resolve(".local/share/documentscanner"))
        assertThat(directories.config).isEqualTo(home.resolve(".config/documentscanner"))
    }

    @Test
    fun linuxFollowsXdgVariables() {
        val directories = AppDirectories("Linux", home) { if (it == "XDG_DATA_HOME") custom.path else null }
        assertThat(directories.data).isEqualTo(custom.resolve("documentscanner"))
        assertThat(directories.config).isEqualTo(home.resolve(".config/documentscanner"))
    }

    @Test
    fun emptyAndRelativeVariablesAreIgnored() {
        listOf("", "relative").forEach { value ->
            assertThat(AppDirectories("Linux", home) { value }.data).isEqualTo(home.resolve(".local/share/documentscanner"))
        }
    }

    @Test
    fun macUsesApplicationSupport() {
        val directories = AppDirectories("Mac OS X", home) { custom.path }
        assertThat(directories.data).isEqualTo(home.resolve("Library/Application Support/DocumentScanner"))
        assertThat(directories.config).isEqualTo(directories.data)
    }

    @Test
    fun windowsUsesLocalAppData() {
        val directories = AppDirectories("Windows 11", home) { if (it == "LOCALAPPDATA") custom.path else null }
        assertThat(directories.data).isEqualTo(custom.resolve("DocumentScanner"))
        assertThat(AppDirectories("Windows 11", home) { null }.data).isEqualTo(home.resolve("AppData/Local/DocumentScanner"))
    }
}
