package com.thekalpeshpawar.documentscanner.core.database

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlin.test.Test

class MatchExpressionTest {
    @Test
    fun everyWordBecomesAPrefix() = assertThat(matchExpression("  gst\tinv ")).isEqualTo("\"gst\"* \"inv\"*")

    @Test
    fun quotesAndOperatorsAreLiteral() =
        assertThat(matchExpression("a\"b OR c*")).isEqualTo("\"a\"\"b\"* \"OR\"* \"c*\"*")

    @Test
    fun blankTextHasNoExpression() = assertThat(matchExpression(" \n\u0000 ")).isNull()

    @Test
    fun symbolsAloneHaveNoExpression() = assertThat(matchExpression("₹ -- \"")).isNull()

    @Test
    fun hindiWordIsKeptWhole() = assertThat(matchExpression("बिजली")).isEqualTo("\"बिजली\"*")
}
