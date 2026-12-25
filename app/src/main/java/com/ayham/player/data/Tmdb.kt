package com.ayham.player.data

import com.ayham.player.BuildConfig
import com.google.gson.JsonParser
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * قسم "رائج الآن": يجلب قائمة الرائج الأسبوعي من TMDB ثم نطابق العناوين مع قائمتك.
 * يحتاج مفتاح TMDB (يُضبط وقت البناء). بدون مفتاح يختفي القسم تلقائيًا.
 * This product uses the TMDB API but is not endorsed or certified by TMDB.
 */
data class TmdbTitle(val title: String, val original: String, val year: Int)

object Tmdb {
    val enabled: Boolean get() = BuildConfig.TMDB_KEY.isNotBlank()
    private val client = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()
    private const val TTL = 12L * 3600 * 1000

    /** kind: "movie" أو "tv". */
    fun trending(store: Store, kind: String): List<TmdbTitle> {
        if (!enabled) return emptyList()
        val cached = store.trendCache(kind)
        if (cached != null && System.currentTimeMillis() - cached.first < TTL) return parse(cached.second)
        val json = try {
            val url = "https://api.themoviedb.org/3/trending/$kind/week?language=en-US&api_key=" + BuildConfig.TMDB_KEY
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) null else r.body?.string()
            }
        } catch (e: Exception) { null }
        if (json != null && parse(json).isNotEmpty()) { store.setTrendCache(kind, json); return parse(json) }
        return cached?.let { parse(it.second) } ?: emptyList()
    }

    private fun parse(json: String): List<TmdbTitle> = runCatching {
        val arr = JsonParser.parseString(json).asJsonObject.getAsJsonArray("results")
        arr.map { e ->
            val o = e.asJsonObject
            fun s(k: String) = o.get(k)?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val title = s("title").ifEmpty { s("name") }
            val orig = s("original_title").ifEmpty { s("original_name") }
            val date = s("release_date").ifEmpty { s("first_air_date") }
            TmdbTitle(title, orig, date.take(4).toIntOrNull() ?: 0)
        }
    }.getOrDefault(emptyList())

    /** صورة عريضة (backdrop) وشعار العنوان من TMDB لعرض بطاقات أفقية. نتيجة فارغة = غير متوفر. */
    fun art(title: String, year: Int, tv: Boolean): TmdbArt? {
        if (!enabled || title.isBlank()) return null
        fun get(url: String): com.google.gson.JsonObject? = try {
            client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) null else JsonParser.parseString(r.body?.string().orEmpty()).asJsonObject
            }
        } catch (e: Exception) { null }
        val kind = if (tv) "tv" else "movie"
        val q = java.net.URLEncoder.encode(title, "UTF-8")
        val yp = if (year > 0) (if (tv) "&first_air_date_year=$year" else "&year=$year") else ""
        val key = BuildConfig.TMDB_KEY
        val res = get("https://api.themoviedb.org/3/search/$kind?query=$q$yp&language=en-US&api_key=$key")?.getAsJsonArray("results")
        val first = res?.map { it.asJsonObject }?.firstOrNull { o -> o.get("backdrop_path")?.takeIf { !it.isJsonNull } != null } ?: return TmdbArt("", "")
        val id = first.get("id").asInt
        val back = first.get("backdrop_path").asString
        val det = get("https://api.themoviedb.org/3/$kind/$id?append_to_response=images&include_image_language=ar,en,null&language=en-US&api_key=$key")
        val logos = det?.getAsJsonObject("images")?.getAsJsonArray("logos")?.map { it.asJsonObject }.orEmpty()
        fun lang(o: com.google.gson.JsonObject) = o.get("iso_639_1")?.takeIf { !it.isJsonNull }?.asString
        val logo = (logos.firstOrNull { lang(it) == "ar" } ?: logos.firstOrNull { lang(it) == "en" } ?: logos.firstOrNull())
            ?.get("file_path")?.asString.orEmpty()
        return TmdbArt(
            "https://image.tmdb.org/t/p/w780$back",
            if (logo.isNotEmpty()) "https://image.tmdb.org/t/p/w300$logo" else "",
        )
    }
}

data class TmdbArt(val backdrop: String, val logo: String)
