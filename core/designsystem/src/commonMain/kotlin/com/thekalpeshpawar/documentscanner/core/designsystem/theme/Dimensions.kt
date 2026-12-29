package com.thekalpeshpawar.documentscanner.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Spacing steps between and inside components. */
object AppSpacing {
    /** 4dp. */
    val xs = 4.dp

    /** 8dp. */
    val sm = 8.dp

    /** 12dp. */
    val md = 12.dp

    /** 16dp, the default screen margin. */
    val lg = 16.dp

    /** 20dp. */
    val xl = 20.dp

    /** 24dp. */
    val xxl = 24.dp

    /** 32dp. */
    val xxxl = 32.dp
}

/** Corner shapes. */
object AppShapes {
    /** 2dp corners for tags, thumbnails and crop handles. */
    val small = RoundedCornerShape(2.dp)

    /** 4dp corners for buttons, fields and cards. */
    val medium = RoundedCornerShape(4.dp)

    /** 6dp corners for dialogs and sheets. */
    val large = RoundedCornerShape(6.dp)
}

/** Fixed sizes. */
object AppSizes {
    /** Height of buttons and fields. */
    val control = 48.dp

    /** Smallest touch target. */
    val touch = 48.dp

    /** Side of a standard icon. */
    val icon = 24.dp

    /** Side of an icon inside a button or beside a label. */
    val iconSmall = 20.dp
}

/** Shadow heights. */
object AppElevation {
    /** Slightly raised, such as slider thumbs. */
    val low = 1.dp

    /** Floating buttons. */
    val medium = 4.dp

    /** Dialogs, sheets and snackbars. */
    val high = 12.dp
}

/** The corner shapes as Material shapes. */
internal val MaterialShapes = Shapes(
    extraSmall = AppShapes.small,
    small = AppShapes.medium,
    medium = AppShapes.medium,
    large = AppShapes.large,
    extraLarge = AppShapes.large,
)
