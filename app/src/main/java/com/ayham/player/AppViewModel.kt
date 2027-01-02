package com.ayham.player

import com.ayham.player.data.TmdbTitle
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.ayham.player.data.Account
import com.ayham.player.data.AccountInfo
import com.ayham.player.data.CatalogDb
import com.ayham.player.data.LiveSource
import com.ayham.player.data.Category
import com.ayham.player.data.Details
import com.ayham.player.data.SeriesInfo
import com.ayham.player.data.Episode
import com.ayham.player.data.EpgEntry
import com.ayham.player.data.SavedSub
import kotlinx.coroutines.sync.withPermit
import com.ayham.player.data.Item
import com.ayham.player.data.Kind
import com.ayham.player.data.PlayRequest
import com.ayham.player.data.QueueEntry
import com.ayham.player.data.Store
import com.ayham.player.data.XtreamApi
import com.ayham.player.ui.Strings
import com.ayham.player.ui.normalizeForSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Phase { SPLASH, LOGIN, LOADING, READY }

enum class LoadState { IDLE, LOADING, DONE, FAILED }

sealed interface Screen {
    data class Detail(val item: Item) : Screen
    data class Player(val req: PlayRequest) : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    init { com.ayham.player.ui.UiSound.pack = store.uiSoundPack; com.ayham.player.ui.UiSound.enabled = store.uiSounds; com.ayham.player.ui.UiSound.init(app) }
    var uiSounds by mutableStateOf(store.uiSounds)
        private set
    var clockWeather by mutableStateOf(store.clockWeather)
        private set
    var clockRegion by mutableStateOf(store.clockRegion)
        private set
    var clockCity by mutableStateOf(store.clockCity)
        private set
    fun changeClockWeather(v: Boolean) { clockWeather = v; store.clockWeather = v }
    fun changeClockRegion(v: Boolean) { clockRegion = v; store.clockRegion = v }
    fun changeClockCity(v: Int) { clockCity = v; store.clockCity = v }
    var uiSoundPack by mutableStateOf(store.uiSoundPack)
        private set
    fun changeUiSoundPack(v: Int) { uiSoundPack = v; store.uiSoundPack = v; com.ayham.player.ui.UiSound.pack = v; com.ayham.player.ui.UiSound.click() }
    fun changeUiSounds(v: Boolean) { uiSounds = v; store.uiSounds = v; com.ayham.player.ui.UiSound.enabled = v; if (v) com.ayham.player.ui.UiSound.click() }
    private val db = CatalogDb(app)

    // ---- مزامنة بيانات المشاهدة بين الأجهزة ----
    val sync = com.ayham.player.data.SyncEngine(store) { lists -> applyRemoteLists(lists) }
    private var syncJob: kotlinx.coroutines.Job? = null
    private fun applyRemoteLists(m: Map<String, List<Item>>) {
        viewModelScope.launch(Dispatchers.Main) {
            m["fav"]?.let { favorites = it }
            m["later"]?.let { later = it }
            m["watched"]?.let { watched = it }
            m["recent"]?.let { recent = it }
            m["history"]?.let { history = it }
        }
    }
    /** نرفع التغييرات بعد 15 ثانية من آخر تعديل (حتى ما نرسل مع كل حفظ تقدم). */
    private fun markDirty() {
        if (!sync.available) return
        syncJob?.cancel()
        syncJob = viewModelScope.launch { delay(15_000); sync.run() }
    }
    // ---- ما الجديد؟ ----
    var newsList by mutableStateOf<List<com.ayham.player.data.NewsEntry>>(emptyList())
        private set
    var newsShow by mutableStateOf<List<com.ayham.player.data.NewsEntry>?>(null)
        private set
    private fun curBuild() = com.ayham.player.data.Updater.currentBuild(getApplication())
    /** auto=true: يعرض أحدث تحديث منشور لم يره المستخدم بعد (مرة واحدة). */
    suspend fun loadNews(auto: Boolean) {
        val r = withContext(Dispatchers.IO) { com.ayham.player.data.NewsApi.fetch() } ?: return
        newsList = r
        if (auto) {
            val seen = store.newsSeen()
            val c = r.firstOrNull { it.id !in seen && (it.build == 0 || it.build <= curBuild()) }
            if (c != null && newsShow == null) newsShow = listOf(c)
        }
    }
    fun openNewsAll() {
        val l = newsList.filter { it.build == 0 || it.build <= curBuild() }
        if (l.isNotEmpty()) newsShow = l
    }
    fun dismissNews() {
        newsShow?.forEach { store.markNewsSeen(it.id) }
        newsShow = null
    }

    /** أفلام/مسلسلات الرعب من تصنيفات قائمتك فعلًا (لموسم الهالوين). */
    suspend fun horror(kind: Kind, n: Int = 24): List<Item> = withContext(Dispatchers.IO) {
        val keys = listOf("horror", "رعب", "scary", "هالوين", "halloween")
        val cats = runCatching { db.categories(kind) }.getOrDefault(emptyList())
            .filter { c -> val nn = com.ayham.player.ui.normalizeForSearch(c.name); keys.any { nn.contains(it) } }
            .take(4).map { it.id }
        runCatching { db.topInCats(kind, cats, n) }.getOrDefault(emptyList())
    }

    suspend fun syncOnce() { sync.run() }
    fun flushSync() { if (sync.available) { syncJob?.cancel(); viewModelScope.launch { sync.run() } } }

    var lang by mutableStateOf(store.lang)
        private set
    var liveFormat by mutableStateOf(store.liveFormat)
        private set
    var maxRes by mutableStateOf(store.maxRes)
        private set
    var liveLayout by mutableStateOf(store.liveLayout)
    var matchCard by mutableStateOf(store.matchCard)
        private set
    fun changeMatchCard(v: Boolean) { matchCard = v; store.matchCard = v }
    var vodLayout by mutableStateOf(store.vodLayout)
        private set

    // ---- المشغّل المصغّر للقنوات ----
    var livePlayer: ExoPlayer? = null
        private set
    // حفظ موضع قائمة القنوات للتلفاز: القسم المختار وآخر قناة عليها التركيز (للرجوع إليها بعد المشاهدة)
    var liveSel by mutableStateOf("all")
    var liveFocusKey: String? = null
    var miniItem by mutableStateOf<Item?>(null)
        private set
    var miniSource: LiveSource = LiveSource()

    var phase by mutableStateOf(Phase.SPLASH)
        private set
    var loadStep by mutableIntStateOf(0)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var savedAccount by mutableStateOf(store.loadAccount())
        private set

    var api: XtreamApi? = null
        private set
    var accountInfo by mutableStateOf(AccountInfo())
        private set

    /** يتغير كل ما تغيّرت بيانات القائمة، فتعيد الشاشات قراءة ما تعرضه فقط. */
    var dataVersion by mutableIntStateOf(0)
        private set
    val categories = mutableStateMapOf<Kind, List<Category>>()
    val counts = mutableStateMapOf<Kind, Int>()

    var tab by mutableIntStateOf(0)
    val stack = mutableStateListOf<Screen>()

    var favorites by mutableStateOf(store.loadList("fav"))
        private set
    var later by mutableStateOf(store.loadList("later"))
        private set
    var watched by mutableStateOf(store.loadList("watched"))
        private set
    var recent by mutableStateOf(store.loadList("recent"))
        private set
    var history by mutableStateOf(store.loadList("history"))
        private set

    /** سجل المشاهدة الأخيرة (قنوات وأفلام ومسلسلات) ويُفصل حسب النوع. */
    fun historyOf(kind: Kind): List<Item> = history.filter { it.kind == kind }
    fun recordHistory(item: Item) {
        if (history.firstOrNull()?.key == item.key) return
        setList("history", (listOf(item) + history.filter { it.key != item.key }).take(80))
    }
    /** تسجيل قناة (من تبديل القنوات داخل المشغّل). */
    fun noteLive(key: String) {
        val id = key.removePrefix("LIVE:")
        viewModelScope.launch {
            val it = withContext(Dispatchers.IO) { db.byId(Kind.LIVE, id) }
            if (it != null) recordHistory(it)
        }
        store.lastLiveId = id
    }
    fun isFavKey(key: String) = favorites.any { it.key == key }
    fun toggleFavLive(key: String) {
        val id = key.removePrefix("LIVE:")
        viewModelScope.launch {
            val it = withContext(Dispatchers.IO) { db.byId(Kind.LIVE, id) }
            if (it != null) toggle("fav", it)
        }
    }
    fun clearHistory() {
        setList("history", emptyList())
        setList("recent", emptyList())
        setList("watched", emptyList())
        store.clearProgress()
    }

    // ---- ترجمات محفوظة ----
    fun savedSubs(key: String) = store.savedSubs(key)
    fun prefSub(key: String) = store.prefSub(key)
    fun setPrefSub(key: String, uri: String?) = store.setPrefSub(key, uri)
    fun addSub(key: String, label: String, uri: String) {
        val cur = store.savedSubs(key).filter { it.uri != uri }
        store.saveSubs(key, cur + SavedSub(label, uri))
        store.setPrefSub(key, uri)
    }
    fun clearSubs(key: String) {
        store.savedSubs(key).forEach { s ->
            if (s.uri.startsWith("file:")) runCatching { java.io.File(android.net.Uri.parse(s.uri).path.orEmpty()).delete() }
        }
        store.saveSubs(key, emptyList())
        store.setPrefSub(key, null)
    }
    // ---- شاشة التوقف السينمائية ----
    var saverMin by mutableStateOf(store.saverMin)
    fun changeSaverMin(v: Int) { saverMin = v; store.saverMin = v }
    var saverOn by mutableStateOf(false)
    var snowOn by mutableStateOf(store.snowOn)
    var livePreview by mutableStateOf(store.livePreview)
    fun toggleLivePreview() { livePreview = !livePreview; store.livePreview = livePreview }
    var posterTitles by mutableStateOf(store.posterTitles.also { com.ayham.player.ui.PosterTitles.on = it })
    fun togglePosterTitles() { posterTitles = !posterTitles; store.posterTitles = posterTitles; com.ayham.player.ui.PosterTitles.on = posterTitles }
    var autoSubSync by mutableStateOf(store.autoSubSync)
    fun toggleAutoSubSync() { autoSubSync = !autoSubSync; store.autoSubSync = autoSubSync }
    fun toggleSnow() { snowOn = !snowOn; store.snowOn = snowOn }

    /** أعمال بأجواء الكرسمس: بحث بكلمات مفتاحية في الأفلام والمسلسلات، الأعلى تقييمًا أولًا. */
    suspend fun xmasItems(): List<Item> {
        val words = listOf("christmas", "xmas", "santa", "noel", "grinch", "home alone", "polar express", "الكريسماس", "الكرسمس", "عيد الميلاد")
        val all = ArrayList<Item>()
        for (w in words) for (k in listOf(Kind.MOVIE, Kind.SERIES)) all += runCatching { searchKind(k, w, 20) }.getOrDefault(emptyList())
        return all.distinctBy { it.key }.filter { it.image.isNotBlank() }
            .sortedByDescending { it.rating.toFloatOrNull() ?: 0f }.take(30)
    }
    @Volatile var lastActive = android.os.SystemClock.uptimeMillis()
    /** أي لمسة أو ضغطة زر: تصفّر عدّاد الخمول، وتُرجع true لو كانت شاشة التوقف ظاهرة (فتُغلق وتُبلع الضغطة). */
    fun userActive(): Boolean {
        lastActive = android.os.SystemClock.uptimeMillis()
        if (saverOn) { saverOn = false; return true }
        return false
    }
    suspend fun saverItems(): List<Item> = withContext(Dispatchers.IO) {
        (db.top(Kind.MOVIE, 60) + db.top(Kind.SERIES, 40)).filter { it.image.isNotBlank() }.shuffled().take(14)
    }

    var resumeLive by mutableStateOf(store.resumeLive)
    fun changeResumeLive(v: Boolean) { resumeLive = v; store.resumeLive = v }
    private var resumeTried = false
    var resumeAsked = false
    /** تشغيل آخر قناة مباشرة تلقائياً عند فتح التطبيق (اختياري من الإعدادات). */
    fun maybeResumeLive() {
        if (resumeTried) return
        resumeTried = true
        if (!store.resumeLive || stack.isNotEmpty()) return
        val id = store.lastLiveId
        if (id.isBlank()) return
        viewModelScope.launch {
            val it = withContext(Dispatchers.IO) { db.byId(Kind.LIVE, id) } ?: return@launch
            if (stack.isEmpty()) playLive(it, LiveSource())
        }
    }

    // ---- تسريع فتح الأفلام والمسلسلات: تحميل مسبق للتفاصيل والخلفية والتقييمات عند الوقوف على البوستر ----
    private val prefetched = HashSet<String>()
    fun cachedDetails(item: Item): Details? = if (item.kind == Kind.SERIES) seriesCache[item.key]?.details else detailsCache[item.key]
    fun cachedSeries(item: Item): SeriesInfo? = seriesCache[item.key]
    fun prefetch(item: Item) {
        if (item.kind == Kind.LIVE || !prefetched.add(item.key)) return
        viewModelScope.launch(Dispatchers.IO) {
            val d = runCatching { if (item.kind == Kind.SERIES) seriesInfo(item).details else movieDetails(item) }.getOrNull() ?: return@launch
            if (d.backdrop.isNotBlank()) {
                val app = getApplication<Application>()
                coil.Coil.imageLoader(app).enqueue(coil.request.ImageRequest.Builder(app).data(d.backdrop).size(1280, 720).build())
            }
            runCatching { ratingsOf(item, d.year) }
        }
    }
    init { com.ayham.player.ui.Prefetch.fn = { prefetch(it) } }

    // ---- الراديو (اختياري): أقسام الراديو داخل بث القنوات في اشتراكك ----
    var radioOn by mutableStateOf(store.radioOn)
    fun changeRadio(v: Boolean) { radioOn = v; store.radioOn = v; if (!v && tab == 10) selectTab(0) }
    private val radioRe = Regex("radio|راديو|رادیو|إذاع|اذاع|\\bfm\\b|اف ام|إف إم", RegexOption.IGNORE_CASE)
    /** بحث داخل محطات الراديو فقط. */
    suspend fun searchRadio(q: String): List<Item> {
        val ids = radioCats().map { it.id }.toSet()
        return searchKind(Kind.LIVE, q, 400).filter { it.categoryId in ids }
    }
    fun radioCats(): List<Category> = categories[Kind.LIVE].orEmpty().filter { radioRe.containsMatchIn(it.name) }

    var ambient by mutableStateOf(store.ambient && !com.ayham.player.ui.Perf.on)
    fun changeAmbient(v: Boolean) { ambient = v; store.ambient = v }
    var curtain by mutableStateOf(store.curtain && !com.ayham.player.ui.Perf.on)
    fun changeCurtain(v: Boolean) { curtain = v; store.curtain = v }
    var pauseScreen by mutableStateOf(store.pauseScreen)
    fun changePauseScreen(v: Boolean) { pauseScreen = v; store.pauseScreen = v }

    var liveShift by mutableStateOf(store.liveShift)
    fun changeLiveShift(v: Boolean) { liveShift = v; store.liveShift = v }
    var subStyle by mutableIntStateOf(store.subStyle)
    fun changeSubStyle(v: Int) { subStyle = v; store.subStyle = v }
    var subSize by mutableIntStateOf(store.subSize)
    fun changeSubSize(v: Int) { subSize = v; store.subSize = v }
    var subPos by mutableIntStateOf(store.subPos)
    fun changeSubPos(v: Int) { subPos = v; store.subPos = v }

    // ---- دليل البرامج ----
    private val epgCache = HashMap<String, Pair<Long, List<EpgEntry>>>()
    private val epgSem = kotlinx.coroutines.sync.Semaphore(3)
    /** البرامج القادمة للقناة (تبدأ بالحالي). كاش 10 دقائق. */
    suspend fun epg(streamId: String, full: Boolean = false): List<EpgEntry> {
        val k = (if (full) "F" else "S") + streamId
        val nowMs = System.currentTimeMillis()
        synchronized(epgCache) { epgCache[k] }?.let { if (nowMs - it.first < 600_000) return it.second }
        val a = api ?: return emptyList()
        val list = epgSem.withPermit {
            runCatching { a.epg(streamId, full) }.getOrDefault(emptyList())
        }
        val nowS = nowMs / 1000
        val upcoming = list.filter { it.end > nowS }
        synchronized(epgCache) { epgCache[k] = nowMs to upcoming }
        return upcoming
    }

    fun tr(key: String) = Strings.get(lang, key)

    // ---------------- بدء التشغيل ----------------
    /** عند التشغيل التلقائي ببيانات محفوظة نبقي الافتتاحية حتى تفتح الرئيسية مباشرة بدون شاشة تحميل وسيطة. */
    var bootSplash by mutableStateOf(false)
        private set

    fun start() {
        if (phase != Phase.SPLASH) return
        autoEnterProfile()
        viewModelScope.launch {
            val acc0 = savedAccount
            if (acc0 != null) {
                val key = XtreamApi.normalizeServer(acc0.server) + "|" + acc0.user
                bootSplash = withContext(Dispatchers.IO) { db.meta("acc") == key && Kind.values().any { db.count(it) > 0 } }
            }
            delay(1800)
            val acc = savedAccount
            if (acc == null) phase = Phase.LOGIN else connect(acc.server, acc.user, acc.pass)
        }
    }

    /** السيرفرات الافتراضية (مفصولة بفاصلة) لوضع «اسم مستخدم وكلمة مرور فقط». */
    private val builtInHosts: List<String> = com.ayham.player.BuildConfig.DEFAULT_HOST.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
    /** المرشحون للدخول بالاسم والرمز: سيرفرات سبق استخدامها على الجهاز ثم الافتراضية المدمجة. */
    fun candidateHosts(): List<String> = (store.knownHosts() + builtInHosts).map { XtreamApi.normalizeServer(it) }.filter { it.isNotEmpty() }.distinct()

    /** الدخول بدون هوست: نجرّب السيرفرات الافتراضية بالترتيب ونكمل مع أول سيرفر يقبل البيانات. */
    fun connectSimple(user: String, pass: String) {
        if (phase == Phase.LOADING) return
        if (user.isBlank() || pass.isBlank()) { error = tr("fill_all"); phase = Phase.LOGIN; return }
        val hosts = candidateHosts()
        if (hosts.isEmpty()) { error = if (lang == "ar") "لا يوجد سيرفر محفوظ بعد: سجّل مرة واحدة بالهوست، وبعدها يكفيك الاسم والرمز" else "No saved server yet: sign in once with the host, then username and password are enough"; return }
        error = null
        phase = Phase.LOADING
        viewModelScope.launch {
            var found: String? = null
            var wrongCreds = false
            for (s in hosts) {
                try {
                    withContext(Dispatchers.IO) { XtreamApi(Account(s, user.trim(), pass.trim())).login() }
                    found = s; break
                } catch (e: Exception) {
                    if ((e.message ?: "").contains("غير صحيحة")) wrongCreds = true
                }
            }
            phase = Phase.LOGIN
            if (found != null) connect(found, user, pass)
            else error = if (lang == "ar") (if (wrongCreds) "اسم المستخدم أو كلمة المرور غير صحيحة" else "تعذّر الاتصال بالسيرفر، تأكد من الإنترنت وحاول مجددًا")
                         else (if (wrongCreds) "Wrong username or password" else "Could not reach the server, check your connection and retry")
        }
    }

    fun connect(serverRaw: String, user: String, pass: String) {
        if (phase == Phase.LOADING) return
        val server = XtreamApi.normalizeServer(serverRaw)
        if (server.isEmpty() || user.isBlank() || pass.isBlank()) {
            error = tr("fill_all")
            phase = Phase.LOGIN
            return
        }
        error = null
        phase = Phase.LOADING
        viewModelScope.launch {
            try {
                val acc = Account(server, user.trim(), pass.trim())
                val a = XtreamApi(acc)
                val key = acc.server + "|" + acc.user
                val sameAccount = withContext(Dispatchers.IO) { db.meta("acc") == key }
                if (!sameAccount) withContext(Dispatchers.IO) { db.clearAll() }
                val hasData = sameAccount && withContext(Dispatchers.IO) { Kind.values().any { db.count(it) > 0 } }

                if (!hasData) {
                    accountInfo = a.login() // يرمي خطأ لو البيانات غلط
                } else {
                    launch { runCatching { accountInfo = a.login() } }
                }
                withContext(Dispatchers.IO) { db.setMeta("acc", key) }
                store.saveAccount(acc)
                store.rememberHost(server)
                savedAccount = acc
                api = a
                sectionState.clear()
                sectionCount.clear()
                for (k in Kind.values()) {
                    refreshKind(k)
                    if ((counts[k] ?: 0) > 0) sectionState[k] = LoadState.DONE
                }
                stack.clear()
                tab = 0
                bootSplash = false
                phase = Phase.READY
            } catch (e: Throwable) {
                error = e.message ?: e.javaClass.simpleName
                bootSplash = false
                phase = Phase.LOGIN
            }
        }
    }

    /** يقرأ من القاعدة عدد العناصر وأقسامها (صغيرة جدًا) ويحدّث الواجهة. */
    private suspend fun refreshKind(kind: Kind) {
        val c = withContext(Dispatchers.IO) { db.count(kind) }
        if (isKids && !db.lock) restrictKind(kind)
        val cats = withContext(Dispatchers.IO) { db.categories(kind) }
        counts[kind] = c
        categories[kind] = cats
        dataVersion++
    }

    // ---------------- تحميل الأقسام (كل قسم لوحده ومتى تريد) ----------------
    val sectionState = mutableStateMapOf<Kind, LoadState>()
    val sectionCount = mutableStateMapOf<Kind, Int>()

    fun stateOf(k: Kind): LoadState = sectionState[k] ?: LoadState.IDLE
    fun countOf(k: Kind): Int = counts[k] ?: 0

    private fun tagOf(k: Kind) = when (k) { Kind.LIVE -> "live"; Kind.MOVIE -> "movie"; Kind.SERIES -> "series" }

    fun loadSection(kind: Kind) {
        val a = api ?: return
        if (stateOf(kind) == LoadState.LOADING) return
        sectionState[kind] = LoadState.LOADING
        sectionCount[kind] = 0
        viewModelScope.launch {
            val ok = runCatching { a.loadInto(kind, db) { sectionCount[kind] = it } }.isSuccess
            refreshKind(kind)
            if (ok && sectionState[kind] == LoadState.LOADING) {
                sectionState[kind] = LoadState.DONE
                store.catalogTime = System.currentTimeMillis()
            } else if (sectionState[kind] == LoadState.LOADING) {
                sectionState[kind] = LoadState.FAILED
            }
        }
    }

    fun cancelSection(kind: Kind) {
        api?.cancel(tagOf(kind))
        sectionState[kind] = LoadState.IDLE
    }

    fun clearSection(kind: Kind) {
        cancelSection(kind)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.clearKind(kind) }
            refreshKind(kind)
            sectionState[kind] = LoadState.IDLE
        }
    }

    // ---------------- قراءة صفحات من القاعدة ----------------
    suspend fun recentItems(kind: Kind, n: Int = 20): List<Item> = withContext(Dispatchers.IO) { db.recent(kind, n) }
    suspend fun topItems(kind: Kind, n: Int = 20): List<Item> = withContext(Dispatchers.IO) { db.top(kind, n) }
    suspend fun allItems(kind: Kind, limit: Int, offset: Int): List<Item> = withContext(Dispatchers.IO) { db.all(kind, limit, offset) }
    suspend fun inCategory(kind: Kind, cid: String, limit: Int, offset: Int): List<Item> =
        withContext(Dispatchers.IO) { db.inCategory(kind, cid, limit, offset) }

    suspend fun search(query: String): Triple<List<Item>, List<Item>, List<Item>> =
        withContext(Dispatchers.IO) {
            val q = normalizeForSearch(query)
            if (q.length < 2) return@withContext Triple(emptyList(), emptyList(), emptyList())
            Triple(db.search(Kind.LIVE, q, 40), db.search(Kind.MOVIE, q, 40), db.search(Kind.SERIES, q, 40))
        }

    /** قائمة قنوات للاختيار كصوت خارجي. */
    suspend fun liveChannels(): List<Item> = withContext(Dispatchers.IO) { db.all(Kind.LIVE, 60, 0) }

    fun logout() {
        stopMini()
        store.saveAccount(null)
        savedAccount = null
        api = null
        sectionState.clear()
        stack.clear()
        error = null
        phase = Phase.LOGIN
    }

    // ---------------- الإعدادات ----------------
    fun changeLang(l: String) {
        lang = l
        store.lang = l
    }

    fun changeVodLayout(v: String) {
        vodLayout = v
        store.vodLayout = v
    }

    /** تقييم IMDb (نص مثل 8.1) أو null. يُحفظ بالكاش. */
    suspend fun imdbRating(item: Item, year: String): String? = withContext(Dispatchers.IO) {
        store.imdb(item.key)?.let { return@withContext it.takeIf { v -> v.isNotEmpty() } }
        val r = runCatching {
            com.ayham.player.data.Imdb.fetch(XtreamApi.client, item.name, year, item.kind == Kind.SERIES)
        }.getOrNull()
        if (r != null) store.setImdb(item.key, r)
        r
    }

    // ---- التحديث من داخل التطبيق ----
    enum class UpdState { IDLE, CHECKING, AVAILABLE, DOWNLOADING, NEED_PERMISSION, ERROR, LATEST }
    var updState by mutableStateOf(UpdState.IDLE)
        private set
    var updInfo by mutableStateOf<com.ayham.player.data.UpdateInfo?>(null)
        private set
    var updProgress by androidx.compose.runtime.mutableFloatStateOf(0f)
        private set
    var updDismissed by mutableStateOf(false)
    private var updChecked = false

    fun checkUpdate(manual: Boolean) {
        if (!manual && updChecked) return
        updChecked = true
        updState = UpdState.CHECKING
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                runCatching { com.ayham.player.data.Updater.check(XtreamApi.client) }.getOrNull()
            }
            val cur = com.ayham.player.data.Updater.currentBuild(getApplication())
            if (info != null && info.build > cur) {
                updInfo = info
                updDismissed = false
                updState = UpdState.AVAILABLE
            } else {
                updState = if (info == null && manual) UpdState.ERROR else UpdState.LATEST
            }
        }
    }

    fun startUpdate() {
        val info = updInfo ?: return
        updState = UpdState.DOWNLOADING
        updProgress = 0f
        viewModelScope.launch {
            val app = getApplication<Application>()
            val file = java.io.File(app.cacheDir, "updates/AyhamPlayer.apk")
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    com.ayham.player.data.Updater.download(XtreamApi.client, info.url, file) { updProgress = it }
                }.isSuccess
            }
            updState = if (!ok) UpdState.ERROR
            else if (com.ayham.player.data.Updater.install(app, file)) UpdState.AVAILABLE
            else UpdState.NEED_PERMISSION
        }
    }

    // ======================= الملفات الشخصية =======================
    var profiles by mutableStateOf(store.profiles())
        private set
    var activeProfile by mutableStateOf<com.ayham.player.data.Profile?>(store.profiles().firstOrNull { it.id == store.activeId })
        private set
    /** false = شاشة اختيار الملف تظهر قبل التطبيق. */
    var profileReady by mutableStateOf(false)
        private set
    /** الملف الذي نرحب به الآن (ترحيب سينمائي بعد الدخول). */
    var welcome by mutableStateOf<com.ayham.player.data.Profile?>(null)
    val profileNav = mutableStateListOf<com.ayham.player.data.ProfileUi>()
    var editTarget by mutableStateOf<com.ayham.player.data.Profile?>(null)
    /** فُكّ قفل إدارة الملفات بالرمز الرئيسي في هذه الجلسة. */
    var manageUnlocked = false
    val profileName: String get() = activeProfile?.name.orEmpty()
    val isKids: Boolean get() = activeProfile?.type == "KIDS"
    /** يزيد عند تغيير أي صورة حتى تتحدث الواجهة. */
    var photoVersion by mutableIntStateOf(0)
        private set
    fun photoFileOf(id: String) = java.io.File(getApplication<Application>().filesDir, if (id == "main") "avatar.jpg" else "avatar_$id.jpg")
    fun mainProfile() = profiles.firstOrNull { it.type == "MAIN" }
    fun pinOk(p: com.ayham.player.data.Profile, code: String) = p.pin.isNotEmpty() && p.pin == com.ayham.player.data.Pins.hash(p.id, code)
    fun newProfileId(): String = java.lang.Long.toHexString(System.nanoTime() xor (Math.random() * 1e12).toLong()).takeLast(8)
    fun guestProfile(ar: Boolean) = com.ayham.player.data.Profile(id = "guest", name = if (ar) "ضيف" else "Guest", type = "GUEST", avatar = 15, style = 7, bg = 3, frame = 0, tagline = if (ar) "جلسة مؤقتة" else "Temporary session")

    private fun persistProfiles(l: List<com.ayham.player.data.Profile>) {
        profiles = l
        store.saveProfiles(l)
        activeProfile?.let { a -> l.firstOrNull { it.id == a.id }?.let { activeProfile = it } }
    }

    /** يحفظ (يضيف أو يعدّل) ملفاً، مع صورة اختيارية. */
    fun saveProfile(p: com.ayham.player.data.Profile, photo: ByteArray? = null) {
        if (photo != null) savePhoto(p.id, photo)
        val exists = profiles.any { it.id == p.id }
        persistProfiles(if (exists) profiles.map { if (it.id == p.id) p else it } else profiles + p)
        photoVersion++
        if (p.id == activeProfile?.id) applyRestriction()
    }

    fun deleteProfile(id: String) {
        val p = profiles.firstOrNull { it.id == id } ?: return
        if (p.type == "MAIN" || id == activeProfile?.id) return
        store.wipe(id)
        runCatching { photoFileOf(id).delete() }
        if (store.defaultProfileId == id) store.defaultProfileId = ""
        persistProfiles(profiles.filter { it.id != id })
    }

    fun moveProfile(id: String, dir: Int) {
        val l = profiles.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        val j = i + dir
        if (i < 0 || j !in l.indices) return
        val t = l[i]; l[i] = l[j]; l[j] = t
        persistProfiles(l)
    }

    fun setDefaultProfile(id: String) { store.defaultProfileId = if (store.defaultProfileId == id) "" else id; profiles = profiles.toList() }
    fun defaultProfileId(): String = store.defaultProfileId

    fun setMainProfile(id: String) {
        val target = profiles.firstOrNull { it.id == id } ?: return
        if (target.type == "KIDS") return
        persistProfiles(profiles.map {
            when {
                it.id == id -> it.copy(type = "MAIN", hidden = false)
                it.type == "MAIN" -> it.copy(type = "PERSONAL")
                else -> it
            }
        })
    }

    fun clearPin(id: String) {
        persistProfiles(profiles.map { if (it.id == id) it.copy(pin = "") else it })
    }

    fun copyProfileSettings(from: String, to: String) {
        store.copySettings(from, to)
        if (to == activeProfile?.id) reloadFromStore()
    }

    /** يحفظ الصورة بحجم صغير مربع (320px) لملف معيّن. */
    fun savePhoto(id: String, bytes: ByteArray): Boolean {
        return runCatching {
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var sample = 1
            while (opts.outWidth / sample > 600 || opts.outHeight / sample > 600) sample *= 2
            val bmp = android.graphics.BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
            ) ?: return false
            val side = minOf(bmp.width, bmp.height)
            val sq = android.graphics.Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
            val scaled = android.graphics.Bitmap.createScaledBitmap(sq, 320, 320, true)
            photoFileOf(id).outputStream().use { scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
            photoVersion++
            true
        }.getOrDefault(false)
    }

    // ---- التنقل بين شاشات الملفات ----
    fun openSwitch() { stopMini(); stack.clear(); multiOpen = false; profileNav.clear(); profileNav.add(com.ayham.player.data.ProfileUi.PICK) }
    fun openManage() { stopMini(); if (profileNav.lastOrNull() != com.ayham.player.data.ProfileUi.MANAGE) profileNav.add(com.ayham.player.data.ProfileUi.MANAGE) }
    fun openEditor(p: com.ayham.player.data.Profile?) { editTarget = p; profileNav.add(com.ayham.player.data.ProfileUi.EDIT) }
    fun profileBack() { if (profileNav.isNotEmpty()) profileNav.removeAt(profileNav.lastIndex) }

    /** عند تشغيل التطبيق: لو فيه ملف افتراضي أو ملف واحد بدون رمز ندخل مباشرة بدون شاشة الاختيار. */
    private fun autoEnterProfile() {
        if (profileReady) return
        val vis = profiles.filter { !it.hidden }
        val pick = profiles.firstOrNull { it.id == store.defaultProfileId } ?: vis.singleOrNull() ?: profiles.singleOrNull()
        if (pick != null && pick.pin.isEmpty()) enterProfile(pick, showWelcome = false)
    }

    /** يفعّل ملفاً: يزامن القديم، يبدّل التخزين، يعيد تحميل كل شيء، ثم يرحّب. */
    fun enterProfile(p: com.ayham.player.data.Profile, showWelcome: Boolean = true) {
        val old = activeProfile
        val doSwitch = {
            stopMini(); stack.clear(); multiOpen = false; saverOn = false
            profileNav.clear(); manageUnlocked = false
            if (old?.type == "GUEST" && old.id != p.id) { store.wipe(old.id); runCatching { photoFileOf(old.id).delete() } }
            if (p.type == "GUEST") store.wipe(p.id)
            store.switchTo(p.id, remember = p.type != "GUEST")
            activeProfile = p
            reloadFromStore()
            tab = if (p.type == "KIDS" || p.type == "GUEST") 0 else store.lastTab.coerceIn(0, 5)
            profileReady = true
            welcome = if (showWelcome && !com.ayham.player.ui.Perf.on) p else null
            resumeTried = false
            lastActive = android.os.SystemClock.uptimeMillis()
            applyRestriction()
        }
        if (old != null && profileReady && sync.available && syncJob?.isActive == true) {
            viewModelScope.launch { kotlinx.coroutines.withTimeoutOrNull(5000) { sync.run() }; doSwitch() }
        } else doSwitch()
    }

    /** يعيد قراءة كل ما هو خاص بالملف من تخزينه (قوائم، إعدادات، ثيم). */
    private fun reloadFromStore() {
        uiSounds = store.uiSounds; uiSoundPack = store.uiSoundPack
        com.ayham.player.ui.UiSound.pack = uiSoundPack; com.ayham.player.ui.UiSound.enabled = uiSounds
        clockWeather = store.clockWeather; clockRegion = store.clockRegion; clockCity = store.clockCity
        liveFormat = store.liveFormat; maxRes = store.maxRes; liveLayout = store.liveLayout
        matchCard = store.matchCard; vodLayout = store.vodLayout
        saverMin = store.saverMin; resumeLive = store.resumeLive; liveShift = store.liveShift
        ambient = store.ambient && !com.ayham.player.ui.Perf.on; curtain = store.curtain && !com.ayham.player.ui.Perf.on; pauseScreen = store.pauseScreen
        subStyle = store.subStyle; subSize = store.subSize
        favorites = store.loadList("fav"); later = store.loadList("later"); watched = store.loadList("watched")
        recent = store.loadList("recent"); history = store.loadList("history")
        com.ayham.player.ui.ThemeState.select(store.appTheme)
        detailsCache.clear(); seriesCache.clear(); prefetched.clear()
        photoVersion++
        dataVersion++
    }

    // ---- تقييد المحتوى لملف الأطفال ----
    private val kidsAdult = listOf("xxx", "adult", "porn", "sexy", "erotic", "+18", "18+", "nsfw", "hentai", "للكبار", "للبالغين", "اباح", "جنس")
    private val kidsScary = listOf("horror", "رعب", "gore", "slasher", "crime", "جريمة")
    private val kidsOk = listOf(
        "kids", "kid", "children", "cartoon", "animation", "disney", "pixar", "family", "toon", "nick", "boomerang", "baby",
        "اطفال", "طفل", "كرتون", "عائلي", "رسوم", "سبيستون", "spacetoon", "براعم", "كراميش", "طيور",
    )
    private fun catMatch(name: String, keys: List<String>): Boolean {
        val n = com.ayham.player.ui.normalizeForSearch(name)
        return keys.any { n.contains(com.ayham.player.ui.normalizeForSearch(it)) }
    }
    private suspend fun restrictKind(kind: Kind) = withContext(Dispatchers.IO) {
        val p = activeProfile
        if (p == null || p.type != "KIDS") return@withContext
        val cats = db.categoriesRaw(kind)
        val adult = cats.filter { catMatch(it.name, kidsAdult) }.map { it.id }.toSet()
        val scary = cats.filter { catMatch(it.name, kidsScary) }.map { it.id }.toSet()
        val ok = cats.filter { catMatch(it.name, kidsOk) }.map { it.id }.toSet() - adult - scary
        val allow = db.allow.toMutableMap(); val block = db.block.toMutableMap()
        allow.remove(kind.ordinal); block.remove(kind.ordinal)
        when {
            p.kidsLevel <= 7 && ok.isNotEmpty() -> allow[kind.ordinal] = ok
            p.kidsLevel <= 12 -> block[kind.ordinal] = adult + scary
            else -> block[kind.ordinal] = adult
        }
        db.allow = allow; db.block = block
    }

    private fun applyRestriction() {
        val p = activeProfile
        if (p?.type != "KIDS") {
            db.lock = false; db.allow = emptyMap(); db.block = emptyMap()
            viewModelScope.launch { for (k in Kind.values()) refreshKind(k) }
            return
        }
        db.lock = true
        viewModelScope.launch {
            for (k in Kind.values()) restrictKind(k)
            db.lock = false
            for (k in Kind.values()) refreshKind(k)
        }
    }

    private val simCache = HashMap<String, List<Item>>()
    /** عناصر مشابهة لعنصر شاهده المستخدم (لصفوف "لأنك شاهدت"). */
    /** توصيات مبنية على تصنيفاتك المفضلة (من سجل مشاهدتك) بعد استبعاد ما شاهدته. */
    suspend fun recommendedFor(kind: Kind, n: Int = 24): List<Item> = withContext(Dispatchers.IO) {
        val seen = (history + watched + favorites + later + recent).filter { it.kind == kind }
        if (seen.size < 2) return@withContext emptyList()
        val cats = seen.groupingBy { it.categoryId }.eachCount().filterKeys { it.isNotBlank() }
            .entries.sortedByDescending { it.value }.take(3).map { it.key }
        val seenKeys = (history + watched + favorites + later + recent).map { it.key }.toSet()
        runCatching { db.topInCats(kind, cats, n + seenKeys.size.coerceAtMost(80)) }.getOrDefault(emptyList())
            .filter { it.key !in seenKeys }.take(n)
    }

    /** رائج الآن (TMDB) مطابق مع ما هو متوفر عندك فعلًا. */
    suspend fun trending(kind: Kind, n: Int = 20): List<Item> = withContext(Dispatchers.IO) {
        if (!com.ayham.player.data.Tmdb.enabled) return@withContext emptyList()
        val titles = com.ayham.player.data.Tmdb.trending(store, if (kind == Kind.MOVIE) "movie" else "tv")
        val out = LinkedHashMap<String, Item>()
        for (t in titles) {
            if (out.size >= n) break
            for (cand in listOf(t.title, t.original).filter { it.isNotBlank() }.distinct()) {
                val q = com.ayham.player.ui.normalizeForSearch(cand)
                if (q.length < 4) continue
                val res = runCatching { db.search(kind, q, 12) }.getOrDefault(emptyList())
                val hit = res.firstOrNull { r ->
                    val y = Regex("(19|20)\\d{2}").find(r.name)?.value?.toIntOrNull()
                    y == null || t.year == 0 || kotlin.math.abs(y - t.year) <= 1
                }
                if (hit != null) { out.putIfAbsent(hit.key, hit); break }
            }
        }
        out.values.toList()
    }

    private suspend fun matchTitles(kind: Kind, titles: List<TmdbTitle>, n: Int): List<Item> {
        val out = LinkedHashMap<String, Item>()
        for (t in titles) {
            if (out.size >= n) break
            for (cand in listOf(t.title, t.original).filter { it.isNotBlank() }.distinct()) {
                val q = com.ayham.player.ui.normalizeForSearch(cand)
                if (q.length < 3) continue
                val res = runCatching { db.search(kind, q, 12) }.getOrDefault(emptyList())
                val hit = res.firstOrNull { r ->
                    val y = Regex("(19|20)\\d{2}").find(r.name)?.value?.toIntOrNull()
                    y == null || t.year == 0 || kotlin.math.abs(y - t.year) <= 1
                }
                if (hit != null) { out.putIfAbsent(hit.key, hit); break }
            }
        }
        return out.values.toList()
    }

    /** بحث ذكي: يفهم الطلب الطبيعي (تصنيف/تقييم/سنوات/مشابه لـ) أو وصف القصة، ويرجع فقط ما هو موجود في مكتبتك. */
    suspend fun smartSearch(query: String): List<Item> = withContext(Dispatchers.IO) {
        val q = com.ayham.player.data.Smart.parse(query)
        if (!q.natural) return@withContext emptyList()
        val out = LinkedHashMap<String, Item>()
        val kinds = when (q.series) { true -> listOf(true); false -> listOf(false); null -> listOf(false, true) }
        runCatching {
            if (q.similarTo != null) {
                for (s in kinds) {
                    val base = com.ayham.player.data.Smart.recommendations(q.similarTo!!, "", s)
                    matchTitles(if (s) Kind.SERIES else Kind.MOVIE, base, 12).forEach { out.putIfAbsent(it.key, it) }
                }
            } else if (q.hasFilters) {
                for (s in kinds) {
                    val d = com.ayham.player.data.Smart.discover(q, s)
                    matchTitles(if (s) Kind.SERIES else Kind.MOVIE, d, 16).forEach { out.putIfAbsent(it.key, it) }
                }
            } else if (q.isStory) {
                for (st in com.ayham.player.data.Smart.story(query)) {
                    if (q.series != null && q.series != st.series) continue
                    matchTitles(if (st.series) Kind.SERIES else Kind.MOVIE, listOf(st.t), 1).forEach { out.putIfAbsent(it.key, it) }
                }
            }
        }
        out.values.toList()
    }

    var showTonight by mutableStateOf(false)

    /** فيلم الليلة حسب المزاج، من مكتبتك فقط. */
    suspend fun tonight(mood: String, skip: Set<String>): Item? = withContext(Dispatchers.IO) {
        val g = when (mood) { "comedy" -> listOf("comedy"); "thriller" -> listOf("thriller"); "romance" -> listOf("romance"); "family" -> listOf("family"); "action" -> listOf("action"); else -> emptyList() }
        val q = com.ayham.player.data.SmartQ(genres = g, minRating = if (g.isEmpty()) null else 6.5)
        runCatching {
            val titles = com.ayham.player.data.Smart.discover(q, false)
            matchTitles(Kind.MOVIE, titles, 24).filter { it.key !in skip }.randomOrNull()
        }.getOrNull()
    }

    /** أعمال ممثل موجودة في مكتبتك. */
    suspend fun actorWorks(name: String): List<Item> = withContext(Dispatchers.IO) {
        runCatching {
            val all = com.ayham.player.data.Smart.personTitles(name)
            matchTitles(Kind.MOVIE, all.filter { !it.series }.map { it.t }, 24) + matchTitles(Kind.SERIES, all.filter { it.series }.map { it.t }, 24)
        }.getOrDefault(emptyList())
    }

    private val recCache = HashMap<String, List<Item>>()
    /** أعمال مشابهة بالقصة والأجواء (توصيات TMDB) مطابقة مع مكتبتك. */
    suspend fun recommendFor(item: Item, year: String): List<Item> = withContext(Dispatchers.IO) {
        synchronized(recCache) { recCache[item.key] }?.let { return@withContext it }
        val series = item.kind == Kind.SERIES
        val title = com.ayham.player.data.Imdb.clean(item.name)
        val r = runCatching {
            matchTitles(item.kind, com.ayham.player.data.Smart.recommendations(title, year, series), 16).filter { it.key != item.key }
        }.getOrDefault(emptyList())
        synchronized(recCache) { recCache[item.key] = r }
        r
    }

    suspend fun ratingsOf(item: Item, year: String): com.ayham.player.data.RatingsData? = withContext(Dispatchers.IO) {
        com.ayham.player.data.Ratings.fetch(XtreamApi.client, store, item.key, item.name, year, item.kind == Kind.SERIES)
    }

    suspend fun similarTo(item: Item): List<Item> = withContext(Dispatchers.IO) {
        synchronized(simCache) { simCache[item.key] }?.let { return@withContext it }
        val r = runCatching { db.similar(item, 24) }.getOrDefault(emptyList())
        synchronized(simCache) { simCache[item.key] = r }
        r
    }

    /** نسخ نفس العنوان في القائمة (الجودة/اللغة). ترجع قائمة فارغة لو ما في غير نسخة واحدة. */
    suspend fun versionsOf(item: Item): List<Item> = withContext(Dispatchers.IO) {
        runCatching {
            val c = com.ayham.player.data.Versions.core(item.name)
            if (c.length < 2) return@runCatching emptyList<Item>()
            val found = db.search(item.kind, normalizeForSearch(c), 120)
                .filter { com.ayham.player.data.Versions.core(it.name) == c }
                .distinctBy { it.key }
            if (found.none { it.key == item.key }) (listOf(item) + found) else found
        }.getOrDefault(emptyList()).let { if (it.size > 1) it else emptyList() }
    }

    /** أجزاء نفس السلسلة (مرتبة): فيلم 1،2،3... أو مسلسل بأجزاء. فارغة إن لم يوجد غير جزء واحد. */
    suspend fun franchiseOf(item: Item): List<Pair<Int, Item>> = withContext(Dispatchers.IO) {
        runCatching {
            val me = com.ayham.player.data.Franchise.parse(item.name) ?: return@runCatching emptyList<Pair<Int, Item>>()
            val found = db.search(item.kind, normalizeForSearch(me.title), 120).mapNotNull { it0 ->
                com.ayham.player.data.Franchise.parse(it0.name)?.takeIf { f -> f.key == me.key }?.let { f -> f.n to it0 }
            }
            val all = (found + (me.n to item)).distinctBy { it.first }.sortedBy { it.first }
            // نفضّل العنصر الحالي لرقمه
            val fixed = all.map { if (it.first == me.n) me.n to item else it }
            if (fixed.size >= 2) fixed else emptyList()
        }.getOrDefault(emptyList())
    }

    /** بحث داخل نوع واحد. */
    suspend fun searchKind(kind: Kind, query: String, limit: Int = 80): List<Item> = withContext(Dispatchers.IO) {
        val q = normalizeForSearch(query)
        if (q.length < 2) emptyList() else db.search(kind, q, limit)
    }

    /** يغيّر أيقونة التطبيق (على مستوى الجهاز) ويطبّق ثيمها على الملف الحالي. */
    fun changeAppIcon(ctx: android.content.Context, k: String) {
        com.ayham.player.ui.AppIcon.apply(ctx, k)
        store.appIcon = k
        changeTheme(com.ayham.player.ui.AppIcon.themeOf(k))
    }

    fun changeTheme(id: String) {
        com.ayham.player.ui.ThemeState.select(id)
        store.appTheme = com.ayham.player.ui.ThemeState.id
    }

    fun changeLiveLayout(v: String) {
        liveLayout = v
        store.liveLayout = v
    }

    fun changeMaxRes(v: Int) {
        maxRes = v
        store.maxRes = v
    }

    fun changeLiveFormat(f: String) {
        liveFormat = f
        store.liveFormat = f
    }

    // ---------------- المكتبة ----------------
    fun isIn(list: String, item: Item): Boolean = listFor(list).any { it.key == item.key }

    private fun listFor(list: String): List<Item> = when (list) {
        "fav" -> favorites
        "later" -> later
        "watched" -> watched
        "history" -> history
        else -> recent
    }

    fun toggle(list: String, item: Item) {
        val cur = listFor(list)
        val next = if (cur.any { it.key == item.key }) cur.filter { it.key != item.key } else listOf(item) + cur
        setList(list, next)
    }

    private fun setList(list: String, next: List<Item>) {
        when (list) {
            "fav" -> favorites = next
            "later" -> later = next
            "watched" -> watched = next
            "history" -> history = next
            else -> recent = next
        }
        store.saveList(list, next)
        markDirty()
    }

    fun progressOf(key: String): Pair<Long, Long>? = store.getProgress(key)

    fun saveProgress(item: Item?, key: String, pos: Long, dur: Long) {
        if (dur <= 0) return
        store.setProgress(key, pos, dur)
        markDirty()
        if (item == null || item.kind == Kind.LIVE) return
        val finished = pos.toDouble() / dur > 0.92
        if (finished) {
            if (item.kind == Kind.MOVIE && watched.none { it.key == item.key }) setList("watched", listOf(item) + watched)
            if (recent.any { it.key == item.key }) setList("recent", recent.filter { it.key != item.key })
            if (later.any { it.key == item.key }) setList("later", later.filter { it.key != item.key })
        } else if (pos > 30_000) {
            setList("recent", (listOf(item) + recent.filter { it.key != item.key }).take(20))
        }
    }

    // ---------------- التنقل ----------------
    fun openDetail(item: Item) {
        if (item.kind == Kind.LIVE) playLive(item, LiveSource(favs = listOf(item))) else stack.add(Screen.Detail(item))
    }

    fun pop(): Boolean {
        if (stack.isNotEmpty()) {
            stack.removeAt(stack.lastIndex)
            return true
        }
        if (miniItem != null) {
            stopMini()
            return true
        }
        if (tab != 0) {
            selectTab(0)
            return true
        }
        return false
    }

    // ---- الصوت الذكي (تعليق من قناة ثانية) ----
    fun extRecent(): List<Item> = store.loadList("ext_recent")
    fun noteExt(item: Item) {
        store.saveList("ext_recent", (listOf(item) + store.loadList("ext_recent").filter { it.key != item.key }).take(8))
    }
    var extAuto: Boolean
        get() = store.extAuto
        set(v) { store.extAuto = v }
    fun resetExtSettings() { store.saveList("ext_recent", emptyList()); store.extAuto = true }
    fun maxConnectionsInt(): Int = accountInfo.maxConnections.trim().toIntOrNull() ?: 0

    fun selectTab(i: Int) {
        if (i == 6 && isKids) return // ملف الأطفال بدون إعدادات
        if (i != 1) stopMini()
        tab = i
        if (profileReady && i in 0..5) store.lastTab = i
    }

    fun ensureLivePlayer(): ExoPlayer =
        livePlayer ?: PlayerFactory.create(getApplication(), maxRes, live = true).also { livePlayer = it }

    /** تشغيل قناة بالشاشة المصغّرة داخل قائمة القنوات. */
    // ---- إعلان الرئيسية ----
    /** هل نعرض نافذة الإعلان الآن (تظهر مرة واحدة لكل إعلان جديد، وتُعاد من الإعدادات). */
    var annShowNow by mutableStateOf(false)
    var ann by mutableStateOf<com.ayham.player.data.Ann?>(null)
        private set
    private var annDismissedId by mutableStateOf(store.annDismissed)
    val annVisible: com.ayham.player.data.Ann?
        get() = ann?.takeIf { it.id != annDismissedId && (it.expires == 0L || it.expires * 1000 > System.currentTimeMillis()) }
    fun dismissAnn() { ann?.let { annDismissedId = it.id; store.annDismissed = it.id }; annShowNow = false }
    fun openAnn() { if (ann != null) annShowNow = true }
    suspend fun loadAnn() {
        val r = withContext(Dispatchers.IO) { com.ayham.player.data.AnnApi.fetch() }
        r.onSuccess { ann = it; if (annVisible != null) annShowNow = true }
    }

    // ---- ما الجديد في التحديث ----
    var whatsNewSeen by mutableStateOf(store.whatsNewSeen)
        private set
    fun dismissWhatsNew() { whatsNewSeen = com.ayham.player.data.WhatsNew.id; store.whatsNewSeen = com.ayham.player.data.WhatsNew.id }

    // ---- العرض المتعدد للقنوات ----
    var multiOpen by mutableStateOf(false)
        private set
    var multiStart: Item? = null
    fun openMulti(item: Item?) { multiStart = item; multiOpen = true }
    fun closeMulti() { multiOpen = false; multiStart = null }

    fun playMini(item: Item, source: LiveSource) {
        val url = urlForLive(item)
        if (url.isEmpty()) return
        recordHistory(item)
        val p = ensureLivePlayer()
        p.setMediaItem(MediaItem.fromUri(url))
        p.prepare()
        p.playWhenReady = true
        miniItem = item
        miniSource = source
    }

    fun stopMini() {
        livePlayer?.release()
        livePlayer = null
        miniItem = null
    }

    /** عند إغلاق المشغّل الكبير للقنوات: إذا نحن بقسم القنوات تبقى القناة بالشاشة المصغّرة. */
    fun onLiveClosed(key: String) {
        if (tab != 1) {
            stopMini()
            return
        }
        val id = key.removePrefix("LIVE:")
        viewModelScope.launch {
            val it = withContext(Dispatchers.IO) { db.byId(Kind.LIVE, id) }
            if (it == null) stopMini() else miniItem = it
        }
    }

    override fun onCleared() {
        livePlayer?.release()
        livePlayer = null
        db.close()
        super.onCleared()
    }

    fun playLive(item: Item, source: LiveSource) {
        recordHistory(item)
        miniSource = source
        val a = api ?: return
        viewModelScope.launch {
            val (list, idx) = withContext(Dispatchers.IO) {
                val favs = source.favs
                if (favs != null) {
                    val i = favs.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                    val from = (i - 100).coerceAtLeast(0)
                    val to = (i + 200).coerceAtMost(favs.size)
                    favs.subList(from, to) to (i - from)
                } else {
                    val rid = if (item.rid > 0) item.rid else db.byId(Kind.LIVE, item.id)?.rid ?: 0L
                    db.around(Kind.LIVE, source.cat, rid, 100, 200)
                }
            }
            if (list.isEmpty()) return@launch
            val q = list.map { QueueEntry(it.name, a.liveUrl(it.id, liveFormat), it.key, it.image, isLive = true) }
            stack.add(Screen.Player(PlayRequest(q, idx.coerceIn(0, q.lastIndex), null)))
        }
    }

    fun playMovie(item: Item) {
        val a = api ?: return
        recordHistory(item)
        val q = listOf(QueueEntry(item.name, a.movieUrl(item.id, item.ext.ifEmpty { "mp4" }), item.key, item.image))
        stack.add(Screen.Player(PlayRequest(q, 0, item)))
    }

    fun playEpisodes(series: Item, eps: List<Episode>, index: Int) {
        val a = api ?: return
        recordHistory(series)
        val q = eps.map {
            QueueEntry(
                "${series.name}  S${it.season}E${it.num}  ${it.title}",
                a.episodeUrl(it.id, it.ext),
                it.key,
                it.image.ifEmpty { series.image },
            )
        }
        stack.add(Screen.Player(PlayRequest(q, index, series)))
    }

    private val detailsCache = HashMap<String, Details>()
    private val seriesCache = HashMap<String, SeriesInfo>()

    suspend fun movieDetails(item: Item): Details {
        detailsCache[item.key]?.let { return it }
        val d = runCatching { api?.movieDetails(item.id) }.getOrNull() ?: Details()
        detailsCache[item.key] = d
        return d
    }

    private val artCache = java.util.concurrent.ConcurrentHashMap<String, com.ayham.player.data.TmdbArt>()
    private val artGate = kotlinx.coroutines.sync.Semaphore(3)

    /** صورة عريضة + شعار للبطاقات الأفقية: من TMDB (مخزّنة على القرص)، وإلا من تفاصيل المزوّد. */
    suspend fun art(item: Item): com.ayham.player.data.TmdbArt? {
        if (item.kind == Kind.LIVE) return null
        artCache[item.key]?.let { return it.takeIf { a -> a.backdrop.isNotEmpty() } }
        store.artGet(item.key)?.let { s ->
            val p = s.split("\u0001")
            val a = com.ayham.player.data.TmdbArt(p.getOrElse(0) { "" }, p.getOrElse(1) { "" })
            artCache[item.key] = a
            return a.takeIf { it.backdrop.isNotEmpty() }
        }
        return artGate.withPermit {
            withContext(Dispatchers.IO) {
                var a: com.ayham.player.data.TmdbArt? = null
                val nm = item.name
                    .replace(Regex("^[\\p{L}0-9 _\\-]{1,14}:\\s*"), "")
                    .replace(Regex("\\(.*?\\)|\\[.*?\\]"), " ")
                    .replace(Regex("\\s+"), " ").trim()
                val yr = Regex("(19|20)\\d{2}").find(item.name)?.value?.toIntOrNull() ?: 0
                a = runCatching { com.ayham.player.data.Tmdb.art(nm, yr, item.kind == Kind.SERIES) }.getOrNull()
                if (a == null || a.backdrop.isEmpty()) {
                    val d = runCatching { if (item.kind == Kind.SERIES) seriesInfo(item).details else movieDetails(item) }.getOrNull()
                    a = com.ayham.player.data.TmdbArt(d?.backdrop.orEmpty(), a?.logo.orEmpty())
                }
                artCache[item.key] = a!!
                store.artPut(item.key, a.backdrop + "\u0001" + a.logo)
                a.takeIf { it.backdrop.isNotEmpty() }
            }
        }
    }

    suspend fun seriesInfo(item: Item): SeriesInfo {
        seriesCache[item.key]?.let { return it }
        val d = runCatching { api?.seriesInfo(item.id) }.getOrNull() ?: SeriesInfo(Details(), emptyMap())
        if (d.seasons.isNotEmpty()) seriesCache[item.key] = d
        return d
    }

    fun urlForLive(item: Item): String = api?.liveUrl(item.id, liveFormat) ?: ""
}

