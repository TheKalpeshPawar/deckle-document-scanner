package com.thekalpeshpawar.documentscanner.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppShapes
import com.thekalpeshpawar.documentscanner.core.designsystem.theme.AppTheme

/** Modifier that outlines a control while it has keyboard focus. */
@Composable
internal fun focusRing(shape: Shape = AppShapes.medium): Modifier = FocusRingElement(AppTheme.colors.focusRing, shape)

private data class FocusRingElement(val color: Color, val shape: Shape) : ModifierNodeElement<FocusRingNode>() {
    override fun create() = FocusRingNode(color, shape)

    override fun update(node: FocusRingNode) {
        node.color = color
        node.shape = shape
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "focusRing"
    }
}

private class FocusRingNode(var color: Color, var shape: Shape) :
    Modifier.Node(),
    FocusEventModifierNode,
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {

    private var showsRing = false

    override fun onFocusEvent(focusState: FocusState) {
        val shows = focusState.hasFocus && currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard
        if (shows != showsRing) {
            showsRing = shows
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!showsRing) return
        val offset = 3.dp.toPx()
        val outline = shape.createOutline(
            Size(size.width + 2 * offset, size.height + 2 * offset),
            layoutDirection,
            this,
        )
        translate(-offset, -offset) {
            drawOutline(outline, color, style = Stroke(2.dp.toPx()))
        }
    }
}
