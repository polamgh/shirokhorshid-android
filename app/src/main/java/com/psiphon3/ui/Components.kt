package com.psiphon3.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.R
import com.psiphon3.psiphonlibrary.PsiphonConstants
import com.psiphon3.ui.theme.AppColors

enum class VpnConnectionStatus {
    WAITING,
    DISCONNECTED,
    CONNECTING,
    WAITING_FOR_NETWORK,
    CONNECTED,
    ERROR
}

@Composable
fun regionDisplayName(regionCode: String): String {
    val region = ALL_REGIONS.find { it.code == regionCode } ?: ALL_REGIONS.first()
    return stringResource(region.nameResId)
}

@Composable
fun IranFlagStripe(modifier: Modifier = Modifier) {
    // The flag order (green, white, red) does not mirror in right-to-left layouts.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(50))
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(AppColors.IranGreen))
            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(AppColors.IranWhite))
            Box(modifier = Modifier.weight(1f).fillMaxHeight().background(AppColors.IranRed))
        }
    }
}

@Composable
fun GlassCard(
    elevated: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    // iOS grouped-list row background: translucent white on the navy surface.
    val fill = if (elevated) AppColors.CardBackgroundElevated else AppColors.RowBackground
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(fill)
            .padding(vertical = 4.dp),
        content = content
    )
}

@Composable
fun AzadiFloatingBottomNav(
    selectedTab: Int,
    onVpnClick: () -> Unit,
    onStatsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .wrapContentWidth()
                .height(49.dp)
                .shadow(8.dp, RoundedCornerShape(22.dp), ambientColor = Color.Black.copy(0.45f))
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF1A2130).copy(alpha = 0.96f))
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(22.dp)
                )
                .padding(horizontal = 3.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavItem(
                selected = selectedTab == 0,
                icon = Icons.Default.Security,
                label = stringResource(R.string.ios_tab_vpn),
                selectedColor = AppColors.NavBlue,
                onClick = onVpnClick
            )
            BottomNavItem(
                selected = selectedTab == 1,
                icon = Icons.Default.Insights,
                label = stringResource(R.string.ios_tab_stats),
                selectedColor = AppColors.NavBlue,
                onClick = onStatsClick
            )
            BottomNavItem(
                selected = selectedTab == 2,
                icon = Icons.Default.Settings,
                label = stringResource(R.string.ios_tab_settings),
                selectedColor = AppColors.NavBlue,
                onClick = onSettingsClick
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    selectedColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 76.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(if (selected) selectedColor.copy(alpha = 0.16f) else Color.Transparent)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (selected) selectedColor else Color.White.copy(0.65f),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(1.dp))
        Text(
            label,
            color = if (selected) selectedColor else Color.White.copy(0.65f),
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

data class RegionItem(
    val code: String,
    val nameResId: Int,
    val flagResId: Int
)

val ALL_REGIONS = listOf(
    RegionItem(PsiphonConstants.REGION_CODE_ANY, R.string.region_name_any, R.drawable.flag_any),
    RegionItem("AE", R.string.region_name_ae, R.drawable.flag_ae),
    RegionItem("AR", R.string.region_name_ar, R.drawable.flag_ar),
    RegionItem("AT", R.string.region_name_at, R.drawable.flag_at),
    RegionItem("AU", R.string.region_name_au, R.drawable.flag_au),
    RegionItem("BE", R.string.region_name_be, R.drawable.flag_be),
    RegionItem("BG", R.string.region_name_bg, R.drawable.flag_bg),
    RegionItem("BR", R.string.region_name_br, R.drawable.flag_br),
    RegionItem("CA", R.string.region_name_ca, R.drawable.flag_ca),
    RegionItem("CH", R.string.region_name_ch, R.drawable.flag_ch),
    RegionItem("CL", R.string.region_name_cl, R.drawable.flag_cl),
    RegionItem("CO", R.string.region_name_co, R.drawable.flag_co),
    RegionItem("CZ", R.string.region_name_cz, R.drawable.flag_cz),
    RegionItem("DE", R.string.region_name_de, R.drawable.flag_de),
    RegionItem("DK", R.string.region_name_dk, R.drawable.flag_dk),
    RegionItem("EE", R.string.region_name_ee, R.drawable.flag_ee),
    RegionItem("ES", R.string.region_name_es, R.drawable.flag_es),
    RegionItem("FI", R.string.region_name_fi, R.drawable.flag_fi),
    RegionItem("FR", R.string.region_name_fr, R.drawable.flag_fr),
    RegionItem("GB", R.string.region_name_gb, R.drawable.flag_gb),
    RegionItem("GR", R.string.region_name_gr, R.drawable.flag_gr),
    RegionItem("HK", R.string.region_name_hk, R.drawable.flag_hk),
    RegionItem("HR", R.string.region_name_hr, R.drawable.flag_hr),
    RegionItem("HU", R.string.region_name_hu, R.drawable.flag_hu),
    RegionItem("ID", R.string.region_name_id, R.drawable.flag_id),
    RegionItem("IE", R.string.region_name_ie, R.drawable.flag_ie),
    RegionItem("IN", R.string.region_name_in, R.drawable.flag_in),
    // No bundled flag image for Iran: the region picker draws flags as emoji, so this drawable is only a placeholder.
    RegionItem("IR", R.string.region_name_ir, R.drawable.flag_any),
    RegionItem("IS", R.string.region_name_is, R.drawable.flag_is),
    RegionItem("IT", R.string.region_name_it, R.drawable.flag_it),
    RegionItem("JP", R.string.region_name_jp, R.drawable.flag_jp),
    RegionItem("KE", R.string.region_name_ke, R.drawable.flag_ke),
    RegionItem("KR", R.string.region_name_kr, R.drawable.flag_kr),
    RegionItem("LT", R.string.region_name_lt, R.drawable.flag_lt),
    RegionItem("LV", R.string.region_name_lv, R.drawable.flag_lv),
    RegionItem("MX", R.string.region_name_mx, R.drawable.flag_mx),
    RegionItem("MY", R.string.region_name_my, R.drawable.flag_my),
    RegionItem("NL", R.string.region_name_nl, R.drawable.flag_nl),
    RegionItem("NO", R.string.region_name_no, R.drawable.flag_no),
    RegionItem("NZ", R.string.region_name_nz, R.drawable.flag_nz),
    RegionItem("PL", R.string.region_name_pl, R.drawable.flag_pl),
    RegionItem("PT", R.string.region_name_pt, R.drawable.flag_pt),
    RegionItem("RO", R.string.region_name_ro, R.drawable.flag_ro),
    RegionItem("RS", R.string.region_name_rs, R.drawable.flag_rs),
    RegionItem("SE", R.string.region_name_se, R.drawable.flag_se),
    RegionItem("SG", R.string.region_name_sg, R.drawable.flag_sg),
    RegionItem("SK", R.string.region_name_sk, R.drawable.flag_sk),
    RegionItem("TW", R.string.region_name_tw, R.drawable.flag_tw),
    RegionItem("UA", R.string.region_name_ua, R.drawable.flag_ua),
    RegionItem("US", R.string.region_name_us, R.drawable.flag_us),
    RegionItem("ZA", R.string.region_name_za, R.drawable.flag_za)
)

/** iOS `SettingsIconTile`: a 30dp rounded gradient tile with a white glyph. */
@Composable
fun AzadiIconTile(icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(30.dp)
            .shadow(3.dp, RoundedCornerShape(8.dp), ambientColor = tint, spotColor = tint)
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.92f), tint))),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
    }
}
