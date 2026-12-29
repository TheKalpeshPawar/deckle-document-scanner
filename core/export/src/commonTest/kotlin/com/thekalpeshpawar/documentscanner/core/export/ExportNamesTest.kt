package com.thekalpeshpawar.documentscanner.core.export

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isTrue
import kotlin.test.Test

class ExportNamesTest {
    @Test
    fun charactersThatAFileSystemRefusesAreReplaced() {
        assertThat(ExportNames.pdf("a/b\\c:d*e?f\"g<h>i|j\u0007")).isEqualTo("a_b_c_d_e_f_g_h_i_j_.pdf")
        assertThat(ExportNames.pdf("../../etc")).isEqualTo("_.._etc.pdf")
        assertThat(ExportNames.pdf("Scan 2026-12-27 14:05")).isEqualTo("Scan 2026-12-27 14_05.pdf")
        assertThat(ExportNames.pdf("बिजली बिल 😀")).isEqualTo("बिजली बिल 😀.pdf")
    }

    @Test
    fun namesThatMeanSomethingElseAreChanged() {
        listOf("...", " ", "").forEach { assertThat(ExportNames.pdf(it), "[$it]").isEqualTo("Document.pdf") }
        assertThat(ExportNames.pdf("con")).isEqualTo("_con.pdf")
        assertThat(ExportNames.pdf("COM1.old")).isEqualTo("_COM1.old.pdf")
        assertThat(ExportNames.pdf("Bill. .")).isEqualTo("Bill.pdf")
    }

    @Test
    fun longNamesAreCutBetweenCharacters() {
        listOf("a", "बि", "😀").forEach { part ->
            val name = ExportNames.image(part.repeat(255), 7, 1250)
            assertThat(name.encodeToByteArray().size).isLessThanOrEqualTo(255)
            assertThat(name.endsWith(" 0007.jpg")).isTrue()
            assertThat(name.encodeToByteArray().decodeToString()).isEqualTo(name)
        }
    }

    @Test
    fun imageNamesSortInPageOrder() {
        val names = (1..120).map { ExportNames.image("Bill", it, 120) }
        assertThat(names.sorted()).isEqualTo(names)
        assertThat(ExportNames.image("Bill", 9, 9)).isEqualTo("Bill 9.jpg")
    }
}
