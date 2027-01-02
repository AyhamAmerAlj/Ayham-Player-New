package com.ayham.player.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayham.player.AppViewModel
import com.ayham.player.data.Details
import com.ayham.player.data.Episode
import com.ayham.player.data.Item
import com.ayham.player.data.Kind
import com.ayham.player.data.SeriesInfo
import com.ayham.player.data.TmdbArt
import kotlinx.coroutines.launch

/**
 * صفحة العمل السينمائية: خلفية بفن العمل بلون البوستر، شعار العنوان، حلقة التقييم، أزرار كبيرة،
 * ثم تبويبات (الحلقات / التفاصيل / مشابه) تُعرض واحدة كل مرة لسلاسة التنقل.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvCinemaBody(
    vm: AppViewModel, item: Item, d: Details?, imdb: String?, info: SeriesInfo?,
    seasons: Map<Int, List<Episode>>, curSeason: Int, eps: List<Episode>, versions: List<Item>,
    similarItems: List<Item>, franchise: List<Pair<Int, Item>>,
    onSeason: (Int) -> Unit, onVersions: () -> Unit, onActor: (String) -> Unit,
) {
    val isSeries = item.kind == Kind.SERIES
    val ar = vm.lang == "ar"
    val sH = LocalConfiguration.current.screenHeightDp
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val accent = rememberPosterColor(item.image)
    val base = lerp(C.bg, accent, 0.10f)
    val art by produceState<TmdbArt?>(null, item.key) { value = vm.art(item) }
    val bg = art?.backdrop?.takeIf { it.isNotBlank() } ?: d?.backdrop.orEmpty().ifEmpty { item.image }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val vspec = rememberVerticalPivot(0.06f)
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val dim by animateFloatAsState(if (scrolled) 0.86f else 0f, tween(280), label = "cdim")
    val toTop: () -> Unit = { if (listState.firstVisibleItemIndex > 0) scope.launch { listState.animateScrollToItem(0) } }

    val tabs = buildList {
        if (isSeries && eps.isNotEmpty()) add(0 to (if (ar) "الحلقات" else "Episodes"))
        add(1 to (if (ar) "التفاصيل" else "Details"))
        if (similarItems.size >= 3 || franchise.size >= 2) add(2 to (if (ar) "أعمال مشابهة" else "More like this"))
    }
    var tab by remember(item.key) { mutableIntStateOf(if (isSeries) 0 else 1) }
    val curTab = if (tabs.any { it.first == tab }) tab else tabs.first().first

    Box(Modifier.fillMaxSize().background(base)) {
        // ---- الخلفية الثابتة ----
        Crossfade2(bg)
        val side = listOf(base.copy(alpha = 0.94f), base.copy(alpha = 0.55f), Color.Transparent)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(if (rtl) side.reversed() else side)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(accent.copy(alpha = 0.34f), Color.Transparent), center = Offset(if (rtl) 260f else 1650f, 260f), radius = 1200f)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to base.copy(alpha = 0.5f), 0.25f to Color.Transparent, 0.55f to base.copy(alpha = 0.9f), 1f to base)))
        if (dim > 0f) Box(Modifier.fillMaxSize().background(base.copy(alpha = dim)))

        CompositionLocalProvider(LocalBringIntoViewSpec provides vspec) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
                item(key = "hero") { CineHero(vm, item, d, imdb, art, accent, seasons, eps, versions, onVersions, toTop, (sH * 0.66f).dp) }
                item(key = "tabs") {
                    Row(Modifier.padding(horizontal = 52.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        tabs.forEach { (id, label) ->
                            val sel = curTab == id
                            val shape = RoundedCornerShape(50)
                            Focusable(Modifier.onFocusChanged { if (it.hasFocus) tab = id }, shape, 1.05f, chrome = false, onClick = { tab = id }) { f ->
                                Box(
                                    Modifier.clip(shape).background(if (f) Color.White else if (sel) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.10f))
                                        .padding(horizontal = 22.dp, vertical = 9.dp),
                                ) { RText(label, 16, if (f) Color.Black else Color.White, bold = sel || f, maxLines = 1) }
                            }
                        }
                    }
                }
                item(key = "tab_$curTab") {
                    when (curTab) {
                        0 -> CineEpisodes(vm, item, seasons, curSeason, eps, accent, onSeason)
                        1 -> CineDetails(vm, item, d, imdb, accent, onActor)
                        else -> Column {
                            if (franchise.size >= 2) ContentRow(if (ar) "أجزاء السلسلة" else "The collection", franchise.map { it.second }) { vm.openDetail(it) }
                            if (similarItems.size >= 3) ContentRow(t("similar"), similarItems) { vm.openDetail(it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Crossfade2(url: String) {
    androidx.compose.animation.Crossfade(url, animationSpec = tween(500), label = "cbg", modifier = Modifier.fillMaxSize()) { u ->
        if (u.isNotBlank()) Img(u, Modifier.fillMaxSize(), w = 1280, h = 720)
    }
}

@Composable
private fun CineHero(
    vm: AppViewModel, item: Item, d: Details?, imdb: String?, art: TmdbArt?, accent: Color,
    seasons: Map<Int, List<Episode>>, eps: List<Episode>, versions: List<Item>,
    onVersions: () -> Unit, toTop: () -> Unit, h: Dp,
) {
    val isSeries = item.kind == Kind.SERIES
    val ar = vm.lang == "ar"
    val score = (imdb ?: d?.rating ?: item.rating).orEmpty().replace(',', '.').trim().toFloatOrNull()?.takeIf { it > 0f }?.coerceAtMost(10f)
    Row(
        Modifier.fillMaxWidth().height(h).padding(horizontal = 52.dp),
        horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
            // شارات
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(accent).padding(horizontal = 12.dp, vertical = 3.dp)) {
                    RText(t(if (isSeries) "series" else "movies"), 13, Color.Black, bold = true, maxLines = 1)
                }
                if (score != null && score >= 8f) Box(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, Color(0xFFF5C518), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 2.dp)) {
                    RText(if (ar) "⭐ من الأعلى تقييمًا" else "⭐ Top rated", 12, Color(0xFFF5C518), bold = true, maxLines = 1)
                }
            }
            // الشعار أو العنوان
            val logo = art?.logo.orEmpty()
            if (logo.isNotBlank()) Img(logo, Modifier.height(86.dp).widthIn(max = 380.dp), ContentScale.Fit, w = 560, h = 190)
            else androidx.compose.material3.Text(
                item.name, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = AppFont, fontSize = 40.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black, color = Color.White, lineHeight = 48.sp,
                    shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(0f, 6f), 22f),
                ),
            )
            // سطر المعلومات مع حلقة التقييم
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (score != null) RatingRing(score, accent)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val line1 = listOfNotNull(
                        d?.year?.takeIf { it.isNotBlank() },
                        if (isSeries && seasons.isNotEmpty()) "${seasons.size} " + (if (ar) "موسم" else "seasons") + " · ${seasons.values.sumOf { it.size }} " + (if (ar) "حلقة" else "ep")
                        else d?.duration?.takeIf { it.isNotBlank() },
                    )
                    if (line1.isNotEmpty()) RText(line1.joinToString("   •   "), 15, Color.White.copy(alpha = 0.92f), bold = true, maxLines = 1)
                    val genres = d?.genre?.split(",", "،", "/")?.map { it.trim() }?.filter { it.isNotBlank() }?.take(3).orEmpty()
                    if (genres.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        genres.forEach { g -> Box(Modifier.clip(RoundedCornerShape(50)).border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(50)).padding(horizontal = 11.dp, vertical = 2.dp)) { BodyText(g, 12, Color.White, bold = true, maxLines = 1) } }
                    }
                }
            }
            // القصة
            val plot = d?.plot.orEmpty()
            var showPlot by remember(item.key) { mutableStateOf(false) }
            if (plot.isNotBlank()) {
                Focusable(Modifier.fillMaxWidth(0.92f).onFocusChanged { if (it.hasFocus) toTop() }, RoundedCornerShape(12.dp), 1f, chrome = false, onClick = { showPlot = true }) { f ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (f) Color.Black.copy(alpha = 0.35f) else Color.Transparent)
                            .border(1.5.dp, if (f) accent else Color.Transparent, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        BodyText(plot, 15, Color.White.copy(alpha = 0.9f), maxLines = 3)
                        if (f) RText(if (ar) "اقرأ القصة كاملة  ▾" else "Read the full story  ▾", 13, accent, bold = true, maxLines = 1)
                    }
                }
            }
            if (showPlot) PlotDialog(item.name, plot, accent) { showPlot = false }
            // الأزرار
            val progress = if (isSeries) null else vm.progressOf(item.key)
            val canResume = progress != null && progress.first > 10_000 && progress.first < progress.second * 0.92
            var startIdx = 0
            if (isSeries) {
                val partial = eps.indexOfFirst { val p = vm.progressOf(it.key); p != null && p.first > 10_000 && p.first < p.second * 0.92 }
                startIdx = if (partial >= 0) partial else eps.indexOfFirst { val p = vm.progressOf(it.key); p == null || p.first < p.second * 0.92 }.coerceAtLeast(0)
            }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isSeries || eps.isNotEmpty()) {
                    val sub = when {
                        isSeries -> eps.getOrNull(startIdx)?.let { "S${it.season} · E${it.num}" }
                        canResume -> progress?.let { "-" + ((it.second - it.first) / 60_000L) + (if (ar) " د" else " min") }
                        else -> null
                    }
                    val shape = RoundedCornerShape(50)
                    Focusable(Modifier.autoFocus().onFocusChanged { if (it.hasFocus) toTop() }, shape, 1.07f, chrome = false, onClick = { if (isSeries) vm.playEpisodes(item, eps, startIdx) else vm.playMovie(item) }) { f ->
                        Row(
                            Modifier.height(54.dp).clip(shape)
                                .background(if (f) Brush.horizontalGradient(listOf(Color.White, Color.White)) else Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.78f))))
                                .padding(horizontal = 28.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(28.dp))
                            RText(if (canResume || (isSeries && startIdx > 0)) t("resume") else t("play"), 18, Color.Black, bold = true, maxLines = 1)
                            if (sub != null) RText(sub, 13, Color.Black.copy(alpha = 0.7f), bold = true, maxLines = 1)
                        }
                    }
                }
                if (versions.size > 1) CineBtn(Icons.Filled.Layers, (if (ar) "النسخ" else "Versions") + " (${versions.size})", accent, toTop) { onVersions() }
                val fav = vm.isIn("fav", item)
                CineBtn(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, if (fav) t("remove_fav") else t("add_fav"), accent, toTop) { vm.toggle("fav", item) }
                val later = vm.isIn("later", item)
                CineBtn(if (later) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, if (later) t("remove_later") else t("add_later"), accent, toTop) { vm.toggle("later", item) }
                val w = vm.isIn("watched", item)
                CineBtn(if (w) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (w) t("unmark_watched") else t("mark_watched"), accent, toTop) { vm.toggle("watched", item) }
            }
        }
        // البوستر مع توهج بلون العمل
        val pH = h - 40.dp
        val pShape = RoundedCornerShape(20.dp)
        Box(
            Modifier.padding(bottom = 22.dp).width(pH * 2f / 3f).height(pH)
                .shadow(30.dp, pShape, ambientColor = accent, spotColor = accent)
                .clip(pShape).background(C.surface)
                .border(1.5.dp, Brush.verticalGradient(listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.15f))), pShape),
        ) { Img(item.image, Modifier.fillMaxSize(), w = 420, h = 630) }
    }
}



@Composable
private fun RatingRing(score: Float, accent: Color) {
    Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 5.dp.toPx()
            val tl = Offset(sw / 2, sw / 2); val sz = Size(size.width - sw, size.height - sw)
            drawArc(Color.White.copy(alpha = 0.16f), 0f, 360f, false, topLeft = tl, size = sz, style = Stroke(sw))
            drawArc(accent, -90f, 360f * score / 10f, false, topLeft = tl, size = sz, style = Stroke(sw, cap = StrokeCap.Round))
        }
        RText(String.format(java.util.Locale.US, "%.1f", score), 16, Color.White, bold = true, maxLines = 1)
    }
}

@Composable
private fun CineBtn(icon: ImageVector, label: String, accent: Color, toTop: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Focusable(Modifier.onFocusChanged { if (it.hasFocus) toTop() }, shape, 1.08f, chrome = false, onClick = onClick) { f ->
        Row(
            Modifier.animateContentSize(tween(160)).height(54.dp).clip(shape)
                .background(if (f) Color.White else Color.Black.copy(alpha = 0.38f))
                .border(1.dp, if (f) Color.White else Color.White.copy(alpha = 0.3f), shape)
                .padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, null, tint = if (f) Color.Black else Color.White, modifier = Modifier.size(24.dp))
            if (f) RText(label, 15, Color.Black, bold = true, maxLines = 1)
        }
    }
}

/** الحلقات: أقراص مواسم، ملخص الحلقة المركَّز عليها، وصف من بطاقات عريضة 16:9 مع تقدّم المشاهدة. */
@Composable
private fun CineEpisodes(
    vm: AppViewModel, series: Item, seasons: Map<Int, List<Episode>>, curSeason: Int, eps: List<Episode>,
    accent: Color, onSeason: (Int) -> Unit,
) {
    val ar = vm.lang == "ar"
    val nHist = vm.history.size + vm.watched.size
    fun fracOf(e: Episode): Float { val p = vm.progressOf(e.key); return if (p != null && p.second > 0) (p.first.toFloat() / p.second).coerceIn(0f, 1f) else 0f }
    val nextIdx = remember(eps, nHist) {
        val partial = eps.indexOfFirst { val f = fracOf(it); f > 0.01f && f <= 0.92f }
        if (partial >= 0) partial else eps.indexOfFirst { fracOf(it) <= 0.92f }.let { if (it < 0) 0 else it }
    }
    val listState = rememberLazyListState()
    var focusIdx by remember(curSeason, nextIdx) { mutableIntStateOf(nextIdx) }
    androidx.compose.runtime.LaunchedEffect(curSeason, nextIdx) { runCatching { listState.scrollToItem((nextIdx - 1).coerceAtLeast(0)) } }
    val doneBySeason = remember(seasons, nHist) { seasons.mapValues { (_, l) -> l.count { fracOf(it) > 0.92f } } }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (seasons.size > 1) LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 52.dp, vertical = 4.dp)) {
            itemsIndexed(seasons.keys.toList()) { _, sn ->
                val sel = sn == curSeason
                val total = seasons[sn]?.size ?: 0
                val dn = doneBySeason[sn] ?: 0
                val shape = RoundedCornerShape(14.dp)
                Focusable(Modifier.onFocusChanged { if (it.hasFocus && !sel) onSeason(sn) }, shape, 1.05f, chrome = false, onClick = { onSeason(sn) }) { f ->
                    Row(
                        Modifier.clip(shape).background(if (f) Color.White else if (sel) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.10f)).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RText((if (ar) "الموسم " else "Season ") + sn, 15, if (f) Color.Black else Color.White, bold = true, maxLines = 1)
                        RText(if (dn >= total && total > 0) "✓" else "$total", 12, if (f) Color.Black.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.7f), bold = true, maxLines = 1)
                    }
                }
            }
        }
        val cur = eps.getOrNull(focusIdx.coerceIn(0, (eps.size - 1).coerceAtLeast(0)))
        if (cur != null) Column(Modifier.padding(horizontal = 52.dp).fillMaxWidth(0.7f).height(86.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                RText("S$curSeason · E${cur.num}", 13, accent, bold = true, maxLines = 1)
                if (cur.duration.isNotBlank()) RText(cur.duration, 12, Color.White.copy(alpha = 0.65f), maxLines = 1)
            }
            RText(cur.title.ifBlank { "${t("episode")} ${cur.num}" }, 20, Color.White, bold = true, maxLines = 1)
            if (cur.plot.isNotBlank()) BodyText(cur.plot, 13, Color.White.copy(alpha = 0.78f), maxLines = 2)
        }
        LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(horizontal = 52.dp, vertical = 12.dp)) {
            itemsIndexed(eps, key = { _, e -> e.key }) { i, ep ->
                val frac = fracOf(ep)
                val isDone = frac > 0.92f
                val shape = RoundedCornerShape(14.dp)
                Focusable(Modifier.width(250.dp).aspectRatio(16f / 9f).onFocusChanged { if (it.hasFocus) focusIdx = i }, shape, 1.09f, chrome = false, onClick = { vm.playEpisodes(series, eps, i) }) { f ->
                    Box(
                        Modifier.fillMaxSize()
                            .then(if (f) Modifier.shadow(18.dp, shape, ambientColor = accent, spotColor = accent) else Modifier)
                            .clip(shape).background(C.surface)
                            .border(if (f) 3.dp else 1.dp, if (f) Color.White else if (i == nextIdx) accent else Color.White.copy(alpha = 0.14f), shape),
                    ) {
                        Img(ep.image.ifEmpty { series.image }, Modifier.fillMaxSize(), w = 400, h = 225)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
                        if (!f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
                        RText("${ep.num}", 30, if (f) Color.White else accent, bold = true, modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 6.dp))
                        if (f) Icon(Icons.Filled.PlayArrow, null, tint = Color.Black, modifier = Modifier.align(Alignment.Center).size(52.dp).background(Color.White, RoundedCornerShape(50)).padding(10.dp))
                        if (isDone) Icon(Icons.Filled.CheckCircle, null, tint = C.ok, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp))
                        if (frac > 0.01f && !isDone) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.25f))) {
                            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(accent))
                        }
                    }
                }
            }
        }
    }
}

/** التفاصيل: القصة كاملة + حقائق + الممثلون (دوائر) + لوحة التقييمات. */
@Composable
private fun CineDetails(vm: AppViewModel, item: Item, d: Details?, imdb: String?, accent: Color, onActor: (String) -> Unit) {
    val ar = vm.lang == "ar"
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.padding(horizontal = 52.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RText(if (ar) "القصة" else "Storyline", 20, Color.White, bold = true, maxLines = 1)
                BodyText(d?.plot?.ifBlank { null } ?: (if (ar) "لا توجد قصة متاحة." else "No storyline available."), 15, Color.White.copy(alpha = 0.88f), maxLines = 9)
                val facts = listOfNotNull(
                    d?.genre?.takeIf { it.isNotBlank() }?.let { (if (ar) "النوع" else "Genre") to it },
                    d?.year?.takeIf { it.isNotBlank() }?.let { (if (ar) "السنة" else "Year") to it },
                    d?.duration?.takeIf { it.isNotBlank() }?.let { (if (ar) "المدة" else "Runtime") to it },
                )
                facts.forEach { (k, v) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RText(k, 14, accent, bold = true, maxLines = 1, modifier = Modifier.width(80.dp))
                        BodyText(v, 14, Color.White.copy(alpha = 0.85f), maxLines = 2)
                    }
                }
            }
            Column(Modifier.weight(1f)) { RatingsPanel(vm, item, d?.year.orEmpty(), imdb) }
        }
        val names = d?.cast.orEmpty().split(",", "،").map { it.trim() }.filter { it.length >= 3 }.take(10)
        if (names.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RText(if (ar) "طاقم التمثيل" else "Cast", 20, Color.White, bold = true, maxLines = 1, modifier = Modifier.padding(horizontal = 52.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 52.dp, vertical = 10.dp)) {
                itemsIndexed(names) { _, n ->
                    Focusable(Modifier.width(96.dp), RoundedCornerShape(50), 1.08f, chrome = false, onClick = { onActor(n) }) { f ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                Modifier.size(72.dp).clip(RoundedCornerShape(50))
                                    .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.9f), C.surfaceHi)))
                                    .border(if (f) 3.dp else 1.dp, if (f) Color.White else Color.White.copy(alpha = 0.2f), RoundedCornerShape(50)),
                                contentAlignment = Alignment.Center,
                            ) { RText(n.take(1).uppercase(), 28, Color.White, bold = true, maxLines = 1) }
                            BodyText(n, 12, if (f) Color.White else Color.White.copy(alpha = 0.75f), bold = f, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}
