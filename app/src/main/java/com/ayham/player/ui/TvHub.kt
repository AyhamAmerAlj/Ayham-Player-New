package com.ayham.player.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ayham.player.AppViewModel
import com.ayham.player.data.Details
import com.ayham.player.data.Item
import com.ayham.player.data.Kind
import com.ayham.player.data.TmdbArt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.focusRequester

private class HubTab(val tab: Int, val key: String, val icon: ImageVector)

private val hubTabs = listOf(
    HubTab(0, "home", Icons.Filled.Home),
    HubTab(2, "movies", Icons.Filled.Movie),
    HubTab(3, "series", Icons.Filled.Tv),
    HubTab(1, "live", Icons.Filled.LiveTv),
    HubTab(4, "search", Icons.Filled.Search),
    HubTab(6, "settings", Icons.Filled.Settings),
)

/** الشريط العلوي للتنقل بين الأقسام (أيقونة + اسم، والقسم الحالي مخطَّط بلون التمييز) مع الملف الشخصي والساعة. */
@Composable
fun HubTopBar(vm: AppViewModel, modifier: Modifier = Modifier) {
    val ar = vm.lang == "ar"
    var clock by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val f = java.text.SimpleDateFormat("hh:mm", java.util.Locale.getDefault())
        while (true) { clock = f.format(java.util.Date()); delay(20_000) }
    }
    CompositionLocalProvider(LocalLayoutDirection provides (if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr)) {
        Row(modifier.fillMaxWidth().padding(horizontal = 44.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Focusable(Modifier, RoundedCornerShape(50), 1.08f, chrome = false, onClick = { vm.openSwitch() }) { f ->
                Box(Modifier.clip(RoundedCornerShape(50)).then(if (f) Modifier.border(2.dp, Color.White, RoundedCornerShape(50)) else Modifier)) { ProfileAvatar(vm, 40.dp) }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val shape = RoundedCornerShape(50)
                Row(
                    Modifier.clip(shape).feedGlass(shape, false).padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    hubTabs.filter { it.tab != 10 }.forEach { e ->
                        val sel = vm.tab == e.tab
                        Focusable(Modifier, RoundedCornerShape(50), 1.04f, chrome = false, onClick = { vm.selectTab(e.tab) }) { f ->
                            Row(
                                Modifier.clip(RoundedCornerShape(50)).background(if (f) Color.White else if (sel) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                val fg = if (f) Color.Black else Color.White.copy(alpha = if (sel) 1f else 0.72f)
                                Icon(e.icon, null, tint = fg, modifier = Modifier.size(19.dp))
                                RText(t(e.key), 14, fg, bold = sel || f, maxLines = 1)
                                if (sel && !f) Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(C.accent))
                            }
                        }
                    }
                }
            }
            RText(clock, 17, Color.White.copy(alpha = 0.85f), bold = true, maxLines = 1)
        }
    }
}

@OptIn(FlowPreview::class, ExperimentalFoundationApi::class, ExperimentalCoroutinesApi::class)
@Composable
fun HubScreen(vm: AppViewModel, heroItems: List<Item>, rows: List<FeedRowDef>) {
    val sH = LocalConfiguration.current.screenHeightDp
    val listH = (sH * 0.47f).dp
    val focusFlow = remember { MutableStateFlow<Item?>(null) }
    val now by focusFlow.collectAsState()
    val slow by remember { focusFlow.debounce(120) }.collectAsState(null)
    val stageItem = now ?: heroItems.firstOrNull()
    val slowItem = slow ?: heroItems.firstOrNull()
    val vspec = rememberVerticalPivot(0.10f)
    val state = rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val reqs = remember { HashMap<Long, androidx.compose.ui.focus.FocusRequester>() }
    val cols = remember { HashMap<Int, Int>() }
    // الصف السابق قد لا يكون مركَّبًا (خارج الشاشة) فيقفز التركيز للقائمة العلوية؛ لذا نمرّر إليه ثم نركّز عليه صراحةً.
    val goUp: (Int, Int) -> Unit = { ri, col ->
        scope.launch {
            state.scrollToItem(ri - 1)
            var done = false
            var n = 0
            while (!done && n < 12) {
                androidx.compose.runtime.withFrameNanos { }
                for (c in listOf(cols[ri - 1] ?: 0, col, 0)) {
                    val r = reqs[(ri - 1) * 100000L + c] ?: continue
                    if (runCatching { r.requestFocus() }.isSuccess) { done = true; break }
                }
                n++
            }
        }
    }

    Box(Modifier.fillMaxSize().background(C.bg)) {
        HubStage(vm, stageItem, slowItem, listH)
        HubTopBar(vm, Modifier.align(Alignment.TopCenter))
        CompositionLocalProvider(LocalBringIntoViewSpec provides vspec) {
            LazyColumn(
                state = state,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(listH),
                contentPadding = PaddingValues(bottom = 90.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(rows, key = { _, r -> r.key }) { ri, r -> HubRow(vm, r, ri, first = ri == 0, focusFlow, reqs, cols, goUp) }
            }
        }
        XmasBanner(vm.lang == "ar", Modifier.align(Alignment.TopEnd).padding(top = 70.dp, end = 28.dp))
    }
}

/** المسرح: خلفية ضخمة من فن العمل المركَّز عليه (تتغير بانتقال ناعم بعد توقف التنقل) + معلوماته. */
@Composable
private fun HubStage(vm: AppViewModel, item: Item?, slowItem: Item?, listH: androidx.compose.ui.unit.Dp) {
    val ar = vm.lang == "ar"
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val d0 by produceState<Details?>(null, slowItem?.key) {
        value = slowItem?.let { runCatching { if (it.kind == Kind.SERIES) vm.seriesInfo(it).details else vm.movieDetails(it) }.getOrNull() }
    }
    val art0 by produceState<TmdbArt?>(null, slowItem?.key) { value = slowItem?.let { vm.art(it) } }
    val synced = item != null && slowItem?.key == item.key
    val d = if (synced) d0 else null
    val art = if (synced) art0 else null
    var lastUrl by remember { mutableStateOf("") }
    val url = (art?.backdrop?.takeIf { it.isNotBlank() } ?: d?.backdrop?.takeIf { it.isNotBlank() } ?: slowItem?.image.orEmpty()).also { if (it.isNotBlank()) lastUrl = it }
    Box(Modifier.fillMaxSize()) {
        Crossfade(url, animationSpec = tween(220), label = "hubbg", modifier = Modifier.fillMaxSize()) { u ->
            if (u.isNotBlank()) Img(u, Modifier.fillMaxSize(), w = 1280, h = 720)
        }
        val side = listOf(C.bg.copy(alpha = 0.94f), C.bg.copy(alpha = 0.55f), Color.Transparent)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(if (rtl) side.reversed() else side)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to C.bg.copy(alpha = 0.55f), 0.22f to Color.Transparent, 0.5f to Color.Transparent, 0.74f to C.bg.copy(alpha = 0.92f), 1f to C.bg)))
        if (item != null) Column(
            Modifier.align(Alignment.TopStart).padding(start = 52.dp, top = 86.dp).fillMaxWidth(0.46f).fillMaxHeight().padding(bottom = listH),
            verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically),
        ) {
            val logo = art?.logo.orEmpty()
            if (logo.isNotBlank()) Img(logo, Modifier.height(72.dp).widthIn(max = 330.dp), ContentScale.Fit, w = 480, h = 160)
            else RText(rememberArabicName(item) ?: item.name, 32, Color.White, bold = true, maxLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val kindLabel = when (item.kind) { Kind.SERIES -> if (ar) "مسلسل" else "Series"; Kind.MOVIE -> if (ar) "فيلم" else "Movie"; else -> "" }
                if (kindLabel.isNotBlank()) Box(Modifier.clip(RoundedCornerShape(6.dp)).background(C.accent).padding(horizontal = 8.dp, vertical = 2.dp)) { RText(kindLabel, 12, Color.Black, bold = true, maxLines = 1) }
                val rate = (d?.rating?.takeIf { it.isNotBlank() && it != "0" } ?: item.rating.takeIf { it.isNotBlank() && it != "0" })
                val meta = listOfNotNull(
                    d?.genre?.split(",", "،", "/")?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() },
                    d?.year?.takeIf { it.isNotBlank() },
                    d?.duration?.takeIf { it.isNotBlank() },
                    rate?.let { "★ $it" },
                )
                if (meta.isNotEmpty()) RText(meta.joinToString("  •  "), 14, Color.White.copy(alpha = 0.85f), bold = true, maxLines = 1)
            }
            d?.plot?.takeIf { it.isNotBlank() }?.let { BodyText(it, 14, Color.White.copy(alpha = 0.86f), maxLines = 3) }
            val cast = d?.cast?.takeIf { it.isNotBlank() }
            if (cast != null) BodyText((if (ar) "البطولة: " else "Starring: ") + cast.split(",", "،").take(3).joinToString("، ") { it.trim() }, 12, Color.White.copy(alpha = 0.6f), maxLines = 1)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HubRow(
    vm: AppViewModel, def: FeedRowDef, ri: Int, first: Boolean, focusFlow: MutableStateFlow<Item?>,
    reqs: HashMap<Long, androidx.compose.ui.focus.FocusRequester>, cols: HashMap<Int, Int>, goUp: (Int, Int) -> Unit,
) {
    var loaded by remember(def.key) { mutableStateOf<List<Item>?>(null) }
    LaunchedEffect(def.key) {
        val l = def.loader
        if (l != null && loaded == null) loaded = runCatching { l() }.getOrDefault(emptyList())
    }
    val items = loaded ?: def.items
    if (items.size < 3) return
    val sH = LocalConfiguration.current.screenHeightDp
    val tileH = (sH * 0.31f).dp
    val tileW = tileH * 0.68f
    val hspec = rememberPivotSpec(52.dp)
    val ranked = def.key.startsWith("top10")
    Column {
        RText(def.title, 18, Color.White.copy(alpha = 0.92f), bold = true, maxLines = 1, modifier = Modifier.padding(start = 52.dp, end = 52.dp, top = 6.dp, bottom = 6.dp))
        CompositionLocalProvider(LocalBringIntoViewSpec provides hspec) {
            LazyRow(
                Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 52.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(items, key = { _, it -> it.key }) { idx, it ->
                    HubTile(vm, it, tileW, tileH, rank = if (ranked) idx + 1 else 0, remain = def.remain, autoFocus = first && idx == 0, focusFlow = focusFlow,
                        req = reqs.getOrPut(ri * 100000L + idx) { androidx.compose.ui.focus.FocusRequester() },
                        onFocused = { cols[ri] = idx },
                        onUp = if (ri > 0) ({ goUp(ri, idx) }) else null,
                    ) { vm.openDetail(it) }
                }
            }
        }
    }
}

@Composable
private fun HubTile(
    vm: AppViewModel, item: Item, w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp,
    rank: Int, remain: Boolean, autoFocus: Boolean, focusFlow: MutableStateFlow<Item?>,
    req: androidx.compose.ui.focus.FocusRequester, onFocused: () -> Unit, onUp: (() -> Unit)?, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val prog = LocalProgress.current(item.key)
    Column(Modifier.width(w)) {
        val mod = Modifier.fillMaxWidth().height(h)
            .focusRequester(req)
            .onPreviewKeyEvent { e ->
                if (onUp != null && e.key == androidx.compose.ui.input.key.Key.DirectionUp) {
                    if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) onUp()
                    true
                } else false
            }
            .onFocusChanged { if (it.hasFocus) { focusFlow.value = item; onFocused() } }
        Focusable(if (autoFocus) mod.autoFocus() else mod, shape, 1.12f, chrome = false, onClick = onClick) { f ->
            Box(
                Modifier.fillMaxSize()
                    .clip(shape).background(C.surface)
                    .then(if (f) Modifier.border(3.dp, Color.White, shape) else Modifier),
            ) {
                if (item.image.isBlank()) RText(item.name.take(1), 40, C.surfaceHi, bold = true, modifier = Modifier.align(Alignment.Center))
                Img(item.image, Modifier.fillMaxSize(), w = 300, h = 450)
                if (!f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                if (PosterTitles.on && item.kind != Kind.LIVE) PosterTitleBand(item, f)
                if (rank > 0) Box(
                    Modifier.align(Alignment.TopStart).padding(8.dp).size(30.dp).clip(RoundedCornerShape(50))
                        .background(Brush.linearGradient(listOf(C.accent, C.primary))), contentAlignment = Alignment.Center,
                ) { RText(rank.toString(), 15, Color.Black, bold = true, maxLines = 1) }
                if (prog != null && prog > 0.02f && prog < 0.97f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.White.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxWidth(prog).fillMaxSize().background(C.accent))
                    }
                }
            }
        }
        if (remain) remainText(vm, item.key, vm.lang == "ar")?.let { BodyText(it, 12, C.accent, maxLines = 1, modifier = Modifier.padding(top = 6.dp, start = 2.dp)) }
    }
}
