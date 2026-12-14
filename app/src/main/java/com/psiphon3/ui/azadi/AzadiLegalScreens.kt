package com.psiphon3.ui.azadi

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AppShortcut
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.BackHand
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.BuildConfig
import com.psiphon3.R
import com.psiphon3.azadi.AzadiEventLogger
import com.psiphon3.azadi.LegalNoticesCatalog
import com.psiphon3.ui.AzadiFormat
import com.psiphon3.ui.AzadiIconTile
import com.psiphon3.ui.AzadiWordmark
import com.psiphon3.ui.IranFlagStripe
import com.psiphon3.ui.theme.AppColors
import java.util.Calendar
import kotlinx.coroutines.delay

// Same destinations as iOS `AboutLinks`.
private const val ABOUT_COMPANY_WEBSITE = "https://debugsy.com"
private const val ABOUT_X_PROFILE = "https://x.com/alighanavatidev"
private const val ABOUT_CONTACT_EMAIL = "mailto:alighanavati@debugsy.com"
private const val ABOUT_PSIPHON_WEBSITE = "https://psiphon.ca"
private const val ABOUT_PSIPHON_GITHUB = "https://github.com/psiphon-inc"

private val AboutCardShape = RoundedCornerShape(20.dp)
private val AboutStarTint = Color(0xFFFFBD29)
private val AboutXTint = Color(0xFF33333D)

/**
 * iOS `AboutView`. [onNavigateSupport] opens the Support screen; the Support row is only shown
 * when it is provided.
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onNavigatePrivacy: () -> Unit,
    onNavigateLegal: () -> Unit,
    onNavigateSupport: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val year = remember { Calendar.getInstance().get(Calendar.YEAR) }
    // "Remove animations" in the system settings plays the role of iOS Reduce Motion.
    val animated = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }

    LaunchedEffect(Unit) {
        AzadiEventLogger.logSync(
            "ABOUT_PAGE_OPENED",
            "version=${BuildConfig.VERSION_NAME} build=${BuildConfig.VERSION_CODE}"
        )
    }

    AzadiSubScreenScaffold(
        title = stringResource(R.string.ios_about_nav_title),
        onBack = onBack
    ) {
        // The scaffold pads 16dp at the sides and 8dp at the top; iOS uses 20 / 8 / 36.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 28.dp)
                .testTag("aboutAzadiTunnelScreen"),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            AboutAppear(index = 0, animated = animated) { AboutHero(animated = animated) }

            AboutAppear(index = 1, animated = animated) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val tile = Modifier.weight(1f).fillMaxHeight()
                    AboutInfoTile(
                        icon = Icons.Filled.Person,
                        tint = AppColors.TintBlue,
                        label = stringResource(R.string.ios_about_developer_label),
                        value = com.psiphon3.ui.AzadiFormat.ltr(stringResource(R.string.ios_about_developer_value)),
                        modifier = tile
                    )
                    AboutInfoTile(
                        icon = Icons.Filled.AppShortcut,
                        tint = AppColors.IranGreen,
                        label = stringResource(R.string.ios_about_app_version_label),
                        value = AzadiFormat.ltr(BuildConfig.VERSION_NAME),
                        modifier = tile
                    )
                    AboutInfoTile(
                        icon = Icons.Filled.Memory,
                        tint = AppColors.TintOrange,
                        label = stringResource(R.string.ios_about_core_version_label),
                        value = com.psiphon3.ui.AzadiFormat.ltr(stringResource(R.string.ios_about_core_version_value)),
                        modifier = tile
                    )
                }
            }

            AboutAppear(index = 2, animated = animated) {
                Column(
                    modifier = Modifier.fillMaxWidth().aboutCard().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AboutNoticeRow(
                        icon = Icons.Filled.VerifiedUser,
                        tint = AppColors.IranGreen,
                        text = stringResource(R.string.ios_about_responsible_use)
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = AppColors.CardStroke)
                    AboutNoticeRow(
                        icon = Icons.Filled.Code,
                        tint = AppColors.TintIndigo,
                        text = stringResource(R.string.ios_about_open_source_ack)
                    )
                }
            }

            AboutAppear(index = 3, animated = animated) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AboutLinkTileRow {
                        AboutLinkTile(
                            icon = Icons.Filled.Star,
                            tint = AboutStarTint,
                            title = stringResource(R.string.ios_about_rate_us),
                            onClick = { openStoreListing(context) }
                        )
                        AboutLinkTile(
                            icon = Icons.Filled.Business,
                            tint = AppColors.TintBlue,
                            title = com.psiphon3.ui.AzadiFormat.ltr(stringResource(R.string.ios_about_company_website)),
                            onClick = { openExternal(context, ABOUT_COMPANY_WEBSITE) }
                        )
                    }
                    AboutLinkTileRow {
                        AboutLinkTile(
                            icon = Icons.Filled.AlternateEmail,
                            tint = AboutXTint,
                            title = stringResource(R.string.ios_about_x),
                            onClick = { openExternal(context, ABOUT_X_PROFILE) }
                        )
                        AboutLinkTile(
                            icon = Icons.Filled.Email,
                            tint = AppColors.IranGreen,
                            title = stringResource(R.string.ios_about_contact_us),
                            onClick = {
                                if (!openExternal(context, ABOUT_CONTACT_EMAIL, Intent.ACTION_SENDTO)) {
                                    openExternal(context, ABOUT_CONTACT_EMAIL)
                                }
                            }
                        )
                    }
                }
            }

            AboutAppear(index = 4, animated = animated) {
                Column(modifier = Modifier.fillMaxWidth().aboutCard()) {
                    AboutRow(
                        icon = Icons.Filled.Explore,
                        tint = AppColors.TintBlue,
                        title = stringResource(R.string.ios_about_website),
                        external = true,
                        onClick = { openExternal(context, ABOUT_PSIPHON_WEBSITE) }
                    )
                    AboutRowDivider()
                    AboutRow(
                        icon = Icons.Filled.Link,
                        tint = AppColors.TintGray,
                        title = stringResource(R.string.ios_about_psiphon_git_hub),
                        external = true,
                        onClick = { openExternal(context, ABOUT_PSIPHON_GITHUB) }
                    )
                }
            }

            AboutAppear(index = 5, animated = animated) {
                Column(modifier = Modifier.fillMaxWidth().aboutCard()) {
                    AboutRow(
                        icon = Icons.Filled.BackHand,
                        tint = AppColors.TintPurple,
                        title = stringResource(R.string.ios_privacy_notice_title),
                        external = false,
                        onClick = onNavigatePrivacy
                    )
                    AboutRowDivider()
                    AboutRow(
                        icon = Icons.Filled.Description,
                        tint = AppColors.TintOrange,
                        title = stringResource(R.string.ios_legal_open_source_title),
                        external = false,
                        onClick = onNavigateLegal
                    )
                    if (onNavigateSupport != null) {
                        AboutRowDivider()
                        AboutRow(
                            icon = Icons.Filled.Favorite,
                            tint = AppColors.IranRed,
                            title = stringResource(R.string.ios_settings_support),
                            external = false,
                            onClick = onNavigateSupport
                        )
                    }
                }
            }

            AboutAppear(index = 6, animated = animated) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ios_about_copyright, year),
                        color = AppColors.SubtitleText,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    // Android only (not on the iOS About screen): kept as fine print.
                    AboutFinePrint(stringResource(R.string.azadi_psiphon_affiliation_disclaimer))
                    AboutFinePrint(stringResource(R.string.azadi_content_policy))
                }
            }
        }
    }
}

// region About building blocks

@Composable
private fun AboutHero(animated: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.padding(top = 6.dp).size(150.dp),
            contentAlignment = Alignment.Center
        ) {
            AboutHalo(animated = animated, modifier = Modifier.matchParentSize())
            // iOS `AppIconImage(size: 96)`: corner radius is 22.37% of the size.
            val iconShape = RoundedCornerShape(21.5.dp)
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .shadow(
                        elevation = 18.dp,
                        shape = iconShape,
                        clip = false,
                        ambientColor = AppColors.IranGreenBright,
                        spotColor = AppColors.IranGreenBright
                    )
                    .clip(iconShape)
                    .background(Color(0xFF05070B))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), iconShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_app_logo),
                    contentDescription = null,
                    modifier = Modifier.size(76.dp)
                )
            }
        }

        AzadiWordmark(
            fontSize = 44,
            modifier = Modifier
                .padding(top = 10.dp)
                .padding(horizontal = 6.dp)
                .semantics { heading() }
        )

        Text(
            text = AzadiFormat.ltr("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"),
            color = AppColors.SubtitleText,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.07f))
                .padding(horizontal = 12.dp, vertical = 5.dp)
        )

        Text(
            text = stringResource(R.string.ios_about_mission),
            color = AppColors.SubtitleText,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp).padding(horizontal = 12.dp)
        )

        IranFlagStripe(modifier = Modifier.padding(top = 6.dp).width(120.dp))
    }
}

/** iOS `AboutHalo`: soft green glow plus a flag-coloured ring that slowly turns around the icon. */
@Composable
private fun AboutHalo(animated: Boolean, modifier: Modifier = Modifier) {
    // iOS turns the ring by 0.6 rad per second, so one full turn takes about 10.5 seconds.
    val angle: State<Float> = if (animated) {
        rememberInfiniteTransition(label = "aboutHalo").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 10_472, easing = LinearEasing)),
            label = "aboutHaloAngle"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    Spacer(
        modifier = modifier.drawWithCache {
            val glowColor = AppColors.IranGreenBright.copy(alpha = 0.22f)
            val glowRadius = 80.dp.toPx()
            val glow = Brush.radialGradient(
                0f to glowColor,
                30f / 80f to glowColor,
                1f to Color.Transparent,
                center = size.center,
                radius = glowRadius
            )
            val ring = Brush.sweepGradient(
                listOf(
                    AppColors.IranGreenBright,
                    AppColors.IranWhite.copy(alpha = 0.9f),
                    AppColors.IranRed,
                    AppColors.IranGreenBright.copy(alpha = 0.1f),
                    AppColors.IranGreenBright
                ),
                center = size.center
            )
            val ringRadius = size.minDimension / 2f - 14.dp.toPx()
            val ringStroke = Stroke(width = 2.5.dp.toPx())
            onDrawBehind {
                drawCircle(brush = glow, radius = size.minDimension / 2f)
                rotate(angle.value) {
                    drawCircle(brush = ring, radius = ringRadius, style = ringStroke)
                }
            }
        }
    )
}

/** iOS `AboutAppear`: fade in and rise 16pt, each block 60ms after the previous one. */
@Composable
private fun AboutAppear(index: Int, animated: Boolean, content: @Composable () -> Unit) {
    val progress = remember { Animatable(if (animated) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animated) {
            delay(index * 60L)
            // spring(response: 0.55, dampingFraction: 0.85)
            progress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 130f))
        }
    }
    val risePx = with(LocalDensity.current) { 16.dp.toPx() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = progress.value.coerceIn(0f, 1f)
                translationY = (1f - progress.value) * risePx
            }
    ) {
        content()
    }
}

/** iOS `AboutPressStyle`: shrink to 97% and dim to 85% while pressed. */
@Composable
private fun AboutPressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    // spring(response: 0.25, dampingFraction: 0.7)
    val pressed by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 630f),
        label = "aboutPress"
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                val scale = 1f - 0.03f * pressed
                scaleX = scale
                scaleY = scale
                alpha = (1f - 0.15f * pressed).coerceIn(0f, 1f)
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        propagateMinConstraints = true
    ) {
        content()
    }
}

/** iOS `AboutCardBackground`. */
private fun Modifier.aboutCard(): Modifier = this
    .clip(AboutCardShape)
    .background(Color.White.copy(alpha = 0.06f))
    .border(1.dp, AppColors.CardStroke.copy(alpha = AppColors.CardStroke.alpha * 0.6f), AboutCardShape)

@Composable
private fun AboutInfoTile(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .heightIn(min = 112.dp)
            .aboutCard()
            .padding(12.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AzadiIconTile(icon = icon, tint = tint)
        AboutShrinkText(
            text = label,
            color = AppColors.SubtitleText,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            maxLines = 1,
            minScale = 0.8f
        )
        AboutShrinkText(
            text = value,
            color = AppColors.PrimaryText,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            maxLines = 2,
            minScale = 0.75f
        )
    }
}

/** Semibold text that shrinks to fit, like SwiftUI `lineLimit` + `minimumScaleFactor`. */
@Composable
private fun AboutShrinkText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    maxLines: Int,
    minScale: Float
) {
    var scale by remember(text) { mutableFloatStateOf(1f) }
    Text(
        text = text,
        color = color,
        fontSize = fontSize * scale,
        lineHeight = lineHeight * scale,
        fontWeight = FontWeight.SemiBold,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            if (result.hasVisualOverflow && scale > minScale) {
                scale = (scale - 0.05f).coerceAtLeast(minScale)
            }
        }
    )
}

@Composable
private fun AboutNoticeRow(icon: ImageVector, tint: Color, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AzadiIconTile(icon = icon, tint = tint)
        Text(
            text = text,
            color = AppColors.SubtitleText,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

/** One row of the two-column contact grid; both tiles share the taller tile's height. */
@Composable
private fun AboutLinkTileRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

/** Up-and-forward arrow for links that leave the app (mirrored in right-to-left layouts). */
@Composable
private fun AboutExternalArrow(size: Int) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Icon(
        imageVector = Icons.Filled.ArrowOutward,
        contentDescription = null,
        tint = AppColors.SubtitleText,
        modifier = Modifier
            .size(size.dp)
            .graphicsLayer { scaleX = if (rtl) -1f else 1f }
    )
}

@Composable
private fun RowScope.AboutLinkTile(
    icon: ImageVector,
    tint: Color,
    title: String,
    onClick: () -> Unit
) {
    AboutPressable(onClick = onClick, modifier = Modifier.weight(1f).fillMaxHeight()) {
        Row(
            modifier = Modifier
                .heightIn(min = 58.dp)
                .aboutCard()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AzadiIconTile(icon = icon, tint = tint)
            Text(
                text = title,
                color = AppColors.PrimaryText,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            AboutExternalArrow(size = 13)
        }
    }
}

@Composable
private fun AboutRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    external: Boolean,
    onClick: () -> Unit
) {
    AboutPressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AzadiIconTile(icon = icon, tint = tint)
            Spacer(Modifier.width(14.dp))
            Text(
                text = title,
                color = AppColors.PrimaryText,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            if (external) {
                AboutExternalArrow(size = 15)
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = AppColors.SubtitleText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun AboutRowDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = AppColors.CardStroke,
        modifier = Modifier.padding(start = 58.dp)
    )
}

@Composable
private fun AboutFinePrint(text: String) {
    Text(
        text = text,
        color = AppColors.SubtitleText.copy(alpha = 0.5f),
        fontSize = 11.sp,
        lineHeight = 15.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
    )
}

/** Opens [uri] in another app. Returns false when nothing on the device can handle it. */
private fun openExternal(context: Context, uri: String, action: String = Intent.ACTION_VIEW): Boolean =
    try {
        context.startActivity(Intent(action, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }

/** "Rate Us": the Play Store listing, or its web page when the Play Store app is missing. */
private fun openStoreListing(context: Context) {
    val packageName = context.packageName
    if (!openExternal(context, "market://details?id=$packageName")) {
        openExternal(context, "https://play.google.com/store/apps/details?id=$packageName")
    }
}

// endregion

/** iOS `PrivacyNoticeView`: four body paragraphs, 16pt apart, straight on the page background. */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    LaunchedEffect(Unit) {
        AzadiEventLogger.logSync("PRIVACY_PAGE_OPENED", "source=settings")
    }

    AzadiSubScreenScaffold(
        title = stringResource(R.string.ios_privacy_notice_title),
        onBack = onBack
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 24.dp)
                .testTag("privacyNoticeScreen"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PrivacyParagraph(stringResource(R.string.ios_privacy_notice_body))
            PrivacyParagraph(stringResource(R.string.ios_privacy_notice_no_secrets))
            PrivacyParagraph(stringResource(R.string.ios_privacy_notice_review_export))
            // Android wording: purchases go through Google Play Billing, not StoreKit.
            PrivacyParagraph(stringResource(R.string.azadi_privacy_play_billing))
        }
    }
}

@Composable
private fun PrivacyParagraph(text: String) {
    Text(
        text = text,
        color = AppColors.PrimaryText,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        modifier = Modifier.fillMaxWidth()
    )
}

/** iOS `LegalOpenSourceView`. */
@Composable
fun LegalScreen(onBack: () -> Unit, onNavigateFullLicense: () -> Unit) {
    val context = LocalContext.current
    val preview = remember { LegalNoticesCatalog.appLicensePreview(context) }
    val licenseUnavailable = preview.isBlank()
    val licenseLabel = stringResource(R.string.ios_legal_license_label)

    LaunchedEffect(Unit) {
        LegalNoticesCatalog.logMissingComponentsOnOpen(context)
        AzadiEventLogger.logSync("LEGAL_PAGE_OPENED", "screen=legal_open_source")
    }

    AzadiSubScreenScaffold(
        title = stringResource(R.string.ios_legal_open_source_title),
        onBack = onBack
    ) {
        AzadiSectionHeader(stringResource(R.string.ios_legal_open_source_components_section))
        AzadiSettingsGroup {
            LegalNoticesCatalog.components.forEachIndexed { index, component ->
                if (index > 0) AzadiDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = component.name,
                        color = AppColors.PrimaryText,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        lineHeight = 20.sp
                    )
                    Text(
                        text = component.description,
                        color = AppColors.SubtitleText,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    Text(
                        text = "$licenseLabel: ${component.license}",
                        color = AppColors.PrimaryText,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    Text(
                        text = component.sourceUrl,
                        color = AppColors.IranGreenBright,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(
                                onClickLabel = stringResource(R.string.ios_accessibility_open),
                                role = Role.Button
                            ) { openExternal(context, component.sourceUrl) }
                            .padding(vertical = 2.dp)
                    )
                }
            }
        }

        AzadiSectionHeader(stringResource(R.string.ios_legal_app_license_section))
        AzadiSettingsGroup {
            Text(
                text = "AzadiTunnel",
                color = AppColors.PrimaryText,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
            )
            AzadiDivider()
            Text(
                text = if (licenseUnavailable) stringResource(R.string.ios_legal_license_unavailable) else preview,
                color = AppColors.SubtitleText,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)
            )
        }

        AzadiSectionHeader(stringResource(R.string.ios_legal_gpl_warning_section))
        AzadiSettingsGroup {
            Text(
                text = stringResource(R.string.ios_legal_gpl_warning_body),
                color = AppColors.SubtitleText,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)
            )
        }

        Spacer(Modifier.height(24.dp))
        AzadiSettingsGroup {
            AzadiNavRow(
                title = stringResource(R.string.ios_view_full_license_notices),
                onClick = onNavigateFullLicense,
                testTag = "viewFullLicenseNoticesLink"
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** iOS `FullLicenseNoticesView`: selectable monospaced text; the scaffold does the scrolling. */
@Composable
fun FullLicenseNoticesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val fullText = remember { LegalNoticesCatalog.fullLicenseNoticesText(context) }

    LaunchedEffect(Unit) {
        AzadiEventLogger.logSync("LICENSE_NOTICES_OPENED", "source=legal_page")
    }

    AzadiSubScreenScaffold(
        title = stringResource(R.string.ios_view_full_license_notices),
        onBack = onBack
    ) {
        SelectionContainer {
            Text(
                text = fullText,
                color = AppColors.PrimaryText,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 24.dp)
                    .testTag("fullLicenseNoticesScreen")
            )
        }
    }
}
