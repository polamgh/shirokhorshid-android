package com.psiphon3.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.psiphon3.R

val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn, FontWeight.Normal),
    Font(R.font.vazirmatn, FontWeight.Medium),
    Font(R.font.vazirmatn, FontWeight.Bold)
)

val AzadiTypography = Typography()

/** Script wordmark font (same face as the iOS app's "AzadiTunnel" title). */
val GrandHotel = FontFamily(Font(R.font.grand_hotel_regular, FontWeight.Normal))

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF2EB852),
    secondary = Color(0xFFD11F2E),
    background = Color(0xFF080D17),
    surface = Color(0xFF151A26),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Color.White,
    onSurface = Color.White,
    error = Color(0xFFD11F2E)
)

@Composable
fun AzadiTunnelTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = AzadiTypography,
        content = content
    )
}

object AppColors {
    val IranGreen = Color(0xFF1F9938)
    val IranGreenBright = Color(0xFF2EB852)
    val IranRed = Color(0xFFD11F2E)
    val IranRedDeep = Color(0xFF9E1424)
    val IranWhite = Color(0xFFFAFAFA)

    val Primary = IranGreenBright
    val Secondary = IranGreenBright
    val Danger = IranRed
    // iOS AppTheme (dark): navy surface, translucent white cards.
    val SurfaceTop = Color(0xFF080D17)
    val SurfaceBottom = Color(0xFF0D1424)
    val Background = SurfaceTop
    val CardBackground = Color.White.copy(alpha = 0.08f)
    val CardBackgroundElevated = Color.White.copy(alpha = 0.12f)
    val CardStroke = Color.White.copy(alpha = 0.16f)
    val RowBackground = Color.White.copy(alpha = 0.06f)
    val PrimaryText = Color.White
    val SubtitleText = Color.White.copy(alpha = 0.62f)
    /** Opaque sheet/dialog fill that matches the navy surface. */
    val SheetBackground = Color(0xFF131A28)

    val Success = Color(0xFF30D158)
    val Warning = Color(0xFFFF9F0A)
    val TintBlue = Color(0xFF0A84FF)
    val TintTeal = Color(0xFF40C8E0)
    val TintIndigo = Color(0xFF5E5CE6)
    val TintPurple = Color(0xFFBF5AF2)
    val TintPink = Color(0xFFFF375F)
    val TintOrange = Color(0xFFFF9F0A)
    val TintGray = Color(0xFF8E8E93)
    val TintRed = Color(0xFFFF453A)

    val ConnectedGreen = IranGreenBright
    val DisconnectedRed = IranRed
    val NavBlue = Color(0xFF0A84FF)
    val GlowGreen = Color(0xFF30D158)
}

/** iOS `SettingsSurface`: navy vertical gradient with a soft glow from the top centre. */
fun Modifier.azadiSurface(glow: Color = AppColors.IranGreenBright, glowAlpha: Float = 0.12f): Modifier =
    this.drawBehind {
        drawRect(
            Brush.verticalGradient(listOf(AppColors.SurfaceTop, AppColors.SurfaceBottom))
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(glow.copy(alpha = glowAlpha), Color.Transparent),
                center = Offset(size.width / 2f, 0f),
                radius = 420.dp.toPx()
            )
        )
    }

object AppGradients {
    fun connected(): Brush = Brush.linearGradient(
        colors = listOf(Color(0xFF34C759), Color(0xFF248A3D))
    )

    fun disconnected(): Brush = Brush.linearGradient(
        colors = listOf(Color(0xFFE53935), Color(0xFFB71C1C))
    )

    fun connecting(): Brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFE5E5EA),
            Color(0xFFAEAEB2)
        )
    )
}
