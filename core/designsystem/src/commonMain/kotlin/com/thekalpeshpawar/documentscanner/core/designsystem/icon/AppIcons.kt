package com.thekalpeshpawar.documentscanner.core.designsystem.icon

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.Res
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_app
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_arrow_left
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_arrow_up_down
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_camera
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_camera_off
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_check
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_chevron_right
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_circle_alert
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_circle_check
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_cloud
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_cloud_download
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_cloud_off
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_cloud_upload
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_crop
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_download
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_ellipsis_vertical
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_external_link
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_file_image
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_file_text
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_flip_horizontal_2
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_grip_vertical
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_image_off
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_image_plus
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_images
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_info
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_log_out
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_maximize
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_pencil
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_plus
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_refresh_cw
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_rotate_ccw
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_rotate_cw
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_scale
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_scan_line
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_search
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_settings
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_share_2
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_shield_check
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_sliders_horizontal
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_smartphone
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_trash_2
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_triangle_alert
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_undo_2
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_upload
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_wand_sparkles
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_x
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_zap
import com.thekalpeshpawar.documentscanner.core.designsystem.resources.ic_zap_off
import org.jetbrains.compose.resources.painterResource

/** The app's icons: Lucide outlines on a 24dp grid with a 1.5dp stroke. */
object AppIcons {
    val ArrowLeft: Painter @Composable get() = painterResource(Res.drawable.ic_arrow_left)
    val ArrowUpDown: Painter @Composable get() = painterResource(Res.drawable.ic_arrow_up_down)

    /** Icon of the app with its background, for the Desktop window. */
    val App: Painter @Composable get() = painterResource(Res.drawable.ic_app)
    val Camera: Painter @Composable get() = painterResource(Res.drawable.ic_camera)
    val CameraOff: Painter @Composable get() = painterResource(Res.drawable.ic_camera_off)
    val Check: Painter @Composable get() = painterResource(Res.drawable.ic_check)
    val ChevronRight: Painter @Composable get() = painterResource(Res.drawable.ic_chevron_right)
    val CircleAlert: Painter @Composable get() = painterResource(Res.drawable.ic_circle_alert)
    val CircleCheck: Painter @Composable get() = painterResource(Res.drawable.ic_circle_check)
    val Cloud: Painter @Composable get() = painterResource(Res.drawable.ic_cloud)
    val CloudDownload: Painter @Composable get() = painterResource(Res.drawable.ic_cloud_download)
    val CloudOff: Painter @Composable get() = painterResource(Res.drawable.ic_cloud_off)
    val CloudUpload: Painter @Composable get() = painterResource(Res.drawable.ic_cloud_upload)
    val Crop: Painter @Composable get() = painterResource(Res.drawable.ic_crop)
    val Download: Painter @Composable get() = painterResource(Res.drawable.ic_download)
    val EllipsisVertical: Painter @Composable get() = painterResource(Res.drawable.ic_ellipsis_vertical)
    val ExternalLink: Painter @Composable get() = painterResource(Res.drawable.ic_external_link)
    val FileImage: Painter @Composable get() = painterResource(Res.drawable.ic_file_image)
    val FileText: Painter @Composable get() = painterResource(Res.drawable.ic_file_text)
    val FlipHorizontal2: Painter @Composable get() = painterResource(Res.drawable.ic_flip_horizontal_2)
    val GripVertical: Painter @Composable get() = painterResource(Res.drawable.ic_grip_vertical)
    val ImageOff: Painter @Composable get() = painterResource(Res.drawable.ic_image_off)
    val ImagePlus: Painter @Composable get() = painterResource(Res.drawable.ic_image_plus)
    val Images: Painter @Composable get() = painterResource(Res.drawable.ic_images)
    val Info: Painter @Composable get() = painterResource(Res.drawable.ic_info)
    val LogOut: Painter @Composable get() = painterResource(Res.drawable.ic_log_out)
    val Maximize: Painter @Composable get() = painterResource(Res.drawable.ic_maximize)
    val Pencil: Painter @Composable get() = painterResource(Res.drawable.ic_pencil)
    val Plus: Painter @Composable get() = painterResource(Res.drawable.ic_plus)
    val RefreshCw: Painter @Composable get() = painterResource(Res.drawable.ic_refresh_cw)
    val RotateCcw: Painter @Composable get() = painterResource(Res.drawable.ic_rotate_ccw)
    val RotateCw: Painter @Composable get() = painterResource(Res.drawable.ic_rotate_cw)
    val Scale: Painter @Composable get() = painterResource(Res.drawable.ic_scale)
    val ScanLine: Painter @Composable get() = painterResource(Res.drawable.ic_scan_line)
    val Search: Painter @Composable get() = painterResource(Res.drawable.ic_search)
    val Settings: Painter @Composable get() = painterResource(Res.drawable.ic_settings)
    val Share2: Painter @Composable get() = painterResource(Res.drawable.ic_share_2)
    val ShieldCheck: Painter @Composable get() = painterResource(Res.drawable.ic_shield_check)
    val SlidersHorizontal: Painter @Composable get() = painterResource(Res.drawable.ic_sliders_horizontal)
    val Smartphone: Painter @Composable get() = painterResource(Res.drawable.ic_smartphone)
    val Trash2: Painter @Composable get() = painterResource(Res.drawable.ic_trash_2)
    val TriangleAlert: Painter @Composable get() = painterResource(Res.drawable.ic_triangle_alert)
    val Undo2: Painter @Composable get() = painterResource(Res.drawable.ic_undo_2)
    val Upload: Painter @Composable get() = painterResource(Res.drawable.ic_upload)
    val WandSparkles: Painter @Composable get() = painterResource(Res.drawable.ic_wand_sparkles)
    val X: Painter @Composable get() = painterResource(Res.drawable.ic_x)
    val Zap: Painter @Composable get() = painterResource(Res.drawable.ic_zap)
    val ZapOff: Painter @Composable get() = painterResource(Res.drawable.ic_zap_off)
}
