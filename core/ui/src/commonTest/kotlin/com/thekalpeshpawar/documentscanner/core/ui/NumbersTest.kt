package com.thekalpeshpawar.documentscanner.core.ui

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

class NumbersTest {
    @Test
    fun threeDigitsStayUngrouped() = assertThat(999.toGroupedString()).isEqualTo("999")

    @Test
    fun fourDigitsGetOneSeparator() = assertThat(1000.toGroupedString()).isEqualTo("1,000")

    @Test
    fun largestValueIsGrouped() = assertThat(Int.MAX_VALUE.toGroupedString()).isEqualTo("2,147,483,647")

    @Test
    fun smallestValueKeepsItsSign() = assertThat(Int.MIN_VALUE.toGroupedString()).isEqualTo("-2,147,483,648")
}
