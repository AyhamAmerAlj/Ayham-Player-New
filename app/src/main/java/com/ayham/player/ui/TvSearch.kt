package com.ayham.player.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ayham.player.AppViewModel
import com.ayham.player.data.Item
import com.ayham.player.data.Kind
import com.ayham.player.data.LiveSource
import kotlinx.coroutines.delay

private const val AR_KEYS = "ابتثجحخدذرزسشصضطظعغفقكلمنهويىءةؤئأإآ"
private const val EN_KEYS = "abcdefghijklmnopqrstuvwxyz0123456789"

/** بحث التلفاز: لوحة مفاتيح مدمجة بجانب + شبكة نتائج أفقية (3 أعمدة) + اقتراحات، بدون فتح نافذة كيبورد. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvSearch(vm: AppViewModel) {
    val ar = vm.lang == "ar"
    var q by rememberSaveable { mutableStateOf("") }
    var arKb by rememberSaveable { mutableStateOf(ar) }
    var res by remember { mutableStateOf<List<Item>>(emptyList()) }
    var recentQ by remember { mutableStateOf(vm.store.recentQueries()) }
    LaunchedEffect(q) {
        if (q.trim().length < 2) { res = emptyList(); return@LaunchedEffect }
        delay(200)
        val r = vm.search(q)
        res = r.second + r.third + r.first
    }
    LaunchedEffect(q) {
        delay(1200)
        if (q.trim().length >= 2) { vm.store.addQuery(q); recentQ = vm.store.recentQueries() }
    }
    val searching = q.trim().length >= 2
    val idle = remember(vm.history) {
        vm.history.groupingBy { it.key }.eachCount().entries.sortedByDescending { it.value }.take(24)
            .mapNotNull { e -> vm.history.firstOrNull { it.key == e.key } }
    }
    val shown = if (searching) res else idle.ifEmpty { vm.recent }
    val live = res.filter { it.kind == Kind.LIVE }
    val open: (Item) -> Unit = { it -> if (q.trim().length >= 2) vm.store.addQuery(q); if (it.kind == Kind.LIVE) vm.playLive(it, LiveSource(favs = live)) else vm.openDetail(it) }
    val sW = LocalConfiguration.current.screenWidthDp
    val keyW = 290
    val cardW = ((sW - keyW - 36 * 2 - 28 - 14 * 2) / 3f).coerceAtLeast(120f).dp
    val vspec = rememberVerticalPivot(0.32f)
    val sugg: List<String> = if (searching) res.map { it.name }.distinct().take(5) else recentQ.take(8)

    CompositionLocalProvider(LocalLayoutDirection provides (if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 36.dp).padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            // ---- لوحة المفاتيح ----
            Column(Modifier.width(keyW.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val shape = RoundedCornerShape(14.dp)
                Box(Modifier.fillMaxWidth().height(44.dp).clip(shape).feedGlass(shape, false).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                    if (q.isEmpty()) RText(if (ar) "اكتب للبحث…" else "Type to search…", 17, C.textDim, maxLines = 1)
                    else RText(q + "▏", 20, Color.White, bold = true, maxLines = 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Key("✕", Modifier.weight(1f)) { q = "" }
                    Key("⌫", Modifier.weight(1f)) { if (q.isNotEmpty()) q = q.dropLast(1) }
                    Key(if (ar) "مسافة" else "space", Modifier.weight(1.6f)) { if (q.isNotEmpty() && !q.endsWith(" ")) q += " " }
                    Key(if (arKb) "EN" else "ع", Modifier.weight(1f)) { arKb = !arKb }
                }
                val keys = if (arKb) AR_KEYS else EN_KEYS
                // الأحرف الإنجليزية دائمًا من اليسار لليمين (a b c ...) والعربية من اليمين لليسار
                CompositionLocalProvider(LocalLayoutDirection provides (if (arKb) LayoutDirection.Rtl else LayoutDirection.Ltr)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        keys.chunked(6).forEachIndexed { ri, row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                row.forEachIndexed { ci, c -> Key(c.toString(), Modifier.weight(1f), first = ri == 0 && ci == 0, flat = true) { q += c } }
                                repeat(6 - row.length) { Box(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!searching && recentQ.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        RText(if (ar) "عمليات البحث السابقة" else "Recent searches", 12, C.textDim, bold = true, maxLines = 1)
                        Focusable(Modifier, RoundedCornerShape(8.dp), 1.05f, chrome = false, onClick = { vm.store.clearQueries(); recentQ = emptyList() }) { f ->
                            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(if (f) Color.White else Color.Transparent).padding(horizontal = 6.dp, vertical = 1.dp)) {
                                RText(if (ar) "مسح" else "Clear", 12, if (f) Color.Black else Color(0xFFFF8A8A), bold = true, maxLines = 1)
                            }
                        }
                    }
                    sugg.forEach { s ->
                        Focusable(Modifier.fillMaxWidth(), RoundedCornerShape(10.dp), 1.02f, chrome = false, onClick = { q = s }) { f ->
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (f) Color.White.copy(alpha = 0.16f) else Color.Transparent).padding(horizontal = 10.dp, vertical = 7.dp)) {
                                BodyText(s, 14, if (f) Color.White else Color(0xFFD0D0D0), bold = f, maxLines = 1)
                            }
                        }
                    }
                }
            }
            // ---- النتائج ----
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    RText(if (searching) (if (ar) "نتائج البحث" else "Search results") else (if (ar) "ابحث عن أفلام ومسلسلات" else "Search movies & series"), 24, C.text, bold = true, maxLines = 1)
                    if (shown.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 2.dp)) {
                        RText(shown.size.toString(), 13, C.text, bold = true)
                    }
                }
                if (searching && shown.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { RText(t("no_results"), 22, C.textDim) }
                } else CompositionLocalProvider(LocalBringIntoViewSpec provides vspec) {
                    LazyVerticalGrid(
                        GridCells.Fixed(3), Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 60.dp, top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(shown, key = { it.key }) { it -> LandCard(vm, it, cardW, false) { open(it) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Key(label: String, modifier: Modifier, first: Boolean = false, flat: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Focusable((if (first) modifier.autoFocus() else modifier), shape, 1.08f, chrome = false, onClick = onClick) { f ->
        Box(Modifier.fillMaxWidth().height(if (flat) 38.dp else 36.dp).clip(shape).background(if (f) Color.White else if (flat) Color.Transparent else Color.White.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
            RText(label, if (label.length > 2) 12 else 17, if (f) Color.Black else Color.White, bold = true, maxLines = 1)
        }
    }
}
