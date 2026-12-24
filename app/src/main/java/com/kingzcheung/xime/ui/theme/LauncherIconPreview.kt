package com.kingzcheung.xime.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import com.kingzcheung.xime.R

/** HyPy Twin Marks：桌面入口切换仍保留，图标统一品牌图。 */
internal fun launcherIconResource(style: VisualStyle, framed: Boolean): Int =
    if (framed) R.mipmap.hypy_launcher else R.drawable.hypy_launcher_bare

/** Draw the actual launcher resource, including Android's adaptive mask. */
internal fun renderLauncherIcon(context: Context, style: VisualStyle, framed: Boolean, size: Int = 192): Bitmap {
    val drawable = requireNotNull(ResourcesCompat.getDrawable(context.resources, launcherIconResource(style, framed), context.theme))
    return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
        drawable.setBounds(0, 0, size, size)
        drawable.draw(Canvas(bitmap))
    }
}

@Composable
internal fun LauncherIconPreview(style: VisualStyle, framed: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap = remember(context, style, framed) { renderLauncherIcon(context, style, framed).asImageBitmap() }
    Image(bitmap, "${style.title} · ${if (framed) "带底板" else "无底板"}", modifier)
}

/** 「跟随主题色」入口仍在；HyPy 统一品牌图标。 */
internal fun themeLauncherIconResource(color: String): Int = R.mipmap.hypy_launcher

/** 设置页预览「跟随主题色」的桌面图标。 */
@Composable
internal fun ThemeLauncherIconPreview(themeId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val color = ThemeIconColors.forTheme(themeId)
    val bitmap = remember(context, color) {
        val drawable = requireNotNull(ResourcesCompat.getDrawable(context.resources, themeLauncherIconResource(color), context.theme))
        Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also { bitmap ->
            drawable.setBounds(0, 0, 192, 192)
            drawable.draw(Canvas(bitmap))
        }.asImageBitmap()
    }
    Image(bitmap, "跟随主题色", modifier)
}
