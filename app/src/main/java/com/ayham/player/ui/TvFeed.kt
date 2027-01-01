package com.ayham.player.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ayham.player.AppViewModel
import com.ayham.player.data.Details
import com.ayham.player.data.Item
import com.ayham.player.data.Kind
import com.ayham.player.data.TmdbArt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** يفتح القائمة الجانبية (يُوفَّر من الشاشة الرئيسية). */
val LocalOpenDrawer = staticCompositionLocalOf<() -> Unit> { {} }

class FeedRowDef(
    val key: String,
    val title: String,
    val items: List<Item> = emptyList(),
    val loader: (suspend () -> List<Item>)? = null,
    val remain: Boolean = false,
)

/** زجاج شفاف خفيف (بدون بلور) لأزرار الواجهة. */
fun Modifier.feedGlass(shape: androidx.compose.ui.graphics.Shape, focused: Boolean = false): Modifier =
    this.background(
        Brush.verticalGradient(if (focused) listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.16f)) else listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.06f))),
        shape,
    ).border(
        if (focused) 2.dp else 1.dp,
        Brush.linearGradient(
            if (focused) listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.7f))
            else listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.22f)),
        ),
        shape,
    )

/** تمرير عمودي بنمط المنصات: الصف المُركَّز يثبت عند ~40% من ارتفاع الشاشة بحركة ناعمة. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberVerticalPivot(frac: Float): BringIntoViewSpec = remember(frac) {
    object : BringIntoViewSpec {
        override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> = tween(150, easing = FastOutSlowInEasing)
        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
            val target = containerSize * frac
            return if (size > containerSize * 0.18f) {
                if (offset > target - 6f && offset < target + 6f) 0f else offset - target
            } else {
                if (offset >= 0f && offset + size <= containerSize) 0f else if (offset < 0f) offset else offset + size - containerSize
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FeedScreen(vm: AppViewModel, heroItems: List<Item>, rows: List<FeedRowDef>) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val vspec = rememberVerticalPivot(0.40f)
    Box(Modifier.fillMaxSize().background(C.bg)) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides vspec) {
            LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 80.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "hero") {
                    FeedHero(vm, heroItems, active = state.firstVisibleItemIndex == 0) { scope.launch { state.animateScrollToItem(0) } }
                }
                items(rows, key = { it.key }) { r -> FeedRow(vm, r) }
            }
        }
        XmasBanner(vm.lang == "ar", Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 28.dp))
    }
}

@Composable
private fun FeedHero(vm: AppViewModel, items: List<Item>, active: Boolean, onFocusHero: () -> Unit) {
    val sH = LocalConfiguration.current.screenHeightDp
    val h = (sH * 0.60f).dp
    val ar = vm.lang == "ar"
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var idx by remember { mutableIntStateOf(0) }
    LaunchedEffect(items.size, active) {
        if (items.size > 1 && active) while (true) { delay(8000); idx = (idx + 1) % items.size }
    }
    val item = items.getOrNull(idx.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    Box(Modifier.fillMaxWidth().height(h)) {
        if (item == null) { HeroTopButtons(vm, onFocusHero); return@Box }
        val d by produceState<Details?>(null, item.key) {
            value = runCatching { if (item.kind == Kind.SERIES) vm.seriesInfo(item).details else vm.movieDetails(item) }.getOrNull()
        }
        val art by produceState<TmdbArt?>(null, item.key) { value = vm.art(item) }
        val url = art?.backdrop ?: d?.backdrop?.takeIf { it.isNotBlank() } ?: item.image
        Crossfade(url, animationSpec = tween(450), label = "hb", modifier = Modifier.fillMaxSize()) { u ->
            Img(u, Modifier.fillMaxSize(), w = 1280, h = 720)
        }
        val side = listOf(Color.Black.copy(alpha = 0.88f), Color.Black.copy(alpha = 0.5f), Color.Transparent)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(if (rtl) side.reversed() else side)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color.Transparent, 1f to C.bg)))

        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 44.dp, bottom = 34.dp).fillMaxWidth(0.5f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val logo = art?.logo.orEmpty()
            if (logo.isNotBlank()) Img(logo, Modifier.height(78.dp).widthIn(max = 320.dp), ContentScale.Fit, w = 480, h = 160)
            else RText(rememberArabicName(item) ?: item.name, 34, Color.White, bold = true, maxLines = 2)
            val meta = listOfNotNull(
                d?.genre?.split(",", "،", "/")?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() },
                d?.year?.takeIf { it.isNotBlank() },
                d?.duration?.takeIf { it.isNotBlank() },
                (d?.rating?.takeIf { it.isNotBlank() && it != "0" } ?: item.rating.takeIf { it.isNotBlank() && it != "0" })?.let { "★ $it" },
            )
            if (meta.isNotEmpty()) RText(meta.joinToString("  •  "), 14, tc(0xFFD0D0D0), bold = true, maxLines = 1)
            d?.plot?.takeIf { it.isNotBlank() }?.let { BodyText(it, 14, tc(0xFFE0E0E0), maxLines = 3) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                Focusable(Modifier.autoFocus().onFocusChanged { if (it.hasFocus) onFocusHero() }, RoundedCornerShape(50), 1.05f, chrome = false, onClick = { if (item.kind == Kind.MOVIE) vm.playMovie(item) else vm.openDetail(item) }) { f ->
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (f) Color.White else Color.White.copy(alpha = 0.88f)).padding(horizontal = 30.dp, vertical = 9.dp)) {
                        RText("▶  " + t("watch_now"), 16, Color.Black, bold = true, maxLines = 1)
                    }
                }
                Focusable(Modifier.onFocusChanged { if (it.hasFocus) onFocusHero() }, RoundedCornerShape(50), 1.05f, chrome = false, onClick = { vm.openDetail(item) }) { f ->
                    Box(Modifier.clip(RoundedCornerShape(50)).feedGlass(RoundedCornerShape(50), f).padding(horizontal = 26.dp, vertical = 9.dp)) {
                        RText(if (ar) "مزيد من المعلومات" else "More info", 16, Color.White, bold = true, maxLines = 1)
                    }
                }
            }
        }
        // نقاط التنقل بين العناصر المميزة
        if (items.size > 1) Row(Modifier.align(Alignment.BottomEnd).padding(end = 44.dp, bottom = 40.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items.indices.forEach { i ->
                Box(Modifier.height(6.dp).width(if (i == idx) 22.dp else 6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = if (i == idx) 0.95f else 0.4f)))
            }
        }
        HeroTopButtons(vm, onFocusHero)
    }
}

@Composable
private fun BoxScope.HeroTopButtons(vm: AppViewModel, onFocusHero: () -> Unit) {
        val open = LocalOpenDrawer.current
        Row(Modifier.align(Alignment.TopStart).padding(top = 18.dp, start = 26.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Focusable(Modifier.onFocusChanged { if (it.hasFocus) onFocusHero() }, RoundedCornerShape(50), 1.08f, chrome = false, onClick = open) { f ->
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).feedGlass(RoundedCornerShape(50), f), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Menu, null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
            Focusable(Modifier.onFocusChanged { if (it.hasFocus) onFocusHero() }, RoundedCornerShape(50), 1.08f, chrome = false, onClick = { vm.selectTab(4) }) { f ->
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).feedGlass(RoundedCornerShape(50), f), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Search, null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
        }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedRow(vm: AppViewModel, def: FeedRowDef) {
    var loaded by remember(def.key) { mutableStateOf<List<Item>?>(null) }
    LaunchedEffect(def.key) {
        val l = def.loader
        if (l != null && loaded == null) loaded = runCatching { l() }.getOrDefault(emptyList())
    }
    val items = loaded ?: def.items
    if (items.size < 3) return
    val sW = LocalConfiguration.current.screenWidthDp
    val cardW = (sW * 0.215f).dp
    val hspec = rememberPivotSpec(44.dp)
    Column {
        RText(def.title, 20, C.text, bold = true, maxLines = 1, modifier = Modifier.padding(start = 44.dp, end = 44.dp, top = 10.dp, bottom = 8.dp))
        CompositionLocalProvider(LocalBringIntoViewSpec provides hspec) {
            LazyRow(
                Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 44.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(items, key = { it.key }) { it -> LandCard(vm, it, cardW, def.remain) { vm.openDetail(it) } }
            }
        }
    }
}

private fun remainText(vm: AppViewModel, key: String, ar: Boolean): String? {
    val p = vm.progressOf(key) ?: return null
    val left = (p.second - p.first) / 60_000L
    if (p.second <= 0 || left <= 0) return null
    val h = left / 60; val m = left % 60
    return if (ar) "متبقي " + (if (h > 0) "$h س " else "") + "$m د" else "" + (if (h > 0) "${h}h " else "") + "${m}m left"
}

@Composable
fun LandCard(vm: AppViewModel, item: Item, w: Dp, remain: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val art by produceState<TmdbArt?>(null, item.key) { value = vm.art(item) }
    val prog = LocalProgress.current(item.key)
    Column(Modifier.width(w)) {
        Focusable(Modifier.fillMaxWidth().aspectRatio(16f / 9f), shape, 1.06f, chrome = false, onClick = onClick) { f ->
            Box(Modifier.fillMaxSize().clip(shape).background(tc(0xFF1A1A1A)).then(if (f) Modifier.border(3.dp, C.accent, shape) else Modifier)) {
                val a = art
                if (a != null && a.backdrop.isNotEmpty()) {
                    Img(a.backdrop, Modifier.fillMaxSize(), w = 480, h = 270)
                    if (a.logo.isNotEmpty()) {
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))))
                        Img(a.logo, Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).fillMaxWidth(0.55f).height(w * 0.15f), ContentScale.Fit, w = 300, h = 100)
                    }
                } else {
                    Img(item.image, Modifier.fillMaxSize(), w = 300, h = 450)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
                    BodyText(item.name, 12, Color.White, bold = true, maxLines = 2, modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
                }
                if (prog != null && prog > 0.02f && prog < 0.97f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxWidth(prog).fillMaxSize().background(C.accent))
                    }
                }
            }
        }
        if (remain) {
            val ar = vm.lang == "ar"
            BodyText(rememberArabicName(item) ?: item.name, 13, Color.White, bold = true, maxLines = 1, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
            remainText(vm, item.key, ar)?.let { BodyText(it, 12, C.accent, maxLines = 1, modifier = Modifier.padding(start = 2.dp)) }
        }
    }
}

// ===================== صفحات جاهزة =====================

@Composable
fun FeedHome(
    vm: AppViewModel,
    recMovies: List<Item>, recSeries: List<Item>,
    newMovies: List<Item>, newSeries: List<Item>,
    trendMovies: List<Item>, trendSeries: List<Item>,
    topMovies: List<Item>, topSeries: List<Item>,
    horrorMovies: List<Item>, horrorSeries: List<Item>,
) {
    val ar = vm.lang == "ar"
    var xmas by remember { mutableStateOf<List<Item>>(emptyList()) }
    LaunchedEffect(vm.dataVersion) { if (XmasSeason.active) xmas = vm.xmasItems() }
    val top10 = remember(topMovies, topSeries) {
        val a = topMovies.take(5); val b = topSeries.take(5)
        (a.zip(b).flatMap { listOf(it.first, it.second) } + a.drop(b.size) + b.drop(a.size)).distinctBy { it.key }
    }
    val hero = remember(trendMovies, trendSeries, topMovies, topSeries) {
        (trendMovies.take(2) + trendSeries.take(2) + topMovies.take(2) + topSeries.take(1)).filter { it.image.isNotBlank() }.distinctBy { it.key }.take(5)
    }
    val tr = vm.recent
    val rows = run {
        buildList {
            if (xmas.size >= 3) add(FeedRowDef("xmas", if (ar) "🎄 أجواء الكرسمس" else "🎄 Christmas picks", xmas))
            add(FeedRowDef("top10", if (ar) "أفضل 10 اليوم" else "Top 10 today", top10))
            add(FeedRowDef("cont", t("continue_watching"), tr, remain = true))
            add(FeedRowDef("tm", t("trend_movies"), trendMovies))
            add(FeedRowDef("ts", t("trend_series"), trendSeries))
            add(FeedRowDef("nm", t("recent_movies"), newMovies))
            add(FeedRowDef("ns", t("recent_series"), newSeries))
            add(FeedRowDef("rm", t("rec_movies"), recMovies))
            add(FeedRowDef("rs", t("rec_series"), recSeries))
            add(FeedRowDef("hm", t("hall_movies"), horrorMovies))
            add(FeedRowDef("hs", t("hall_series"), horrorSeries))
            add(FeedRowDef("topm", t("top_rated"), topMovies))
            add(FeedRowDef("later", t("watch_later"), vm.later))
        }
    }
    FeedScreen(vm, hero, rows)
}

@Composable
fun FeedBrowse(vm: AppViewModel, kind: Kind) {
    val ar = vm.lang == "ar"
    var hero by remember(kind, vm.dataVersion) { mutableStateOf<List<Item>>(emptyList()) }
    LaunchedEffect(kind, vm.dataVersion) {
        hero = runCatching { vm.topItems(kind, 12) }.getOrDefault(emptyList()).filter { it.image.isNotBlank() }.take(5)
    }
    val cats = vm.categories[kind].orEmpty()
    val rows = run {
        buildList {
            add(FeedRowDef("top10_$kind", if (ar) "أفضل 10 اليوم" else "Top 10 today", loader = { vm.topItems(kind, 10) }))
            add(FeedRowDef("cont_$kind", t("continue_watching"), vm.historyOf(kind).distinctBy { it.key }.take(20), remain = true))
            add(FeedRowDef("trend_$kind", t(if (kind == Kind.SERIES) "trend_series" else "trend_movies"), loader = { vm.trending(kind) }))
            add(FeedRowDef("new_$kind", t(if (kind == Kind.SERIES) "recent_series" else "recent_movies"), loader = { vm.recentItems(kind, 24) }))
            add(FeedRowDef("rec_$kind", t(if (kind == Kind.SERIES) "rec_series" else "rec_movies"), loader = { vm.recommendedFor(kind) }))
            add(FeedRowDef("top_$kind", t("top_rated"), loader = { vm.topItems(kind, 24) }))
            cats.take(16).forEach { c -> add(FeedRowDef("cat_${kind}_${c.id}", c.name, loader = { vm.inCategory(kind, c.id, 30, 0) })) }
        }
    }
    FeedScreen(vm, hero, rows)
}
