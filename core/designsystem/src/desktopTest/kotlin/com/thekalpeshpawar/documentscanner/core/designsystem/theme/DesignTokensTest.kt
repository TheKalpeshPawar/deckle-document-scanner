package com.thekalpeshpawar.documentscanner.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import assertk.assertThat
import assertk.assertions.containsOnly
import java.io.File
import kotlin.reflect.full.memberProperties
import kotlin.test.Test
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class DesignTokensTest {
    private val tokens = Json.parseToJsonElement(File("../../docs/design/tokens.json").readText()).jsonObject
    private val mockupOnlyRoles = setOf("paper-ink")

    @Test
    fun lightColorsMatchDesignTokens() = assertMatches("light", LightAppColors)

    @Test
    fun darkColorsMatchDesignTokens() = assertMatches("dark", DarkAppColors)

    private fun assertMatches(theme: String, colors: AppColors) {
        val expected = tokens.child("color").child(theme)
            .filterKeys { it !in mockupOnlyRoles }
            .map { (role, reference) -> role.toCamelCase() to resolve(reference.jsonPrimitive.content) }
        val actual = AppColors::class.memberProperties.associate { it.name to it.get(colors) as Color }
        assertThat(actual).containsOnly(*expected.toTypedArray())
    }

    private fun resolve(reference: String): Color {
        val (ramp, step) = reference.trim('{', '}').split('.')
        val hex = tokens.child("primitives").child("color").child(ramp).getValue(step).jsonPrimitive.content
        return Color(0xFF000000 or hex.removePrefix("#").toLong(16))
    }

    private fun JsonObject.child(name: String): JsonObject = getValue(name).jsonObject

    private fun String.toCamelCase(): String = replace(Regex("-(.)")) { it.groupValues[1].uppercase() }
}
