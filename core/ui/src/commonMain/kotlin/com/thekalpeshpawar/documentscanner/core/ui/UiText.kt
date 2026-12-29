package com.thekalpeshpawar.documentscanner.core.ui

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Text a ViewModel hands to the UI without resolving it. */
sealed interface UiText {
    /** Text that is already final, such as a document name. */
    data class Plain(val value: String) : UiText

    /** A string resource with its format arguments. */
    data class Resource(val id: StringResource, val args: List<Any> = emptyList()) : UiText

    /** The text in the current language, inside a composable. */
    @Composable
    fun asString(): String = when (this) {
        is Plain -> value
        is Resource -> stringResource(id, *args.toTypedArray())
    }

    /** The text in the current language, outside composition. */
    suspend fun resolve(): String = when (this) {
        is Plain -> value
        is Resource -> getString(id, *args.toTypedArray())
    }
}
