package com.psiphon3.ui.azadi

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Pending
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psiphon3.MainActivityViewModel
import com.psiphon3.R
import com.psiphon3.azadi.AzadiEventLogger
import com.psiphon3.log.LoggingContentProvider
import com.psiphon3.log.MyLog
import com.psiphon3.ui.AzadiToastBanner
import com.psiphon3.ui.theme.AppColors
import com.psiphon3.ui.theme.azadiSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Same pattern [AzadiEventLogger] stamps its lines with, so both sources sort as plain text. */
private const val LOG_STAMP_PATTERN = "yyyy-MM-dd HH:mm:ss.SSS"
private const val LOG_STAMP_LENGTH = 23
private const val MAX_STATUS_LINES = 1000
private const val COPY_FALLBACK_LINES = 1500

/** A tunnel status line with the sortable time prefix it was stamped with. */
private data class StampedLine(val stamp: String, val text: String)

/**
 * iOS `LogsView`: one list of 12sp monospace lines, an overflow menu (Copy all logs / Refresh /
 * Clear logs) and "Copy line" on long-press.
 *
 * Android keeps two log sources (app events and tunnel status); they are shown as one list in
 * time order and keep updating live.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AzadiLogsScreen(
    viewModel: MainActivityViewModel,
    onBack: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // The paged list is only used as a "tunnel status logs changed" signal: it holds a window
    // of at most 100 rows, which is not enough to merge with the event lines.
    var statusTick by remember { mutableIntStateOf(0) }
    DisposableEffect(viewModel) {
        val subscription = viewModel.logsPagedListFlowable().subscribe({ statusTick++ }, { })
        onDispose { subscription.dispose() }
    }
    var refreshTick by remember { mutableIntStateOf(0) }

    val eventLines by AzadiEventLogger.lines.collectAsState()
    val statusLines by produceState(emptyList<StampedLine>(), statusTick, refreshTick) {
        value = withContext(Dispatchers.IO) { loadStatusLines(context) }
    }
    val lines by produceState(emptyList<String>(), eventLines, statusLines) {
        value = withContext(Dispatchers.Default) { mergeLogLines(eventLines, statusLines) }
    }

    // Follow new lines only while the list is already at its end.
    var stickToBottom by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) stickToBottom = !listState.canScrollForward
        }
    }
    LaunchedEffect(lines.size, lines.lastOrNull(), refreshTick) {
        if (lines.isNotEmpty() && stickToBottom) listState.scrollToItem(lines.lastIndex)
    }

    var menuOpen by remember { mutableStateOf(false) }
    var showClearConfirmation by remember { mutableStateOf(false) }
    var copiedTick by remember { mutableIntStateOf(0) }
    var showCopied by remember { mutableStateOf(false) }
    LaunchedEffect(copiedTick) {
        if (copiedTick > 0) {
            showCopied = true
            delay(1800)
            showCopied = false
        }
    }

    // Long-press selects text; the floating toolbar then offers Copy and "Copy line".
    val pressedLine = remember { arrayOf("") }
    val copyLabel = stringResource(R.string.ios_copy)
    val copyLineLabel = stringResource(R.string.ios_copy_log_line)
    val textToolbar = remember(view) { LogsTextToolbar(view) }
    SideEffect {
        textToolbar.copyLabel = copyLabel
        textToolbar.copyLineLabel = copyLineLabel
        textToolbar.onCopied = { copiedTick++ }
        textToolbar.onCopyLine = {
            if (copyLogText(context, pressedLine[0])) copiedTick++
            // Dropping focus clears the selection the long-press started.
            focusManager.clearFocus()
        }
    }
    DisposableEffect(textToolbar) {
        onDispose { textToolbar.hide() }
    }

    Box(modifier = Modifier.fillMaxSize().azadiSurface()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.ios_logs_title),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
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
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.testTag("copy_logs_button")
                        ) {
                            Icon(
                                Icons.Outlined.Pending,
                                contentDescription = stringResource(R.string.ios_logs_title),
                                tint = Color.White
                            )
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            modifier = Modifier.background(AppColors.SheetBackground)
                        ) {
                            LogsMenuItem(
                                label = stringResource(R.string.ios_copy_all_logs),
                                icon = Icons.Default.ContentCopy,
                                onClick = {
                                    menuOpen = false
                                    if (copyAllLogs(context, lines)) copiedTick++
                                }
                            )
                            LogsMenuItem(
                                label = stringResource(R.string.ios_refresh_logs),
                                icon = Icons.Default.Refresh,
                                onClick = {
                                    menuOpen = false
                                    stickToBottom = true
                                    refreshTick++
                                }
                            )
                            if (onExport != null) {
                                LogsMenuItem(
                                    label = stringResource(R.string.ios_settings_export_debug),
                                    icon = Icons.Default.IosShare,
                                    onClick = {
                                        menuOpen = false
                                        onExport()
                                    }
                                )
                            }
                            LogsMenuItem(
                                label = stringResource(R.string.ios_clear_logs),
                                icon = Icons.Outlined.Delete,
                                color = AppColors.TintRed,
                                modifier = Modifier.testTag("clear_logs_button"),
                                onClick = {
                                    menuOpen = false
                                    showClearConfirmation = true
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                CompositionLocalProvider(LocalTextToolbar provides textToolbar) {
                    SelectionContainer(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxSize()
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
                        ) {
                            itemsIndexed(lines) { index, line ->
                                LogLineRow(
                                    line = line,
                                    first = index == 0,
                                    last = index == lines.lastIndex,
                                    onPressed = { pressedLine[0] = it }
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showCopied,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp)
        ) {
            AzadiToastBanner(stringResource(R.string.ios_logs_copied_title))
        }
    }

    if (showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            containerColor = AppColors.SheetBackground,
            titleContentColor = AppColors.PrimaryText,
            textContentColor = AppColors.SubtitleText,
            title = { Text(stringResource(R.string.ios_clear_logs)) },
            text = { Text(stringResource(R.string.ios_clear_logs_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirmation = false
                    val uri = LoggingContentProvider.CONTENT_URI.buildUpon()
                        .appendPath("status")
                        .appendPath("delete")
                        .build()
                    context.contentResolver.delete(uri, null, null)
                    scope.launch {
                        AzadiEventLogger.clear()
                        refreshTick++
                    }
                }) {
                    Text(
                        stringResource(R.string.ios_clear_logs),
                        color = AppColors.TintRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) {
                    Text(stringResource(R.string.ios_cancel), color = AppColors.IranGreenBright)
                }
            }
        )
    }
}

@Composable
private fun LogsMenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Color.White
) {
    DropdownMenuItem(
        text = { Text(label, color = color, fontSize = 16.sp) },
        trailingIcon = {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        },
        onClick = onClick,
        modifier = modifier
    )
}

/** One row of the iOS inset-grouped list: 12sp monospace text on the row fill with a hairline. */
@Composable
private fun LogLineRow(
    line: String,
    first: Boolean,
    last: Boolean,
    onPressed: (String) -> Unit
) {
    val top = if (first) 18.dp else 0.dp
    val bottom = if (last) 18.dp else 0.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
            .background(AppColors.RowBackground)
            // Remember which line a long-press started on without taking the gesture away
            // from text selection.
            .pointerInput(line) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    onPressed(line)
                }
            }
    ) {
        Text(
            text = line,
            color = AppColors.PrimaryText,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.Monospace,
            // Log lines are Latin technical text: keep them left-to-right in the Persian UI too.
            style = androidx.compose.ui.text.TextStyle(
                textDirection = androidx.compose.ui.text.style.TextDirection.Ltr,
                textAlign = androidx.compose.ui.text.style.TextAlign.Left
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )
        if (!last) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 0.5.dp,
                color = AppColors.CardStroke
            )
        }
    }
}

/**
 * Floating selection toolbar for the log list: the usual "Copy" (selected text) plus the iOS
 * context-menu action "Copy line".
 */
private class LogsTextToolbar(private val view: View) : TextToolbar {
    var copyLabel: String = ""
    var copyLineLabel: String = ""
    var onCopied: () -> Unit = {}
    var onCopyLine: () -> Unit = {}

    private var actionMode: ActionMode? = null
    private var contentRect: Rect = Rect.Zero
    private var onCopyRequested: (() -> Unit)? = null
    private var onSelectAllRequested: (() -> Unit)? = null

    override var status: TextToolbarStatus = TextToolbarStatus.Hidden
        private set

    private val callback = object : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            populate(menu)
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            populate(menu)
            return true
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            when (item.itemId) {
                ITEM_COPY -> {
                    onCopyRequested?.invoke()
                    onCopied()
                }
                ITEM_COPY_LINE -> onCopyLine()
                ITEM_SELECT_ALL -> {
                    onSelectAllRequested?.invoke()
                    return true
                }
                else -> return false
            }
            mode.finish()
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode) {
            actionMode = null
            status = TextToolbarStatus.Hidden
        }

        override fun onGetContentRect(mode: ActionMode, view: View, outRect: android.graphics.Rect) {
            outRect.set(
                contentRect.left.toInt(),
                contentRect.top.toInt(),
                contentRect.right.toInt(),
                contentRect.bottom.toInt()
            )
        }
    }

    private fun populate(menu: Menu) {
        menu.clear()
        if (onCopyRequested != null) {
            menu.add(Menu.NONE, ITEM_COPY, 0, copyLabel).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        menu.add(Menu.NONE, ITEM_COPY_LINE, 1, copyLineLabel).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        if (onSelectAllRequested != null) {
            menu.add(Menu.NONE, ITEM_SELECT_ALL, 2, android.R.string.selectAll)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
    }

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        contentRect = rect
        this.onCopyRequested = onCopyRequested
        this.onSelectAllRequested = onSelectAllRequested
        val mode = actionMode
        if (mode == null) {
            status = TextToolbarStatus.Shown
            actionMode = view.startActionMode(callback, ActionMode.TYPE_FLOATING)
            if (actionMode == null) status = TextToolbarStatus.Hidden
        } else {
            mode.invalidate()
        }
    }

    override fun hide() {
        status = TextToolbarStatus.Hidden
        val mode = actionMode
        actionMode = null
        mode?.finish()
    }

    private companion object {
        const val ITEM_COPY = 1
        const val ITEM_COPY_LINE = 2
        const val ITEM_SELECT_ALL = 3
    }
}

/** Newest [MAX_STATUS_LINES] tunnel status lines, oldest first, stamped like the event lines. */
private fun loadStatusLines(context: Context): List<StampedLine> {
    val uri = LoggingContentProvider.CONTENT_URI.buildUpon()
        .appendPath("status")
        .appendPath("offset")
        .appendPath("0")
        .appendPath("limit")
        .appendPath(MAX_STATUS_LINES.toString())
        .build()
    val format = SimpleDateFormat(LOG_STAMP_PATTERN, Locale.US)
    val result = ArrayList<StampedLine>()
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val entry = LoggingContentProvider.convertRows(cursor)
                val message = MyLog.getStatusLogMessageForDisplay(entry.logJson, context)
                if (message.isNullOrBlank()) continue
                val stamp = format.format(Date(entry.timestamp))
                result.add(StampedLine(stamp, "$stamp $message"))
            }
        }
    } catch (e: Exception) {
        // Leave the tunnel lines out rather than fail the whole screen.
    }
    // The provider returns newest first.
    result.reverse()
    return result
}

/** Merges both sources in time order; on equal times the app event comes first. */
private fun mergeLogLines(events: List<String>, status: List<StampedLine>): List<String> {
    if (status.isEmpty()) return events
    val merged = ArrayList<String>(events.size + status.size)
    var next = 0
    var lastStamp = ""
    for (line in events) {
        // A line without a readable time keeps its place right after the previous event.
        val stamp = eventStamp(line) ?: lastStamp
        lastStamp = stamp
        while (next < status.size && status[next].stamp < stamp) {
            merged.add(status[next].text)
            next++
        }
        merged.add(line)
    }
    while (next < status.size) {
        merged.add(status[next].text)
        next++
    }
    return merged
}

private fun eventStamp(line: String): String? {
    if (line.length < LOG_STAMP_LENGTH) return null
    if (!line[0].isDigit() || line[4] != '-' || line[7] != '-' || line[10] != ' ' || line[13] != ':') return null
    return line.substring(0, LOG_STAMP_LENGTH)
}

private fun copyAllLogs(context: Context, lines: List<String>): Boolean {
    if (copyLogText(context, lines.joinToString("\n"))) return true
    // The clipboard refuses very large clips: fall back to the most recent lines.
    return copyLogText(context, lines.takeLast(COPY_FALLBACK_LINES).joinToString("\n"))
}

private fun copyLogText(context: Context, text: String): Boolean {
    return try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("AzadiTunnel logs", text))
        true
    } catch (e: RuntimeException) {
        false
    }
}
