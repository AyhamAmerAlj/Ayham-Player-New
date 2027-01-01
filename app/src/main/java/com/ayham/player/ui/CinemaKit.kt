package com.ayham.player.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayham.player.AppViewModel
import com.ayham.player.data.Details
import com.ayham.player.data.Item
import com.ayham.player.data.Kind
import kotlinx.coroutines.delay

/** مكوّنات الواجهة السينمائية الجديدة (النسخة الأصلية فقط). */
enum class RowStyle { PORTRAIT, LAND, RANK }

/** عنوان صف: شريط لوني صغير + عنوان بخط عريض. */
@Composable
fun CinemaTitle(title: String, hpad: Dp) {
    RText(title, 21, tc(0xFFE5E5E5), bold = true, maxLines = 1, modifier = Modifier.padding(start = hpad, end = hpad, top = 8.dp))
}

/** بطاقة «تابع المشاهدة» الأفقية: بوستر صغير + العنوان + شريط التقدم. */
@Composable
fun LandCard(item: Item, h: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    val prog = LocalProgress.current(item.key)
    Focusable(modifier.width(h * 2.3f).height(h), shape, 1.08f, chrome = false, onClick = onClick) { f ->
        Row(
            Modifier.fillMaxSize().clip(shape).background(if (f) tc(0xFF2B2B2B) else tc(0xFF181818))
                .border(if (f) 3.dp else 0.dp, Color.White, shape),
        ) {
            Box(Modifier.width(h * 0.68f).fillMaxHeight()) {
                Img(item.image, Modifier.fillMaxSize(), w = 300, h = 450)
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Transparent, tc(0x66150E27)))))
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(34.dp).background(tc(0x88000000), RoundedCornerShape(50)).padding(4.dp))
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BodyText(item.name, 14, Color.White, bold = true, maxLines = 3)
                    BodyText(t(if (item.kind == Kind.SERIES) "series" else "movies"), 11, C.textDim, maxLines = 1)
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (prog != null && prog > 0.02f) {
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(tc(0x33FFFFFF))) {
                            Box(Modifier.fillMaxWidth(prog.coerceIn(0f, 1f)).fillMaxHeight().background(tc(0xFFE50914)))
                        }
                    }
                    BodyText(if (LocalLang.current == "ar") "متابعة" else "Resume", 12, tc(0xFFE5E5E5), bold = true, maxLines = 1)
                }
            }
        }
    }
}

/** صف سينمائي: يدخل بحركة تلاشٍ وصعود، وبوسترات تكبر عند التركيز. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CinemaRow(
    title: String, items: List<Item>, style: RowStyle, posterH: Dp, hpad: Dp,
    order: Int = 0, first: Boolean = false,
    onFocus: (Item) -> Unit = {}, onIndex: (Int) -> Unit = {}, onOpen: (Item) -> Unit,
) {
    if (items.isEmpty()) return
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(70L * order.coerceAtMost(5)); a.animateTo(1f, tween(420)) }
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 36f }) {
        CinemaTitle(title, hpad)
        val rowH = if (style == RowStyle.LAND) posterH * 0.78f else posterH
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides rememberPivotSpec(hpad)) {
        LazyRow(
            Modifier.fillMaxWidth().height(rowH + 26.dp),
            contentPadding = PaddingValues(horizontal = hpad - 4.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(if (style == RowStyle.RANK) 4.dp else 14.dp),
        ) {
            itemsIndexed(if (style == RowStyle.RANK) items.take(10) else items, key = { _, it -> style.name + it.key }) { i, it ->
                if (style != RowStyle.RANK && i >= items.size - 12) LaunchedEffect(items.size) { onIndex(i) }
                val fm = Modifier.onFocusChanged { f -> if (f.hasFocus) onFocus(it) }.then(if (first && i == 0) Modifier.autoFocus() else Modifier)
                when (style) {
                    RowStyle.LAND -> LandCard(it, rowH, fm) { onOpen(it) }
                    RowStyle.PORTRAIT -> ExpandCard(it, fm, posterH) { onOpen(it) }
                    RowStyle.RANK -> Row(verticalAlignment = Alignment.Bottom) {
                        androidx.compose.material3.Text(
                            text = "${i + 1}",
                            modifier = Modifier.offset(x = if (i == 9) 30.dp else 22.dp, y = 8.dp),
                            style = TextStyle(
                                fontFamily = AppFont, fontSize = (posterH.value * 0.78f).sp, fontWeight = FontWeight.Black,
                                color = tc(0xCCFFFFFF), drawStyle = Stroke(width = 5f),
                            ),
                            maxLines = 1,
                        )
                        PosterCard(it, fm, w = posterH * 0.68f, h = posterH, focusScale = 1.12f) { onOpen(it) }
                    }
                }
            }
        }
        }
    }
}

/** خلفية سينمائية: صورة تتبدل بتلاشٍ ناعم مع تقريب بطيء، وتدرجات تُبرز النص. */
@Composable
fun CinemaBackdrop(url: String) {
    Box(Modifier.fillMaxSize()) {
        androidx.compose.animation.Crossfade(targetState = url, modifier = Modifier.fillMaxSize(), animationSpec = tween(350), label = "cbg") { u ->
            Img(u, Modifier.fillMaxSize(), w = 1280, h = 720)
        }
        // تدرجات: جهة النص أغمق، وأسفل الشاشة يذوب في الأسود
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(tc(0xE6000000), tc(0x88000000), tc(0x11000000), tc(0x33000000)))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to tc(0x99000000), 0.28f to tc(0x00000000), 0.52f to C.bg.copy(alpha = 0.8f), 0.78f to C.bg.copy(alpha = 0.98f), 1f to C.bg)))
        ThemeState.palette.glow?.let { g ->
            Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(g.copy(alpha = 0.28f), Color.Transparent), center = Offset(0f, 0f), radius = 1100f)))
        }
    }
}

@Composable
private fun Pill(text: String) {
    Box(Modifier.clip(RoundedCornerShape(4.dp)).border(1.dp, tc(0x55FFFFFF), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 1.dp)) {
        BodyText(text, 13, tc(0xFFEFE8FF), bold = true, maxLines = 1)
    }
}

/** كتلة التفاصيل في البانر الكبير: شارات، عنوان بظل، معلومات، قصة، وأزرار. تتبدل بتلاشٍ وانزلاق. */
@Composable
fun CinemaHeroText(
    vm: AppViewModel, item: Item, details: Details?, imdb: String?, rank: Int, small: Boolean, ar: String?, showTonight: Boolean = false,
    firstAction: Modifier = Modifier,
) {
    val sH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val arabic = vm.lang == "ar"
    AnimatedContent(
        targetState = item,
        transitionSpec = { (fadeIn(tween(380)) + slideInVertically(tween(380)) { it / 12 }) togetherWith fadeOut(tween(160)) },
        label = "chero",
    ) { it0 ->
        val d = if (it0.key == item.key) details else null
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (small) 4.dp else 9.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                RText(t(if (it0.kind == Kind.SERIES) "series" else "movies"), 15, tc(0xFFB3B3B3), bold = true, maxLines = 1)
                if (rank > 0) Box(Modifier.clip(RoundedCornerShape(3.dp)).background(tc(0xFFE50914)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    RText(if (arabic) "الأعلى 10 · رقم $rank اليوم" else "TOP 10 · #$rank today", 13, Color.White, bold = true, maxLines = 1)
                }
                (if (it0.key == item.key) imdb else null)?.let { ImdbBadge(it) }
                    ?: (d?.rating?.takeIf { it.isNotBlank() && it != "0" } ?: it0.rating.takeIf { it.isNotBlank() && it != "0" })?.let { RText("★ $it", 16, tc(0xFFF5C518), bold = true, maxLines = 1) }
            }
            androidx.compose.material3.Text(
                text = ar ?: it0.name, maxLines = if (small) 1 else 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.62f),
                style = TextStyle(
                    fontFamily = AppFont, fontSize = if (small) 30.sp else 44.sp, fontWeight = FontWeight.Black, color = Color.White,
                    lineHeight = if (small) 36.sp else 52.sp, shadow = Shadow(Color.Black, Offset(0f, 6f), 22f),
                ),
            )
            if (!small) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    d?.year?.takeIf { it.isNotBlank() }?.let { Pill(it) }
                    d?.genre?.takeIf { it.isNotBlank() }?.split(",", "/")?.map { it.trim() }?.filter { it.isNotBlank() }?.take(3)?.forEach { Pill(it) }
                    d?.duration?.takeIf { it.isNotBlank() }?.let { Pill(it) }
                }
                val plot = d?.plot.orEmpty()
                if (plot.isNotBlank() && sH >= 500) BodyText(plot, 15, tc(0xFFE5DEF5), maxLines = 3, modifier = Modifier.fillMaxWidth(0.48f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Focusable(firstAction, RoundedCornerShape(6.dp), 1.08f, onClick = { if (it0.kind == Kind.MOVIE) vm.playMovie(it0) else vm.openDetail(it0) }) { f ->
                    Row(
                        Modifier.clip(RoundedCornerShape(6.dp))
                            .background(if (f) Color.White else tc(0xFFE6E6E6)).padding(horizontal = 26.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(24.dp))
                        RText(t("watch_now"), 17, Color.Black, bold = true, maxLines = 1)
                    }
                }
                Focusable(Modifier, RoundedCornerShape(6.dp), 1.08f, onClick = { vm.openDetail(it0) }) { f ->
                    Row(
                        Modifier.clip(RoundedCornerShape(6.dp)).background(if (f) tc(0xCC6D6D6E) else tc(0x996D6D6E)).padding(horizontal = 20.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Info, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        RText(t("details"), 16, Color.White, bold = true, maxLines = 1)
                    }
                }
                val inFav = vm.isIn("fav", it0)
                Focusable(Modifier, RoundedCornerShape(6.dp), 1.08f, onClick = { vm.toggle("fav", it0) }) { f ->
                    Row(
                        Modifier.clip(RoundedCornerShape(6.dp)).background(if (f) tc(0xCC6D6D6E) else tc(0x996D6D6E)).padding(horizontal = 18.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(if (inFav) Icons.Filled.Check else Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        RText(t("my_list"), 15, Color.White, bold = true, maxLines = 1)
                    }
                }
                if (showTonight) Focusable(Modifier, RoundedCornerShape(6.dp), 1.08f, onClick = { vm.showTonight = true }) { f ->
                    Row(
                        Modifier.clip(RoundedCornerShape(6.dp)).background(if (f) tc(0xCC6D6D6E) else tc(0x996D6D6E)).padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        RText("🎬", 15, Color.White)
                        RText(if (arabic) "الليلة" else "Tonight", 15, Color.White, bold = true, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** تمرير ناعم: العنصر المُركَّز يثبت عند الحافة الأمامية للصف بحركة سلسة. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun rememberPivotSpec(pad: Dp): androidx.compose.foundation.gestures.BringIntoViewSpec {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { pad.toPx() }
    return remember(px) {
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> =
                tween(durationMillis = 140, easing = androidx.compose.animation.core.FastOutSlowInEasing)
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val end = offset + size
                return if (offset >= px && end <= containerSize) 0f else offset - px
            }
        }
    }
}

/** اسم العمل على البوستر (اختياري من الإعدادات). */
object PosterTitles { var on by androidx.compose.runtime.mutableStateOf(true) }

/** شريط اسم مميز أسفل البوستر: تدرج عميق + خط تمييز بلون الثيم + عنوان بخط التطبيق، والتركيز يكبّره ويُظهر التقييم. */
@Composable
fun BoxScope.PosterTitleBand(item: Item, focused: Boolean, maxLines: Int = 2) {
    Column(
        Modifier.align(Alignment.BottomStart).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.96f))))
            .padding(start = 9.dp, end = 9.dp, top = 30.dp, bottom = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.width(if (focused) 34.dp else 22.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(C.accent))
        BodyText(item.name, if (focused) 13 else 12, Color.White, bold = true, maxLines = if (focused) 3 else maxLines)
        if (focused) item.rating.trim().takeIf { it.isNotBlank() && it != "0" && it != "0.0" }?.let { RText("★ $it", 11, tc(0xFFF5C518), bold = true, maxLines = 1) }
    }
}

/** بطاقة تتمدد عند التركيز: البوستر ينفتح جانبيًا لتظهر لوحة معلومات العمل، بدون أي قفزة بالحجم. */
@Composable
fun ExpandCard(item: Item, modifier: Modifier, h: Dp, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    var foc by remember { mutableStateOf(false) }
    val pw = h * 0.68f
    val w by androidx.compose.animation.core.animateDpAsState(if (foc) pw + h * 0.95f else pw, tween(210, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "xw")
    val prog = if (item.kind == Kind.MOVIE) LocalProgress.current(item.key) else null
    Focusable(modifier.width(w).height(h).onFocusChanged { foc = it.hasFocus }, shape, 1f, chrome = false, onClick = onClick) { f ->
        if (f && item.kind != Kind.LIVE) LaunchedEffect(item.key) { delay(350); Prefetch.fn?.invoke(item) }
        Row(Modifier.fillMaxSize().clip(shape).background(tc(0xFF181818)).border(if (f) 3.dp else 0.dp, Color.White, shape)) {
            Box(Modifier.width(pw).fillMaxHeight()) {
                Img(item.image, Modifier.fillMaxSize(), w = 300, h = 450)
                if (item.image.isBlank()) RText(item.name.take(1), 44, tc(0xFF555555), bold = true, modifier = Modifier.align(Alignment.Center))
                if (PosterTitles.on && !f) PosterTitleBand(item, false)
                if (prog != null && prog > 0.03f && prog < 0.92f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(tc(0x66000000))) {
                        Box(Modifier.fillMaxWidth(prog).fillMaxHeight().background(tc(0xFFE50914)))
                    }
                }
            }
            if (f) Column(Modifier.weight(1f).fillMaxHeight().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                BodyText(item.name, 15, Color.White, bold = true, maxLines = 4)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.rating.trim().takeIf { it.isNotBlank() && it != "0" && it != "0.0" }?.let { RText("★ $it", 15, tc(0xFFF5C518), bold = true, maxLines = 1) }
                    BodyText(t(if (item.kind == Kind.SERIES) "series" else "movies"), 12, tc(0xFFB3B3B3), maxLines = 1)
                    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White).padding(horizontal = 10.dp, vertical = 3.dp)) {
                        RText(t("watch_now"), 12, Color.Black, bold = true, maxLines = 1)
                    }
                }
            }
        }
    }
}
