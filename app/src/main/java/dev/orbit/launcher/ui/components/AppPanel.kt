package dev.orbit.launcher.ui.components

import dev.orbit.launcher.BuildConfig

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.SystemClock
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.IconProfile
import dev.orbit.launcher.debug.IconProbe
import dev.orbit.launcher.debug.RecomposeProbe
import dev.orbit.launcher.domain.AppFilter
import dev.orbit.launcher.domain.AppGroup
import dev.orbit.launcher.domain.FlingPredictor
import dev.orbit.launcher.state.LauncherUiState
import dev.orbit.launcher.ui.theme.OrbitBrushes
import dev.orbit.launcher.ui.theme.OrbitColors
import dev.orbit.launcher.ui.theme.OrbitThemeTokens
import dev.orbit.launcher.ui.theme.OrbitDimens
import kotlinx.coroutines.launch

/** Rows prefetched ahead/behind the visible window, and the background prefetch window. */
private const val NEARBY_AHEAD = 10
private const val NEARBY_BEHIND = 4
private const val BACKGROUND_WINDOW = 40

private sealed interface PanelItem {
    data class Header(val letter: String) : PanelItem
    data class AppRowItem(val app: AppEntry) : PanelItem
}

/** One observation of the list's scroll state, used by the fling predictor. */
private data class ScrollSample(
    val first: Int,
    val last: Int,
    val scrolling: Boolean,
    val position: Float,
)

/** Everything that decides which icons to ask for; equal windows mean nothing to do. */
private data class Window(
    val first: Int,
    val last: Int,
    val landing: IntRange?,
    val scrolling: Boolean,
)

/**
 * The right-side app panel: search, filters, Turkish alphabetical list and the A-Z index.
 * The panel itself is stateless; the open/close motion is driven by the parent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppPanel(
    state: LauncherUiState,
    onQueryChange: (String) -> Unit,
    onFilterChange: (AppFilter) -> Unit,
    onAppClick: (AppEntry) -> Unit,
    onAppLongClick: (AppEntry) -> Unit,
    onIconNeeded: (AppEntry) -> Unit,
    onIconRange: (
        visible: List<AppEntry>,
        destination: List<AppEntry>,
        nearby: List<AppEntry>,
        background: List<AppEntry>,
        scrolling: Boolean,
    ) -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    searchFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    if (BuildConfig.DEBUG) RecomposeProbe.tick("AppPanel")
    val shape = RoundedCornerShape(
        topStart = OrbitDimens.PanelCorner,
        bottomStart = OrbitDimens.PanelCorner,
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(OrbitThemeTokens.palette.panel)
            .border(1.dp, OrbitColors.Outline.copy(alpha = 0.5f), shape),
    ) {
        Column(Modifier.fillMaxSize().padding(top = 16.dp, bottom = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = OrbitDimens.PanelHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Uygulamalar", style = MaterialTheme.typography.headlineSmall, color = OrbitColors.TextPrimary)
                    Text(
                        "${state.stats.totalApps} uygulama · hepsi bir arada",
                        style = MaterialTheme.typography.bodySmall,
                        color = OrbitColors.TextMuted,
                    )
                }
                GlassIconButton(contentDescription = "Uygulama panelini kapat", onClick = onClose) {
                    OrbitSymbolIcon(OrbitSymbol.Close)
                }
            }

            Spacer(Modifier.height(16.dp))
            PanelSearchField(
                query = state.query,
                onQueryChange = onQueryChange,
                focusRequester = searchFocusRequester,
                modifier = Modifier.fillMaxWidth().padding(horizontal = OrbitDimens.PanelHorizontalPadding),
            )
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = OrbitDimens.PanelHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChipItem(
                    label = AppFilter.ALL.label,
                    selected = state.filter == AppFilter.ALL,
                    onClick = { onFilterChange(AppFilter.ALL) },
                )
                FilterChipItem(
                    label = AppFilter.FAVORITES.label,
                    selected = state.filter == AppFilter.FAVORITES,
                    onClick = { onFilterChange(AppFilter.FAVORITES) },
                )
                FilterChipItem(
                    label = AppFilter.FREQUENT.label,
                    selected = state.filter == AppFilter.FREQUENT,
                    onClick = { onFilterChange(AppFilter.FREQUENT) },
                )
                FilterChipItem(
                    label = AppFilter.RECENT.label,
                    selected = state.filter == AppFilter.RECENT,
                    onClick = { onFilterChange(AppFilter.RECENT) },
                )
                if (state.hasHiddenApps) {
                    FilterChipItem(
                        label = AppFilter.HIDDEN.label,
                        selected = state.filter == AppFilter.HIDDEN,
                        onClick = { onFilterChange(AppFilter.HIDDEN) },
                    )
                }
            }

            Text(
                text = if (state.query.isNotBlank()) "${state.groups.sumOf { it.apps.size }} sonuç" else
                    "${state.filter.label} · ${state.groups.sumOf { it.apps.size }} uygulama",
                style = MaterialTheme.typography.labelSmall,
                color = OrbitColors.TextMuted,
                modifier = Modifier.padding(horizontal = OrbitDimens.PanelHorizontalPadding, vertical = 12.dp),
            )

            PanelList(
                state = state,
                onAppClick = onAppClick,
                onAppLongClick = onAppLongClick,
                onIconNeeded = onIconNeeded,
                onIconRange = onIconRange,
                onRetry = onRetry,
                onClearQuery = { onQueryChange("") },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PanelList(
    state: LauncherUiState,
    onAppClick: (AppEntry) -> Unit,
    onAppLongClick: (AppEntry) -> Unit,
    onIconNeeded: (AppEntry) -> Unit,
    onIconRange: (
        visible: List<AppEntry>,
        destination: List<AppEntry>,
        nearby: List<AppEntry>,
        background: List<AppEntry>,
        scrolling: Boolean,
    ) -> Unit,
    onRetry: () -> Unit,
    onClearQuery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val groups = state.groups
    val items = remember(groups) {
        buildList<PanelItem> {
            groups.forEach { group ->
                if (group.letter.isNotEmpty()) add(PanelItem.Header(group.letter))
                group.apps.forEach { add(PanelItem.AppRowItem(it)) }
            }
        }
    }
    val letterStarts = remember(items) {
        buildMap<String, Int> {
            items.forEachIndexed { index, item ->
                if (item is PanelItem.Header) put(item.letter, index)
            }
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(state.query, state.filter) { listState.scrollToItem(0) }
    val scope = rememberCoroutineScope()
    // A letter picked while the list showed "no results": the query is cleared first, then the
    // jump runs once the full list is composed.
    var pendingLetter by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(items, pendingLetter) {
        val target = pendingLetter ?: return@LaunchedEffect
        if (items.isEmpty()) return@LaunchedEffect
        val index = letterStarts[target]
        pendingLetter = null
        if (index != null) listState.scrollToItem(index)
    }

    // Predictive prefetch. It runs on a snapshot flow -- never inside composition -- and turns the
    // visible window into four queues: what is on screen, where a running fling is predicted to
    // stop, what the scroll direction says is about to appear, and what is merely nearby (only
    // while the finger is off the glass). The predicted landing window is the part that matters
    // for a hard fling: it is what the destination rows are decoded for, and while it is active
    // the speculative work for the rows flying past is cancelled.
    LaunchedEffect(listState, items) {
        var tracker = FlingPredictor.Tracker()
        var previousSample: ScrollSample? = null
        var previousAt = 0L
        var speed = 0f
        var lastWindow: Window? = null
        snapshotFlow {
            val info = listState.layoutInfo
            val firstInfo = info.visibleItemsInfo.firstOrNull()
            val first = firstInfo?.index ?: 0
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: first
            // Continuous scroll position in "rows": the index plus the fraction of the first row
            // that has already left the viewport. Without the fraction a fling only produces one
            // sample per row, which is far too coarse to measure its speed.
            val rowPx = (firstInfo?.size ?: 1).coerceAtLeast(1)
            val position = first - (firstInfo?.offset ?: 0).toFloat() / rowPx
            ScrollSample(first, last, listState.isScrollInProgress, position)
        }.collect { sample ->
            val (first, last, scrolling, position) = sample
            val direction = when {
                previousSample == null -> 0
                first > previousSample!!.first -> 1
                first < previousSample!!.first -> -1
                else -> 0
            }
            // Speed is what separates "reading" from "flinging". The sample interval comes from the
            // frame clock, so the estimate follows the deceleration of the fling by itself.
            val at = SystemClock.uptimeMillis()
            val previous = previousSample
            if (previous != null && previousAt > 0L) {
                val sampleSpeed = FlingPredictor.speed(position - previous.position, at - previousAt)
                speed = if (scrolling) FlingPredictor.smooth(speed, sampleSpeed) else 0f
            }
            previousSample = sample
            previousAt = at
            fun appsIn(range: IntRange): List<AppEntry> = range.mapNotNull { index ->
                (items.getOrNull(index) as? PanelItem.AppRowItem)?.app
            }
            val landing = tracker.update(first, last, if (scrolling) speed else 0f, scrolling, items.size)
            // The frame clock emits at 120 Hz but the window only changes when a row boundary is
            // crossed, so everything below is skipped for the frames in between. Without this
            // guard a single fling built ~130 identical requests (measured).
            val window = Window(first, last, landing, scrolling)
            if (window == lastWindow) return@collect
            lastWindow = window
            val visible = appsIn(first..last)
            val ahead = if (direction < 0) NEARBY_BEHIND else NEARBY_AHEAD
            val behind = if (direction < 0) NEARBY_AHEAD else NEARBY_BEHIND
            val nearby = appsIn((last + 1)..(last + ahead)) + appsIn((first - behind)..(first - 1))
            val destination = landing?.let { appsIn(it) }.orEmpty()
            // Background work is capped to a window around the visible region: "gradually load
            // what is coming", not "decode every app on the device".
            val background = if (scrolling) {
                emptyList()
            } else {
                appsIn((last + 1)..(last + BACKGROUND_WINDOW)) +
                    appsIn((first - BACKGROUND_WINDOW)..(first - 1))
            }
            onIconRange(visible, destination, nearby, background, scrolling)
        }
    }

    val activeLetter by remember(items) {
        derivedStateOf {
            if (items.isEmpty()) return@derivedStateOf null
            val first = listState.firstVisibleItemIndex.coerceIn(0, items.lastIndex)
            for (i in first downTo 0) {
                val item = items[i]
                if (item is PanelItem.Header) return@derivedStateOf item.letter
            }
            null
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        when {
            state.isLoading && groups.isEmpty() -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = OrbitThemeTokens.palette.primary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(30.dp),
                )
            }

            groups.isEmpty() -> {
                val (title, subtitle) = when {
                    state.isEmptyDevice -> "Cihazda başlatılabilir uygulama bulunamadı" to
                        "Uygulama izinlerini ve yüklemeleri kontrol edip yeniden deneyin."
                    state.query.isNotBlank() -> "Sonuç bulunamadı" to
                        "\"${state.query}\" ile eşleşen uygulama yok. Sağdaki harflerden birine dokunarak göz atabilirsiniz."
                    state.filter == AppFilter.FAVORITES -> "Henüz favori yok" to
                        "Bir uygulamaya uzun basıp favorilere ekleyin."
                    state.filter == AppFilter.FREQUENT -> "Henüz sık kullanılan yok" to
                        "Açtığınız uygulamalar burada kullanım sırasına göre listelenir."
                    state.filter == AppFilter.RECENT -> "Henüz açılan uygulama yok" to
                        "Bir uygulama açtığınızda en son açtığınız uygulama burada görünür."
                    state.filter == AppFilter.HIDDEN -> "Gizli uygulama yok" to
                        "Uygulamaları uzun basıp gizleyebilirsiniz."
                    else -> "Liste boş" to null
                }
                Box(Modifier.fillMaxSize()) {
                    PanelEmptyState(
                        title = title,
                        subtitle = subtitle,
                        actionLabel = when {
                            state.isEmptyDevice -> "Yeniden dene"
                            state.query.isNotBlank() -> "Aramayı temizle"
                            else -> null
                        },
                        onAction = when {
                            state.isEmptyDevice -> onRetry
                            state.query.isNotBlank() -> onClearQuery
                            else -> null
                        },
                        modifier = Modifier.padding(end = OrbitDimens.AlphabetWidth),
                    )
                    // The A-Z strip stays while the list is empty: tapping or dragging a letter
                    // clears the search and jumps to that section instead of making the user
                    // reopen the panel and retype nothing.
                    AlphabetIndex(
                        letters = state.indexLetters,
                        activeLetter = null,
                        onLetterSelected = { letter ->
                            onClearQuery()
                            pendingLetter = letter
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(vertical = 6.dp),
                    )
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = OrbitDimens.PanelHorizontalPadding,
                        end = OrbitDimens.AlphabetWidth + 4.dp,
                        bottom = 18.dp,
                    ),
                ) {
                    items.forEach { item ->
                        when (item) {
                            is PanelItem.Header -> item(
                                key = "header-${item.letter}",
                                contentType = "header",
                            ) {
                                LetterHeader(item.letter)
                            }

                            is PanelItem.AppRowItem -> item(
                                key = "app-${item.app.key}",
                                contentType = "app",
                            ) {
                                val icon = state.icons.panelIcon(item.app.key)
                                // Measurement hook only: records when this row became visible so
                                // the probe can report how long its icon took to arrive.
                                if (icon == null && BuildConfig.DEBUG) {
                                    IconProbe.demand(
                                        IconProfile.cacheKey(item.app.key, IconProfile.PANEL),
                                    )
                                }
                                AppRow(
                                    app = item.app,
                                    icon = icon,
                                    isFavorite = state.isFavorite(item.app.key),
                                    onClick = { onAppClick(item.app) },
                                    onLongClick = { onAppLongClick(item.app) },
                                )
                            }
                        }
                    }
                }
                AlphabetIndex(
                    letters = state.indexLetters,
                    activeLetter = activeLetter,
                    onLetterSelected = { letter ->
                        letterStarts[letter]?.let { target ->
                            scope.launch { listState.scrollToItem(target) }
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun LetterHeader(letter: String) {
    if (BuildConfig.DEBUG) RecomposeProbe.tick("LetterHeader")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = letter,
            color = OrbitThemeTokens.palette.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(OrbitThemeTokens.palette.primary.copy(alpha = 0.25f), Color.Transparent),
                    ),
                ),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: AppEntry,
    icon: androidx.compose.ui.graphics.ImageBitmap?,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    if (BuildConfig.DEBUG) RecomposeProbe.tick("AppRow")
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = OrbitDimens.PanelRowHeight)
            .clip(shape)
            .combinedClickable(
                onClickLabel = "${app.label} uygulamasını aç",
                onLongClickLabel = "${app.label} için seçenekler",
                onClick = onClick,
                onLongClick = onLongClick,
            )
            // One named item per row. Descendant merging was tried first but Compose kept the
            // label on a child node, so the row states its own name and actions instead.
            .clearAndSetSemantics {
                contentDescription = app.label
                role = Role.Button
                onClick(label = "${app.label} uygulamasını aç") {
                    onClick()
                    true
                }
                onLongClick(label = "${app.label} için seçenekler") {
                    onLongClick()
                    true
                }
            }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconTile(
            icon = icon,
            label = app.label,
            size = OrbitDimens.PanelIconSize,
            corner = OrbitDimens.PanelIconCorner,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = app.label,
                color = OrbitColors.TextPrimary,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (app.isWorkProfile) {
                Text(
                    text = "İş profili",
                    color = OrbitColors.TextMuted,
                    fontSize = 11.sp,
                )
            }
        }
        if (isFavorite) {
            OrbitSymbolIcon(OrbitSymbol.Star, modifier = Modifier.size(16.dp), color = OrbitThemeTokens.palette.primary)
        }
    }
}

@Composable
private fun FilterChipItem(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .height(OrbitDimens.FilterChipHeight)
            .clip(shape)
            .background(
                if (selected) OrbitThemeTokens.palette.selectedChip else Brush.verticalGradient(
                    listOf(OrbitColors.Glass.copy(alpha = 0.40f), OrbitColors.Glass.copy(alpha = 0.22f)),
                ),
            )
            .border(
                1.dp,
                if (selected) Color.Transparent else OrbitColors.Glass.copy(alpha = 0.6f),
                shape,
            )
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Tab
                this.selected = selected
                onClick {
                    onClick()
                    true
                }
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) OrbitColors.Ink else OrbitColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun PanelSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(percent = 50)
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = OrbitColors.TextPrimary),
        cursorBrush = SolidColor(OrbitThemeTokens.palette.highlight),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = modifier
            .height(OrbitDimens.SearchFieldHeight)
            .focusRequester(focusRequester)
            // Label the field without merging descendants away: the text field keeps its
            // editable-text semantics (current value, set-text action) and TalkBack announces
            // it as a search box, not as a static label.
            .semantics { contentDescription = "Uygulama ara" },
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(OrbitThemeTokens.palette.glass, shape)
                    .border(1.dp, OrbitColors.Outline, shape)
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchGlyph()
                Spacer(Modifier.width(9.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Uygulama ara...",
                            color = OrbitColors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    innerTextField()
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClickLabel = "Aramayı temizle") { onQueryChange("") }
                            .semantics { contentDescription = "Aramayı temizle" },
                        contentAlignment = Alignment.Center,
                    ) {
                        OrbitSymbolIcon(OrbitSymbol.Close, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
    )
}

@Composable
private fun CloseGlyph(size: androidx.compose.ui.unit.Dp = 10.dp) {
    Canvas(Modifier.size(size)) {
        val stroke = 1.6.dp.toPx()
        drawLine(
            color = OrbitColors.TextSecondary,
            start = androidx.compose.ui.geometry.Offset(0f, 0f),
            end = androidx.compose.ui.geometry.Offset(this.size.width, this.size.height),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = OrbitColors.TextSecondary,
            start = androidx.compose.ui.geometry.Offset(this.size.width, 0f),
            end = androidx.compose.ui.geometry.Offset(0f, this.size.height),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}
