package com.ayham.player.ui

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** إعدادات الكيبورد الخاص بالتطبيق (اختياري، يُفعَّل من الإعدادات). */
object Kbd {
    private var sp: android.content.SharedPreferences? = null
    var enabled by mutableStateOf(false)
    var abc by mutableStateOf(false)      // ترتيب أبجدي بدل ترتيب الكيبورد العادي
    var sound by mutableStateOf(true)
    var recent by mutableStateOf<List<String>>(emptyList())

    fun init(ctx: Context) {
        if (sp != null) return
        val p = ctx.getSharedPreferences("ayham_player", Context.MODE_PRIVATE)
        sp = p
        enabled = p.getBoolean("kbd_on", false)
        abc = p.getBoolean("kbd_abc", false)
        sound = p.getBoolean("kbd_snd", true)
        recent = (p.getString("kbd_recent", "") ?: "").split('\u0001').filter { it.isNotBlank() }
    }
    fun changeEnabled(v: Boolean) { enabled = v; sp?.edit()?.putBoolean("kbd_on", v)?.apply() }
    fun changeAbc(v: Boolean) { abc = v; sp?.edit()?.putBoolean("kbd_abc", v)?.apply() }
    fun changeSound(v: Boolean) { sound = v; sp?.edit()?.putBoolean("kbd_snd", v)?.apply() }
    fun remember(s: String) {
        val t = s.trim()
        if (t.length < 2) return
        recent = (listOf(t) + recent.filter { it != t }).take(8)
        sp?.edit()?.putString("kbd_recent", recent.joinToString("\u0001"))?.apply()
    }
}

private val EN_STD = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
private val EN_ABC = listOf("abcdefghi", "jklmnopqr", "stuvwxyz")
private val AR_STD = listOf("ضصثقفغعهخحجد", "شسيبلاتنمكط", "ئءؤرىةوزظذ")
private val AR_ABC = listOf("ابتثجحخدذر", "زسشصضطظعغف", "قكلمنهويةى")
private val AR_EXTRA = listOf("أ", "إ", "آ", "ؤ", "ئ", "ء", "لا")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyTile(
    modifier: Modifier,
    label: String? = null,
    icon: ImageVector? = null,
    accent: Boolean = false,
    soft: Boolean = false,
    sound: Int = 0,
    autoFocus: Boolean = false,
    onLong: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val target = when { pressed -> 0.88f; focused -> 1.12f; else -> 1f }
    val sc by animateFloatAsState(target, if (Perf.on) tween(60) else spring(dampingRatio = 0.6f, stiffness = 900f), label = "ks")
    val fr = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { kotlinx.coroutines.delay(90); runCatching { fr.requestFocus() } }
    val shape = RoundedCornerShape(11.dp)
    val bg = when {
        focused && accent -> Brush.verticalGradient(listOf(tc(0xFFC084FC), tc(0xFF8B5CF6)))
        accent -> Brush.verticalGradient(listOf(tc(0xFF8B5CF6), tc(0xFF6D28D9)))
        focused -> Brush.verticalGradient(listOf(tc(0xFF4A3A78), tc(0xFF3A2C63)))
        soft -> Brush.verticalGradient(listOf(tc(0xFF1B1430), tc(0xFF15102A)))
        else -> Brush.verticalGradient(listOf(tc(0xFF2A2046), tc(0xFF221A3B)))
    }
    Box(
        modifier
            .heightIn(min = 26.dp)
            .graphicsLayer { scaleX = sc; scaleY = sc }
            .clip(shape)
            .background(bg)
            .border(if (focused) 2.dp else 0.8.dp, if (focused) C.accent else tc(0x22FFFFFF), shape)
            .focusRequester(fr)
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                interactionSource = src, indication = null,
                onLongClick = onLong?.let { f -> { UiSound.key(2); f() } },
                onClick = { UiSound.key(sound); onClick() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.padding(6.dp))
        else if (label != null) RText(label, if (label.length > 2) 13 else 18, Color.White, bold = true, maxLines = 1)
    }
}

/** لوحة مفاتيح خاصة بالتطبيق: مصمّمة للريموت واللمس، بصوت نقرة ناعم. */
@Composable
fun AyhamKeyboard(
    initial: String, label: String, password: Boolean, search: Boolean,
    onChange: (String) -> Unit, onDone: () -> Unit, onClose: () -> Unit,
) {
    val lang = LocalLang.current
    var text by remember { mutableStateOf(initial) }
    var ar by remember { mutableStateOf(lang == "ar") }
    var symbols by remember { mutableStateOf(false) }
    var shift by remember { mutableStateOf(false) }
    val compact = isCompact()
    val sHdp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val keyH = (sHdp * 0.064f).coerceIn(30f, 46f).dp

    fun put(s: String) { text += s; onChange(text); if (shift) shift = false }
    fun del() { if (text.isNotEmpty()) { text = text.dropLast(1); onChange(text) } }
    fun delWord() {
        val t = text.trimEnd()
        text = if (t.contains(' ')) t.substringBeforeLast(' ') + " " else ""
        onChange(text)
    }
    fun finish() { Kbd.remember(text); onDone(); onClose() }

    val ar0 = lang == "ar"
    val keys = when { symbols -> "1234567890@#_&-+()/*\":;!?%=.,~"; ar -> "ابتثجحخدذرزسشصضطظعغفقكلمنهويىءةؤئأإآ0123456789"; else -> "abcdefghijklmnopqrstuvwxyz0123456789" }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(tc(0xCC000000)), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalLayoutDirection provides (if (ar0) LayoutDirection.Rtl else LayoutDirection.Ltr)) {
                Column(
                    Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(12.dp)
                        .clip(RoundedCornerShape(20.dp)).feedGlass(RoundedCornerShape(20.dp), false).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val shape = RoundedCornerShape(14.dp)
                    Box(Modifier.fillMaxWidth().height(46.dp).clip(shape).background(tc(0x33000000)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) RText(label, 17, C.textDim, maxLines = 1)
                        else RText((if (password) "\u2022".repeat(text.length) else text) + "\u258F", 20, Color.White, bold = true, maxLines = 1)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KbKey("\u2715", Modifier.weight(1f)) { text = ""; onChange("") }
                        KbKey("\u232B", Modifier.weight(1f)) { del() }
                        KbKey(if (ar0) "\u0645\u0633\u0627\u0641\u0629" else "space", Modifier.weight(1.6f)) { put(" ") }
                        KbKey(if (symbols) "ABC" else "123", Modifier.weight(1f)) { symbols = !symbols }
                        KbKey(if (ar) "EN" else "\u0639", Modifier.weight(1f)) { ar = !ar; symbols = false }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides (if (ar && !symbols) LayoutDirection.Rtl else LayoutDirection.Ltr)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            keys.chunked(6).forEachIndexed { ri, row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    row.forEachIndexed { ci, c -> KbKey(c.toString(), Modifier.weight(1f), first = ri == 0 && ci == 0, flat = true) { put(c.toString()) } }
                                    repeat(6 - row.length) { Box(Modifier.weight(1f)) }
                                }
                            }
                            if (!ar && !symbols) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                KbKey("@", Modifier.weight(1f), flat = true) { put("@") }
                                KbKey(".", Modifier.weight(1f), flat = true) { put(".") }
                                KbKey("_", Modifier.weight(1f), flat = true) { put("_") }
                                KbKey("-", Modifier.weight(1f), flat = true) { put("-") }
                                KbKey(".com", Modifier.weight(2f), flat = true) { put(".com") }
                            }
                        }
                    }
                    val sugg = remember(text, Kbd.recent) {
                        Kbd.recent.filter { text.isBlank() || (it.startsWith(text, true) && !it.equals(text, true)) }.take(3)
                    }
                    if (!password) sugg.forEach { s2 ->
                        Focusable(Modifier.fillMaxWidth(), RoundedCornerShape(10.dp), 1.02f, chrome = false, onClick = { text = s2; onChange(s2) }) { f ->
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (f) Color.White.copy(alpha = 0.16f) else Color.Transparent).padding(horizontal = 10.dp, vertical = 7.dp)) {
                                BodyText(s2, 14, if (f) Color.White else Color(0xFFD0D0D0), bold = f, maxLines = 1)
                            }
                        }
                    }
                    KbKey(if (search) (if (ar0) "\u0628\u062D\u062B" else "Search") else (if (ar0) "\u062A\u0645" else "Done"), Modifier.fillMaxWidth(), accent = true) { finish() }
                }
            }
        }
    }
}

@Composable
private fun KbKey(label: String, modifier: Modifier, first: Boolean = false, flat: Boolean = false, accent: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Focusable(if (first) modifier.autoFocus() else modifier, shape, 1.08f, chrome = false, onClick = { UiSound.key(0); onClick() }) { f ->
        Box(
            Modifier.fillMaxWidth().height(if (flat) 40.dp else 38.dp).clip(shape)
                .background(if (f) Color.White else if (accent) C.accent else if (flat) Color.Transparent else Color.White.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) { RText(label, if (label.length > 2) 13 else 18, if (f || accent) Color.Black else Color.White, bold = true, maxLines = 1) }
    }
}

/** حقل يفتح كيبورد التطبيق عند الضغط (يُستخدم بدل حقل النظام لمّا يكون الكيبورد الخاص مفعّلًا). */
@Composable
fun KbdField(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier,
    password: Boolean, icon: ImageVector?, search: Boolean, onDone: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Focusable(modifier.fillMaxWidth(), shape, 1.02f, onClick = { open = true }) { f ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
                .background(if (f) tc(0x33000000) else tc(0x11000000))
                .border(if (f) 2.dp else 1.dp, if (f) C.primary else tc(0x44FFFFFF), shape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) Icon(icon, null, tint = C.primaryLight, modifier = Modifier.height(24.dp))
            if (value.isBlank()) RText(label, 16, C.textDim, maxLines = 1, modifier = Modifier.weight(1f))
            else RText(if (password) "•".repeat(value.length) else value, 18, C.text, maxLines = 1, modifier = Modifier.weight(1f))
        }
    }
    if (open) AyhamKeyboard(value, label, password, search, onChange, onDone) { open = false }
}
