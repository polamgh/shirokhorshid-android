package com.psiphon3.ui.azadi

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.BackHand
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.RunningWithErrors
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.HeartBroken
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.billingclient.api.ProductDetails
import com.psiphon3.R
import com.psiphon3.azadi.FirebaseAnalyticsManager
import com.psiphon3.azadi.SupportStoreManager
import com.psiphon3.ui.AzadiToastBanner
import com.psiphon3.ui.GlassCard
import com.psiphon3.ui.theme.AppColors
import com.psiphon3.ui.theme.azadiSurface
import kotlinx.coroutines.delay

private val SupportCardShape = RoundedCornerShape(18.dp)

/** iOS `AppTheme.starAccentPrimary` / `starAccentSecondary`: the highlighted subscription. */
private val StarAccentPrimary = Color(0xFF9E6BF2)
private val StarAccentSecondary = Color(0xFFE073C7)

/**
 * iOS `SupportAzadiTunnelView`. Purchases go through Google Play ([SupportStoreManager]).
 *
 * @param onCancel when set, the top bar shows "Cancel" instead of the back arrow (the iOS
 *   donation sheet's support page).
 * @param onNavigatePrivacy opens the Privacy Notice; when null the notice is shown in place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AzadiSupportScreen(
    onBack: () -> Unit,
    onContinueConnect: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    onNavigatePrivacy: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val store = remember { SupportStoreManager.getInstance(context) }
    val products by store.products.collectAsState()
    val isLoading by store.isLoading.collectAsState()
    val purchaseState by store.purchaseState.collectAsState()
    val uiState by store.uiState.collectAsState()
    val scrollState = rememberScrollState()

    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }
    var toastVisible by remember { mutableStateOf(false) }
    var toastTick by remember { mutableIntStateOf(0) }
    val thanksText = stringResource(R.string.ios_support_state_purchased)
    val failedText = stringResource(R.string.parity_support_purchase_failed)
    val pendingText = stringResource(R.string.parity_support_purchase_pending)

    LaunchedEffect(Unit) {
        store.startConnection()
        FirebaseAnalyticsManager.logPaywallViewed("support_screen")
    }

    // Purchase feedback. Only results that follow a purchase started from this screen are
    // announced, so an old result or a billing set-up failure does not pop up on entry.
    LaunchedEffect(store) {
        var previous: SupportStoreManager.BillingUiState = store.uiState.value
        store.uiState.collect { state ->
            val purchaseInFlight = previous is SupportStoreManager.BillingUiState.Loading
            if (state !== previous) {
                val message = when (state) {
                    is SupportStoreManager.BillingUiState.Success ->
                        if (purchaseInFlight) thanksText else null
                    is SupportStoreManager.BillingUiState.Error ->
                        if (purchaseInFlight && !state.isUserCanceled) failedText else null
                    is SupportStoreManager.BillingUiState.Pending -> pendingText
                    else -> null
                }
                if (message != null) {
                    toastText = message
                    toastVisible = true
                    toastTick++
                }
            }
            previous = state
        }
    }
    LaunchedEffect(toastTick) {
        if (toastTick > 0) {
            delay(2600)
            toastVisible = false
        }
    }

    if (showPrivacy) {
        BackHandler { showPrivacy = false }
        PrivacyScreen(onBack = { showPrivacy = false })
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .azadiSurface()
            .testTag("supportAzadiTunnelScreen")
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.ios_settings_support),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = if (onCancel != null || onContinueConnect != null) 17.sp else 22.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        if (onCancel != null) {
                            TextButton(onClick = onCancel) {
                                Text(
                                    text = stringResource(R.string.ios_cancel),
                                    color = AppColors.IranGreenBright,
                                    fontSize = 17.sp
                                )
                            }
                        } else {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.dashboard_back),
                                    tint = Color.White
                                )
                            }
                        }
                    },
                    actions = {
                        if (onContinueConnect != null) {
                            TextButton(onClick = onContinueConnect) {
                                Text(
                                    text = stringResource(R.string.ios_outside_iran_donate_continue_button),
                                    color = AppColors.IranGreen,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            containerColor = Color.Transparent
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    HeroHeader(purchaseState)

                    if (isLoading) {
                        LoadingCard()
                    } else if (products.isEmpty()) {
                        UnavailableCard()
                    } else {
                        TipsSection(products) { product ->
                            context.findActivity()?.let { store.purchase(it, product) }
                        }
                        SubscriptionsSection(products) { product ->
                            context.findActivity()?.let { store.purchase(it, product) }
                        }
                        LegalFooter(
                            onManageSubscriptions = { openPlaySubscriptions(context) },
                            onPrivacy = {
                                if (onNavigatePrivacy != null) onNavigatePrivacy() else showPrivacy = true
                            }
                        )
                    }

                    RestoreFooter {
                        // With no products the store may not be connected yet: reconnecting
                        // reloads the products and the purchases.
                        if (products.isEmpty()) store.startConnection() else store.queryPurchases()
                    }
                }
            }
        }

        if (uiState is SupportStoreManager.BillingUiState.Loading) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = AppColors.IranGreenBright)
            }
        }

        AnimatedVisibility(
            visible = toastVisible,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp)
        ) {
            AzadiToastBanner(toastText)
        }
    }
}

// region Header

@Composable
private fun HeroHeader(purchaseState: SupportStoreManager.PurchaseState) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SupportAppIcon(size = 52.dp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.ios_settings_support),
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.PrimaryText
                )
                Text(
                    text = stringResource(R.string.ios_support_intro),
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = AppColors.SubtitleText
                )
            }
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(AppColors.IranGreen.copy(alpha = 0.18f))
                .border(1.dp, AppColors.IranGreen.copy(alpha = 0.35f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.Verified,
                contentDescription = null,
                tint = AppColors.IranGreen,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = stringResource(R.string.ios_support_free_badge),
                color = AppColors.PrimaryText,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (purchaseState != SupportStoreManager.PurchaseState.NOT_PURCHASED &&
            purchaseState != SupportStoreManager.PurchaseState.UNKNOWN
        ) {
            StatusPill(purchaseState)
        }
    }
}

/** iOS `AppIconImage`: the app icon as a rounded tile (corner radius = size × 0.2237). */
@Composable
private fun SupportAppIcon(size: Dp) {
    Image(
        painter = painterResource(R.drawable.ic_app_logo),
        contentDescription = null,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.2237f))
            // The Android logo has no backdrop of its own; the iOS icon sits on near-black.
            .background(Color(0xFF0B0D11))
    )
}

@Composable
private fun StatusPill(state: SupportStoreManager.PurchaseState) {
    val expired = state == SupportStoreManager.PurchaseState.EXPIRED
    val tint = if (expired) AppColors.IranRed else AppColors.IranGreen
    val icon = if (expired) Icons.Default.RunningWithErrors else Icons.Default.Favorite
    val label = when (state) {
        SupportStoreManager.PurchaseState.PURCHASED -> stringResource(R.string.ios_support_state_purchased)
        SupportStoreManager.PurchaseState.SUBSCRIBED -> stringResource(R.string.ios_support_state_subscribed)
        SupportStoreManager.PurchaseState.EXPIRED -> stringResource(R.string.ios_support_state_expired)
        SupportStoreManager.PurchaseState.NOT_PURCHASED -> stringResource(R.string.ios_support_state_not_purchased)
        SupportStoreManager.PurchaseState.UNKNOWN -> stringResource(R.string.ios_support_state_unknown)
    }

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.18f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

// endregion

// region States

/** iOS `GlassCard`: the shared card plus its 16pt content inset and hairline stroke. */
@Composable
private fun SupportCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassCard(
        elevated = elevated,
        modifier = modifier.border(1.dp, AppColors.CardStroke, SupportCardShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            content = content
        )
    }
}

@Composable
private fun LoadingCard() {
    SupportCard {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = AppColors.SubtitleText
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = stringResource(R.string.ios_support_loading),
                fontSize = 15.sp,
                color = AppColors.SubtitleText
            )
        }
    }
}

@Composable
private fun UnavailableCard() {
    SupportCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.HeartBroken,
                contentDescription = null,
                tint = AppColors.SubtitleText,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = stringResource(R.string.ios_support_unavailable),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = AppColors.SubtitleText,
                textAlign = TextAlign.Center
            )
        }
    }
}

// endregion

// region Products

@Composable
private fun TipsSection(
    products: List<ProductDetails>,
    onPurchase: (ProductDetails) -> Unit
) {
    // Small, medium, large — the iOS order.
    val tipProducts = listOf(
        SupportStoreManager.PRODUCT_TIP_SMALL,
        SupportStoreManager.PRODUCT_TIP_MEDIUM,
        SupportStoreManager.PRODUCT_TIP_LARGE
    ).mapNotNull { id -> products.firstOrNull { it.productId == id } }

    if (tipProducts.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.ios_support_tips_section), Icons.Default.CardGiftcard)

        SupportCard(elevated = true) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tipProducts.forEachIndexed { index, product ->
                    TipRow(product, SupportTipStyle.fromId(product.productId), onPurchase)
                    if (index < tipProducts.size - 1) {
                        HorizontalDivider(thickness = 1.dp, color = AppColors.CardStroke)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionsSection(
    products: List<ProductDetails>,
    onPurchase: (ProductDetails) -> Unit
) {
    // Yearly first (highlighted), then monthly — the iOS order.
    val subProducts = listOf(
        SupportStoreManager.PRODUCT_SUPPORT_YEARLY,
        SupportStoreManager.PRODUCT_SUPPORT_MONTHLY
    ).mapNotNull { id -> products.firstOrNull { it.productId == id } }

    if (subProducts.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.ios_support_subscriptions_section), Icons.Default.AutoAwesome)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            subProducts.forEach { product ->
                SubscriptionRow(
                    product = product,
                    highlight = product.productId == SupportStoreManager.PRODUCT_SUPPORT_YEARLY,
                    onPurchase = onPurchase
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = AppColors.PrimaryText, modifier = Modifier.size(20.dp))
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.PrimaryText
        )
    }
}

@Composable
private fun TipRow(
    product: ProductDetails,
    style: SupportTipStyle,
    onPurchase: (ProductDetails) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onPurchase(product) }
            .testTag("iap_product_${product.productId}")
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(style.gradient)),
            contentAlignment = Alignment.Center
        ) {
            Icon(style.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = product.name,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.PrimaryText
            )
            if (product.description.isNotEmpty()) {
                Text(
                    text = product.description,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = AppColors.SubtitleText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Text(
            text = product.oneTimePurchaseOfferDetails?.formattedPrice ?: "",
            modifier = Modifier
                .clip(CircleShape)
                .background(style.priceColor.copy(alpha = 0.95f))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun SubscriptionRow(
    product: ProductDetails,
    highlight: Boolean,
    onPurchase: (ProductDetails) -> Unit
) {
    // Select active offer returned by Google Play without requiring specific basePlanId
    val offer = product.subscriptionOfferDetails?.firstOrNull()
    val price = offer?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
        ?: offer?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
        ?: ""

    SupportCard(
        elevated = highlight,
        modifier = Modifier
            .clip(SupportCardShape)
            .clickable { onPurchase(product) }
            .testTag("iap_product_${product.productId}")
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            if (highlight) listOf(StarAccentPrimary, StarAccentSecondary)
                            else listOf(AppColors.IranGreen.copy(alpha = 0.85f), AppColors.IranGreenBright)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (highlight) CrownIcon else Icons.Default.Autorenew,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = product.name,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.PrimaryText
                )
                if (product.description.isNotEmpty()) {
                    Text(
                        text = product.description,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = AppColors.SubtitleText
                    )
                }
                Text(
                    text = price,
                    fontSize = 20.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.PrimaryText
                )
            }

            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = AppColors.SubtitleText,
                modifier = Modifier.padding(top = 4.dp).size(16.dp)
            )
        }
    }
}

// endregion

// region Footers

@Composable
private fun LegalFooter(
    onManageSubscriptions: () -> Unit,
    onPrivacy: () -> Unit
) {
    SupportCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.ios_support_subscription_disclaimer),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = AppColors.SubtitleText
            )
            LegalLinkRow(
                title = stringResource(R.string.ios_support_manage_subscriptions),
                icon = Icons.Outlined.CreditCard,
                onClick = onManageSubscriptions
            )
            LegalLinkRow(
                title = stringResource(R.string.ios_privacy_notice_title),
                icon = Icons.Default.BackHand,
                onClick = onPrivacy
            )
        }
    }
}

@Composable
private fun LegalLinkRow(title: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.width(22.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = AppColors.IranGreenBright, modifier = Modifier.size(16.dp))
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            color = AppColors.PrimaryText
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = AppColors.SubtitleText,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun RestoreFooter(onRestore: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        TextButton(onClick = onRestore) {
            Text(
                text = stringResource(R.string.ios_support_restore),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = AppColors.IranGreenBright
            )
        }
    }
}

// endregion

/** Tip styling (visual only — prices come from Google Play). */
private enum class SupportTipStyle(val icon: ImageVector, val gradient: List<Color>, val priceColor: Color) {
    SMALL(Icons.Default.Coffee, listOf(Color(0xFF59B8F2), Color(0xFF3885E0)), Color(0xFF3885E0)),
    MEDIUM(Icons.Default.Favorite, listOf(Color(0xFF9E6BF2), Color(0xFF7347D1)), Color(0xFF7347D1)),
    LARGE(Icons.Default.Star, listOf(Color(0xFFFA9E38), Color(0xFFEB612E)), Color(0xFFEB612E));

    companion object {
        fun fromId(id: String) = when {
            id.contains("small") -> SMALL
            id.contains("medium") -> MEDIUM
            else -> LARGE
        }
    }
}

/** SF Symbol `crown.fill` (Material has no crown). */
private val CrownIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Crown",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(3.2f, 16.6f)
            lineTo(1.8f, 7.4f)
            lineTo(7.6f, 11.2f)
            lineTo(12f, 4.6f)
            lineTo(16.4f, 11.2f)
            lineTo(22.2f, 7.4f)
            lineTo(20.8f, 16.6f)
            close()
            moveTo(3.6f, 18.2f)
            horizontalLineTo(20.4f)
            verticalLineTo(20.2f)
            horizontalLineTo(3.6f)
            close()
        }
    }.build()
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/** Android counterpart of the iOS "Manage Subscriptions" link: the Google Play subscriptions page. */
private fun openPlaySubscriptions(context: Context) {
    val uri = Uri.parse("https://play.google.com/store/account/subscriptions")
        .buildUpon()
        .appendQueryParameter("package", context.packageName)
        .build()
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        // No browser or Play Store on this device.
    }
}
