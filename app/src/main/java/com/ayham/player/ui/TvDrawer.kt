package com.ayham.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ayham.player.AppViewModel
import kotlinx.coroutines.delay

private class DrawerEntry(val tab: Int, val key: String, val icon: ImageVector)

private val mainEntries = listOf(
    DrawerEntry(0, "home", Icons.Filled.Home),
    DrawerEntry(2, "movies", Icons.Filled.Movie),
    DrawerEntry(3, "series", Icons.Filled.Tv),
    DrawerEntry(1, "live", Icons.Filled.LiveTv),
    DrawerEntry(10, "radio", Icons.Filled.Radio),
    DrawerEntry(5, "nav_fav", Icons.Filled.Favorite),
    DrawerEntry(4, "search", Icons.Filled.Search),
)
private val moreEntries = listOf(
    DrawerEntry(7, "side_continue", Icons.Filled.PlayCircle),
    DrawerEntry(8, "side_history", Icons.Filled.History),
    DrawerEntry(9, "side_subs", Icons.Filled.Subtitles),
    DrawerEntry(6, "settings", Icons.Filled.Settings),
)

/** قائمة جانبية زجاجية داكنة بنمط التطبيقات الحديثة: ملف شخصي + تنقل + المزيد. */
@Composable
fun SideDrawer(vm: AppViewModel, onClose: () -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val selReq = remember { FocusRequester() }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true; delay(80); runCatching { selReq.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))) {
        AnimatedVisibility(
            visible = shown,
            enter = slideInHorizontally(tween(220)) { if (rtl) it else -it },
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            val shape = RoundedCornerShape(28.dp)
            Column(
                Modifier.padding(16.dp).width(300.dp).fillMaxHeight().clip(shape)
                    .background(Brush.verticalGradient(listOf(C.bg2.copy(alpha = 0.97f), C.bg.copy(alpha = 0.97f))))
                    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.3f), Color.White.copy(alpha = 0.05f))), shape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RText("Ayham Player", 20, C.primaryLight, bold = true, maxLines = 1, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                Focusable(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), 1.02f, chrome = false, onClick = { vm.openSwitch(); onClose() }) { f ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).feedGlass(RoundedCornerShape(16.dp), f).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProfileAvatar(vm, 40.dp)
                        Column {
                            RText(vm.profileName.ifBlank { "Ayham" }, 15, Color.White, bold = true, maxLines = 1)
                            RText(if (vm.lang == "ar") "تبديل الملف" else "Switch profile", 11, tc(0xFFB0B0B0), maxLines = 1)
                        }
                    }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(mainEntries.filter { it.tab != 10 || vm.radioOn }, key = { "m" + it.tab }) { e -> DrawerRow(vm, e, selReq, onClose) }
                    item(key = "more") {
                        RText(if (vm.lang == "ar") "المزيد" else "More", 13, tc(0xFF9A9A9A), bold = true, maxLines = 1, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp))
                    }
                    items(moreEntries, key = { "x" + it.tab }) { e -> DrawerRow(vm, e, selReq, onClose) }
                }
            }
        }
    }
}

@Composable
private fun DrawerRow(vm: AppViewModel, e: DrawerEntry, selReq: FocusRequester, onClose: () -> Unit) {
    val sel = vm.tab == e.tab
    val shape = RoundedCornerShape(14.dp)
    Focusable(Modifier.fillMaxWidth().then(if (sel) Modifier.focusRequester(selReq) else Modifier), shape, 1.02f, chrome = false, onClick = { vm.selectTab(e.tab); onClose() }) { f ->
        val on = f || sel
        Row(
            Modifier.fillMaxWidth().height(46.dp).clip(shape).background(if (f) Color.White else if (sel) Color.White.copy(alpha = 0.16f) else Color.Transparent).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(e.icon, null, tint = if (f) Color.Black else Color.White, modifier = Modifier.size(22.dp))
            RText(t(e.key), 16, if (f) Color.Black else Color.White, bold = on, maxLines = 1)
        }
    }
}
