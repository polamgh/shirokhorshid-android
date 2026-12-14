package com.psiphon3.ui

import android.content.Context
import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.R
import com.psiphon3.azadi.PsiphonRegionList
import com.psiphon3.psiphonlibrary.PsiphonConstants
import com.psiphon3.ui.theme.AppColors
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** iOS `RegionPickerSheet` surface gradient (dark scheme). */
private val RegionSheetTop = Color(red = 0.05f, green = 0.07f, blue = 0.12f)
private val RegionSheetBottom = Color(red = 0.03f, green = 0.05f, blue = 0.09f)

/** iOS continent buckets; every code that is not listed falls into "other" (same quirk as iOS). */
private val REGION_CONTINENT = mapOf(
    "US" to "americas", "CA" to "americas", "BR" to "americas",
    "GB" to "europe", "DE" to "europe", "FR" to "europe", "NL" to "europe", "CH" to "europe", "SE" to "europe",
    "JP" to "asia", "SG" to "asia", "IN" to "asia", "AE" to "asia", "IR" to "asia"
)

private val REGION_GROUP_ORDER = listOf(
    "europe" to R.string.ios_region_group_europe,
    "americas" to R.string.ios_region_group_americas,
    "asia" to R.string.ios_region_group_asia,
    "other" to R.string.ios_region_group_other
)

private class RegionGroup(val id: String, val titleRes: Int, val codes: List<String>)

// SwiftUI spring(response, dampingFraction) → Compose spring(dampingRatio, stiffness = (2π / response)²).
private const val PRESS_STIFFNESS = 632f      // response 0.25
private const val SELECT_STIFFNESS = 385f     // response 0.32
private const val APPEAR_STIFFNESS = 158f     // response 0.5

/** Localised country name: the bundled `region_name_xx` string when there is one, else the platform name. */
private fun regionCountryName(context: Context, code: String, locale: Locale): String {
    val bundled = ALL_REGIONS.firstOrNull { it.code == code && it.code.isNotEmpty() }
    if (bundled != null) return context.getString(bundled.nameResId)
    return Locale("", code).getDisplayCountry(locale).ifBlank { code }
}

/**
 * Exit-country picker: searchable, grouped by continent, with "Any (best)" featured.
 * Mirrors the iOS `RegionPickerSheet`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionPickerSheet(
    selectedRegionCode: String,
    onRegionSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    regionCodes: List<String>? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val locale = configuration.locales[0] ?: Locale.getDefault()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnRegionSelected by rememberUpdatedState(onRegionSelected)

    var query by remember { mutableStateOf("") }
    var pendingCode by remember { mutableStateOf<String?>(null) }
    var appeared by remember { mutableStateOf(false) }
    var dismissJob by remember { mutableStateOf<Job?>(null) }

    // "Automatic" (empty code) is the featured card, not a list entry.
    val codes = remember(regionCodes) {
        (regionCodes ?: PsiphonRegionList.allSupported).filter { it.isNotBlank() }.distinct()
    }
    val names = remember(codes, configuration) {
        codes.associateWith { regionCountryName(context, it, locale) }
    }
    val englishNames = remember(codes) {
        codes.associateWith { Locale("", it).getDisplayCountry(Locale.ENGLISH) }
    }
    val needle = query.trim()
    val groups = remember(codes, names, englishNames, needle) {
        val visible = if (needle.isEmpty()) codes else codes.filter { code ->
            code.contains(needle, ignoreCase = true) ||
                names[code].orEmpty().contains(needle, ignoreCase = true) ||
                englishNames[code].orEmpty().contains(needle, ignoreCase = true)
        }
        REGION_GROUP_ORDER.mapNotNull { (id, titleRes) ->
            val members = visible
                .filter { (REGION_CONTINENT[it] ?: "other") == id }
                .sortedBy { names[it].orEmpty() }
            if (members.isEmpty()) null else RegionGroup(id, titleRes, members)
        }
    }

    val currentCode = pendingCode ?: selectedRegionCode

    // Show the selection land, hand it back straight away, then close.
    fun choose(code: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        focusManager.clearFocus()
        pendingCode = code
        currentOnRegionSelected(code)
        if (dismissJob == null) {
            dismissJob = scope.launch {
                delay(320)
                try {
                    sheetState.hide()
                } finally {
                    currentOnDismiss()
                }
            }
        }
    }

    fun close() {
        focusManager.clearFocus()
        scope.launch { sheetState.hide() }.invokeOnCompletion { currentOnDismiss() }
    }

    LaunchedEffect(Unit) { appeared = true }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = RegionSheetBottom,
        contentColor = AppColors.PrimaryText,
        tonalElevation = 0.dp,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // iOS `.large` detent: full height minus a small gap under the status bar.
                .fillMaxHeight(0.93f)
                .background(Brush.verticalGradient(listOf(RegionSheetTop, RegionSheetBottom)))
                .testTag("dashboardRegionPickerSheet")
        ) {
            RegionSheetHeader(onClose = { close() })
            RegionSearchField(
                query = query,
                onQueryChange = { query = it },
                onSearch = { focusManager.clearFocus() },
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (query.isEmpty()) {
                    BestRegionCard(
                        selected = currentCode.isBlank(),
                        onClick = { choose(PsiphonConstants.REGION_CODE_ANY) },
                        modifier = Modifier.staggeredAppear(index = 0, appeared = appeared)
                    )
                }
                if (groups.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ios_region_no_results),
                        color = AppColors.SubtitleText,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp)
                    )
                }
                groups.forEachIndexed { groupIndex, group ->
                    key(group.id) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(group.titleRes).uppercase(locale),
                                color = AppColors.SubtitleText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            group.codes.chunked(2).forEachIndexed { rowIndex, rowCodes ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowCodes.forEachIndexed { column, code ->
                                        key(code) {
                                            CountryCard(
                                                code = code,
                                                name = names[code] ?: code,
                                                selected = currentCode == code,
                                                onClick = { choose(code) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .staggeredAppear(
                                                        index = groupIndex * 4 + rowIndex * 2 + column + 1,
                                                        appeared = appeared
                                                    )
                                            )
                                        }
                                    }
                                    if (rowCodes.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Pieces
// ---------------------------------------------------------------------------------------------

@Composable
private fun RegionSheetHeader(onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .size(width = 36.dp, height = 4.dp)
                .background(AppColors.SubtitleText.copy(alpha = AppColors.SubtitleText.alpha * 0.35f), CircleShape)
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.ios_settings_egress_region),
                    color = AppColors.PrimaryText,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.ios_region_picker_subtitle),
                    color = AppColors.SubtitleText,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(AppColors.PrimaryText.copy(alpha = 0.08f), CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.ios_cancel),
                        onClick = onClose
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.ios_cancel),
                    tint = AppColors.PrimaryText,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun RegionSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    val textStyle = TextStyle(color = AppColors.PrimaryText, fontSize = 15.sp, lineHeight = 20.sp)
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(AppColors.IranGreenBright),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrect = false,
            imeAction = ImeAction.Search
        ),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = modifier
            .fillMaxWidth()
            .testTag("regionPickerSearchField"),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.PrimaryText.copy(alpha = 0.06f), shape)
                    .border(1.dp, AppColors.CardStroke.copy(alpha = AppColors.CardStroke.alpha * 0.6f), shape)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = AppColors.SubtitleText,
                    modifier = Modifier.size(20.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ios_region_search),
                            style = textStyle,
                            color = AppColors.SubtitleText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.Cancel,
                        contentDescription = stringResource(R.string.ios_cancel),
                        tint = AppColors.SubtitleText,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = { onQueryChange("") }
                            )
                    )
                }
            }
        }
    )
}

@Composable
private fun BestRegionCard(selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressableCard(selected = selected, onClick = onClick)
            .regionCardBackground(selected = selected, radius = 20.dp)
            .padding(14.dp)
            .testTag("regionPickerBestCard"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val glowPaint = remember { Paint() }
        Box(
            modifier = Modifier
                .size(46.dp)
                .drawBehind {
                    drawBlurredGlow(
                        paint = glowPaint,
                        color = AppColors.IranGreenBright.copy(alpha = 0.45f),
                        cornerRadius = size.minDimension / 2f,
                        strokeWidth = null
                    )
                }
                .background(
                    Brush.linearGradient(listOf(AppColors.IranGreenBright, AppColors.IranGreen)),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = stringResource(R.string.ios_region_any),
                color = AppColors.PrimaryText,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.ios_region_best_subtitle),
                color = AppColors.SubtitleText,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(Modifier.width(14.dp))
        SelectionMark(selected = selected)
    }
}

@Composable
private fun SelectionMark(selected: Boolean) {
    val ring by animateColorAsState(
        targetValue = if (selected) AppColors.IranGreenBright else AppColors.CardStroke,
        animationSpec = spring(stiffness = SELECT_STIFFNESS),
        label = "regionSelectionRing"
    )
    Box(
        modifier = Modifier
            .size(24.dp)
            .border(1.5.dp, ring, CircleShape)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = SELECT_STIFFNESS), initialScale = 0.3f) + fadeIn(),
            exit = scaleOut(targetScale = 0.3f) + fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(AppColors.IranGreenBright, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun CountryCard(
    code: String,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // iOS uses fixed point sizes for the flag and the ISO code (they ignore the text-size setting).
    val density = LocalDensity.current
    val flagSize = with(density) { 26.dp.toSp() }
    val codeSize = with(density) { 10.dp.toSp() }
    val codeTracking = with(density) { 0.8.dp.toSp() }
    val codeColor by animateColorAsState(
        targetValue = if (selected) AppColors.IranGreenBright else AppColors.SubtitleText,
        animationSpec = spring(stiffness = SELECT_STIFFNESS),
        label = "regionCodeColor"
    )
    Box(
        modifier = modifier
            .pressableCard(selected = selected, onClick = onClick)
            .regionCardBackground(selected = selected, radius = 18.dp)
            .testTag("regionPickerCard_$code")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(AppColors.PrimaryText.copy(alpha = 0.06f), CircleShape)
                    .clearAndSetSemantics { },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = WorldMapLocations.flagEmoji(code) ?: "🌐",
                    fontSize = flagSize,
                    maxLines = 1
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ShrinkToFitText(
                    text = name,
                    color = AppColors.PrimaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = code,
                    color = codeColor,
                    fontSize = codeSize,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = codeTracking,
                    maxLines = 1
                )
            }
        }
        // The Box is only as tall as the row, so the mark sits in the card's top-trailing corner.
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(7.dp)
        ) {
            AnimatedVisibility(
                visible = selected,
                enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = SELECT_STIFFNESS), initialScale = 0.3f) + fadeIn(),
                exit = scaleOut(targetScale = 0.3f) + fadeOut()
            ) {
                Box(modifier = Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                    // White disc behind the icon so its cut-out check reads white, as on iOS.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                            .background(Color.White, CircleShape)
                    )
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = AppColors.IranGreenBright,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

/** One line of text that shrinks down to [minScale] before it is cut off (iOS `minimumScaleFactor`). */
@Composable
private fun ShrinkToFitText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    minScale: Float = 0.75f
) {
    var scale by remember(text) { mutableFloatStateOf(1f) }
    Text(
        text = text,
        color = color,
        fontSize = fontSize * scale,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            if (result.hasVisualOverflow && scale > minScale) {
                scale = (scale - 0.05f).coerceAtLeast(minScale)
            }
        }
    )
}

// ---------------------------------------------------------------------------------------------
// Modifiers
// ---------------------------------------------------------------------------------------------

/** iOS `PressableCardStyle`: the card sinks to 0.96 while pressed. */
@Composable
private fun Modifier.pressableCard(selected: Boolean, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = PRESS_STIFFNESS),
        label = "regionCardPress"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .selectable(
            selected = selected,
            interactionSource = interaction,
            indication = null,
            role = Role.Button,
            onClick = onClick
        )
}

/** iOS `StaggeredAppear`: cards fade and rise 14dp into place one after another when the sheet opens. */
@Composable
private fun Modifier.staggeredAppear(index: Int, appeared: Boolean): Modifier {
    // Cards that are created after the sheet has appeared (search results) show immediately.
    val progress = remember { Animatable(if (appeared) 1f else 0f) }
    LaunchedEffect(appeared) {
        if (appeared && progress.value < 1f) {
            delay(index * 35L)
            progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = APPEAR_STIFFNESS))
        }
    }
    return this.graphicsLayer {
        val value = progress.value
        alpha = value.coerceIn(0f, 1f)
        translationY = (1f - value) * 14.dp.toPx()
    }
}

/** iOS `cardBackground(selected:radius:)`: translucent fill, stroke, and a soft green glow when selected. */
@Composable
private fun Modifier.regionCardBackground(selected: Boolean, radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val colorSpec = spring<Color>(stiffness = SELECT_STIFFNESS)
    val fill by animateColorAsState(
        targetValue = if (selected) AppColors.IranGreenBright.copy(alpha = 0.16f) else AppColors.PrimaryText.copy(alpha = 0.05f),
        animationSpec = colorSpec,
        label = "regionCardFill"
    )
    val stroke by animateColorAsState(
        targetValue = if (selected) AppColors.IranGreenBright else AppColors.CardStroke.copy(alpha = AppColors.CardStroke.alpha * 0.5f),
        animationSpec = colorSpec,
        label = "regionCardStroke"
    )
    val strokeWidth by animateDpAsState(
        targetValue = if (selected) 1.6.dp else 1.dp,
        animationSpec = spring(stiffness = SELECT_STIFFNESS),
        label = "regionCardStrokeWidth"
    )
    val glow by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "regionCardGlow"
    )
    val glowPaint = remember { Paint() }
    return this
        .drawBehind {
            if (glow > 0.01f) {
                val corner = radius.toPx()
                // SwiftUI shadows follow the layer's alpha: a strong ring from the stroke, a faint wash from the fill.
                drawBlurredGlow(
                    paint = glowPaint,
                    color = AppColors.IranGreenBright.copy(alpha = 0.25f * glow),
                    cornerRadius = corner,
                    strokeWidth = 1.6.dp.toPx()
                )
                drawBlurredGlow(
                    paint = glowPaint,
                    color = AppColors.IranGreenBright.copy(alpha = 0.25f * 0.16f * glow),
                    cornerRadius = corner,
                    strokeWidth = null
                )
            }
        }
        .background(fill, shape)
        .border(strokeWidth, stroke, shape)
}

/**
 * SwiftUI `.shadow(color:, radius: 10, y: 4)` for a rounded shape: a blurred copy of the shape, 4dp lower.
 * [strokeWidth] null blurs the filled shape, otherwise only its outline.
 * Blur mask filters need API 28 on hardware canvases; older devices skip the glow.
 */
private fun DrawScope.drawBlurredGlow(paint: Paint, color: Color, cornerRadius: Float, strokeWidth: Float?) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val offsetY = 4.dp.toPx()
    val blur = 8.dp.toPx()
    paint.color = color
    paint.isAntiAlias = true
    if (strokeWidth != null) {
        paint.style = PaintingStyle.Stroke
        paint.strokeWidth = strokeWidth
    } else {
        paint.style = PaintingStyle.Fill
    }
    paint.asFrameworkPaint().maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
    drawIntoCanvas { canvas ->
        canvas.drawRoundRect(
            left = 0f,
            top = offsetY,
            right = size.width,
            bottom = size.height + offsetY,
            radiusX = cornerRadius,
            radiusY = cornerRadius,
            paint = paint
        )
    }
}
