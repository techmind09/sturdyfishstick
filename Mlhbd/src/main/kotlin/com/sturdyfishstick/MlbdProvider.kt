package com.sturdyfishstick

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.lagradost.api.Log
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Locale
import kotlin.coroutines.resume

class MlbdProvider : MainAPI() {

    companion object {
        var appContext: Context? = null
        private val cfMutex = Mutex()
        private const val CF_COOKIE_TTL_MS = 82_800_000L // 23 hours
    }

    override var mainUrl = "https://mlhbd.xyz"
    override var name = "MLHBD"
    override var lang = "en"
    override val hasMainPage = true
    override val hasDownloadSupport = true
    override val hasQuickSearch = false

    override val mainPage = mainPageOf(
        "$mainUrl/" to "Latest Movies",
        "$mainUrl/movies/" to "All Movies",
        "$mainUrl/genre/ullu-orginal/" to "Ullu Originals",
        "$mainUrl/genre/18-adult/" to "18+ Adult",
        "$mainUrl/genre/bangla/" to "Bangla",
        "$mainUrl/genre/hindi/" to "Hindi",
        "$mainUrl/genre/filipino/" to "Filipino",
        "$mainUrl/genre/english/" to "English"
    )

    override val supportedTypes = setOf(
        TvType.NSFW
    )

    private val defaultUserAgent =
        "Mozilla/5.0 (Linux; Android 15; Infinix X6851) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private fun unescapeJsString(raw: String): String {
        if (raw.startsWith("\"") && raw.endsWith("\"")) {
            return try {
                JSONTokener(raw).nextValue().toString()
            } catch (_: Exception) {
                raw.removeSurrounding("\"")
                    .replace("\\\"", "\"")
                    .replace("\\n", "\n")
                    .replace("\\t", "\t")
                    .replace("\\\\", "\\")
            }
        }
        return raw
    }

    private suspend fun fetchHtml(url: String): Document {
        fun buildHeaders(cfClearance: String? = null): Map<String, String> {
            val h = mutableMapOf(
                "User-Agent" to defaultUserAgent,
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8",
                "Accept-Language" to "en-US,en;q=0.9,bn;q=0.8"
            )
            if (!cfClearance.isNullOrEmpty()) {
                h["Cookie"] = "cf_clearance=$cfClearance"
            }
            return h
        }

        fun isCloudflare(html: String, statusCode: Int): Boolean {
            if (statusCode == 403 || statusCode == 503) return true
            if (html.length < 6000) {
                return html.contains("cf-browser-verification", ignoreCase = true) ||
                    html.contains("Checking if the site connection is secure", ignoreCase = true) ||
                    html.contains("Just a moment", ignoreCase = true) ||
                    html.contains("Attention Required! | Cloudflare", ignoreCase = true) ||
                    html.contains("Enable JavaScript and cookies to continue", ignoreCase = true)
            }
            return false
        }

        val (savedCf, savedCfTs) = MlsbdStorage.getCfCookie()
        val hasValidCache = !savedCf.isNullOrEmpty() &&
            (System.currentTimeMillis() - savedCfTs) < CF_COOKIE_TTL_MS

        for (attempt in 0 until 6) {
            val response = try {
                app.get(
                    url,
                    headers = buildHeaders(if (hasValidCache) savedCf else null),
                    timeout = 15L
                )
            } catch (_: Exception) {
                null
            }

            if (response != null && response.code == 200 && !isCloudflare(response.text, response.code)) {
                return response.document
            }

            if (response == null) {
                delay((attempt + 1) * 500L)
            } else {
                break
            }
        }

        return cfMutex.withLock {
            val (freshCf, freshCfTs) = MlsbdStorage.getCfCookie()
            val hasFreshCache = !freshCf.isNullOrEmpty() &&
                (System.currentTimeMillis() - freshCfTs) < CF_COOKIE_TTL_MS

            if (hasFreshCache) {
                val retryResp = try {
                    app.get(url, headers = buildHeaders(freshCf), timeout = 30L)
                } catch (_: Exception) {
                    null
                }
                if (retryResp != null && retryResp.code == 200 && !isCloudflare(retryResp.text, retryResp.code)) {
                    return@withLock retryResp.document
                }
            }

            MlsbdStorage.clearCfCookie()

            val wvDoc = fetchViaWebView(url)
            if (wvDoc != null && !isCloudflare(wvDoc.html(), 200)) {
                return@withLock wvDoc
            }

            val (newCf, _) = MlsbdStorage.getCfCookie()
            try {
                app.get(url, headers = buildHeaders(newCf), timeout = 30L).document
            } catch (_: Exception) {
                Jsoup.parse("")
            }
        }
    }

    private suspend fun fetchViaWebView(url: String): Document? {
        val ctx = appContext ?: return null
        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                try {
                    val webView = WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = defaultUserAgent
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    }
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(webView, true)

                    var finished = false
                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            if (finished) return
                            val cookies = cookieManager.getCookie(loadedUrl ?: url)
                            val cfValue = cookies
                                ?.split(";")
                                ?.map { it.trim() }
                                ?.firstOrNull { it.startsWith("cf_clearance=") }
                                ?.substringAfter("cf_clearance=")

                            if (!cfValue.isNullOrEmpty()) {
                                MlsbdStorage.saveCfCookie(cfValue)
                            }

                            view?.evaluateJavascript("document.documentElement.outerHTML") { rawHtml ->
                                if (finished) return@evaluateJavascript
                                val html = rawHtml?.let { unescapeJsString(it) } ?: ""
                                if (html.length > 6000 && !html.contains("Just a moment", ignoreCase = true)) {
                                    finished = true
                                    view.destroy()
                                    if (cont.isActive) cont.resume(Jsoup.parse(html, url))
                                }
                            }
                        }
                    }

                    cont.invokeOnCancellation {
                        finished = true
                        webView.destroy()
                    }

                    webView.loadUrl(url)
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (request.data.isBlank()) {
            if (page <= 1) "$mainUrl/" else "$mainUrl/page/$page/"
        } else {
            val cleanData = request.data.trim('/')
            if (page <= 1) "$mainUrl/$cleanData/" else "$mainUrl/$cleanData/page/$page/"
        }

        val doc = fetchHtml(url)
        val homeResponse = doc.select("article, .post-item, .item, div.single-post")
        val home = homeResponse.mapNotNull { toResult(it) }

        return newHomePageResponse(
            HomePageList(request.name, home, isHorizontalImages = true),
            hasNext = home.isNotEmpty()
        )
    }

    private fun toResult(post: Element): SearchResponse? {
        val titleEl = post.selectFirst("h2, .post-title, .entry-title") ?: return null
        val title = titleEl.text().trim()
        if (title.isEmpty()) return null

        val url = post.selectFirst("a[href]")?.attr("href") ?: return null
        val posterEl = post.selectFirst("picture img, img")
        val poster = posterEl?.let { img ->
            img.attr("data-src").ifEmpty {
                img.attr("src").ifEmpty {
                    img.attr("srcset").split(" ").firstOrNull() ?: ""
                }
            }
        } ?: ""

        return newMovieSearchResponse(title, url, TvType.Movie) {
            this.posterUrl = poster
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val doc = fetchHtml("$mainUrl/?s=$query")
        val searchResponse = doc.select("article, .post-item, .item, div.single-post")
        return searchResponse.mapNotNull { toResult(it) }
    }

    override suspend fun load(url: String): LoadResponse {
        val doc = fetchHtml(url)
        val title = doc.selectFirst("h1.entry-title, h1, .name")?.text()?.trim()
            ?: doc.selectFirst("title")?.text()?.trim()
            ?: ""

        val year = Regex("(?<=\\()\\d{4}(?=\\))").find(title)?.value?.toIntOrNull()

        val image = doc.selectFirst("img.aligncenter, .entry-content img, picture img")?.let { img ->
            img.attr("src").ifEmpty { img.attr("data-src") }
        } ?: ""

        val plot = doc.selectFirst(".storyline, .details, .entry-content")?.text()?.trim() ?: ""

        val episodeDivs = doc.select("div.post-section-title.download, div.post-section-title")
        val rangeRegex = Regex("Epi-?\\s*(\\d+)(?:-(\\d+))?", RegexOption.IGNORE_CASE)

        val isTvSeries = episodeDivs.any { rangeRegex.containsMatchIn(it.text()) } ||
            title.contains("Season", ignoreCase = true) ||
            url.contains("/tv-series/")

        if (isTvSeries && episodeDivs.isNotEmpty()) {
            val episodesData = mutableListOf<Episode>()

            for (episodeDiv in episodeDivs) {
                val sectionText = episodeDiv.text()
                val match = rangeRegex.find(sectionText)
                val start = match?.groups?.get(1)?.value?.toIntOrNull() ?: 0
                val end = match?.groups?.get(2)?.value?.toIntOrNull() ?: start

                var sib = episodeDiv.nextElementSibling()
                val qlinks = mutableListOf<String>()

                while (sib != null && !sib.hasClass("post-section-title")) {
                    val aElements = if (sib.tagName() == "a") listOf(sib) else sib.select("a")
                    for (a in aElements) {
                        val href = a.attr("href").trim()
                        if (href.isNotEmpty() && (
                                a.hasClass("Dbtn") ||
                                    a.hasClass("sd") ||
                                    a.hasClass("hd") ||
                                    a.hasClass("hevc") ||
                                    a.hasClass("watch") ||
                                    href.contains("savelinks")
                                )
                        ) {
                            var quality = "Unknown"
                            val text = "${a.text()} ${a.className()}".lowercase(Locale.ROOT)
                            when {
                                text.contains("1080") -> quality = "1080p"
                                text.contains("720") -> quality = "720p"
                                text.contains("480") -> quality = "480p"
                                text.contains("4k") || text.contains("2160") -> quality = "4K"
                            }
                            qlinks.add("$quality|$href")
                        }
                    }
                    sib = sib.nextElementSibling()
                }

                if (qlinks.isNotEmpty()) {
                    val episodeUrl = qlinks.joinToString(" ; ")
                    val actualStart = if (start <= 0) 1 else start
                    val actualEnd = if (end <= 0) actualStart else end

                    for (epNum in actualStart..actualEnd) {
                        episodesData.add(
                            newEpisode(episodeUrl) {
                                this.name = "Episode $epNum"
                                this.season = 1
                                this.episode = epNum
                            }
                        )
                    }
                }
            }

            if (episodesData.isNotEmpty()) {
                return newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodesData) {
                    this.posterUrl = image
                    this.year = year
                    this.plot = plot
                }
            }
        }

        val links = mutableListOf<String>()
        for (episodeDiv in episodeDivs) {
            var sib = episodeDiv.nextElementSibling()
            while (sib != null && !sib.hasClass("post-section-title")) {
                val aElements = if (sib.tagName() == "a") listOf(sib) else sib.select("a")
                for (a in aElements) {
                    val href = a.attr("href").trim()
                    if (href.isNotEmpty() && (
                            a.hasClass("Dbtn") ||
                                a.hasClass("sd") ||
                                a.hasClass("hd") ||
                                a.hasClass("hevc") ||
                                a.hasClass("watch") ||
                                href.contains("savelinks")
                            )
                    ) {
                        var quality = "Unknown"
                        val text = "${a.text()} ${a.className()}".lowercase(Locale.ROOT)
                        when {
                            text.contains("1080") -> quality = "1080p"
                            text.contains("720") -> quality = "720p"
                            text.contains("480") -> quality = "480p"
                            text.contains("4k") || text.contains("2160") -> quality = "4K"
                        }
                        links.add("$quality|$href")
                    }
                }
                sib = sib.nextElementSibling()
            }
        }

        if (links.isEmpty()) {
            doc.select("a.Dbtn, a.sd, a.hd, a.hevc").forEach { a ->
                val href = a.attr("href").trim()
                if (href.isNotEmpty() && (href.contains("savelinks") || href.startsWith("http"))) {
                    var quality = "Unknown"
                    val text = "${a.text()} ${a.className()}".lowercase(Locale.ROOT)
                    when {
                        text.contains("1080") -> quality = "1080p"
                        text.contains("720") -> quality = "720p"
                        text.contains("480") -> quality = "480p"
                        text.contains("4k") || text.contains("2160") -> quality = "4K"
                    }
                    links.add("$quality|$href")
                }
            }
        }

        return newMovieLoadResponse(title, url, TvType.Movie, links.joinToString(" ; ")) {
            this.posterUrl = image
            this.year = year
            this.plot = plot
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val items = LinkedHashMap<String, String>()

        data.split(" ; ").forEach { item ->
            val parts = item.split("|", limit = 2)
            val qualityLabel = if (parts.size > 1) parts[0] else ""
            val link = (if (parts.size > 1) parts[1] else item).trim()

            if (link.isNotEmpty()) {
                val existing = items[link]
                if (existing == null || existing == "Unknown" || existing.isEmpty()) {
                    items[link] = qualityLabel
                }
            }
        }

        items.entries.toList().amap { (link, qualityLabel) ->
            resolveCustomExtractor(link, qualityLabel, subtitleCallback, callback)
        }

        return true
    }

    private suspend fun resolveCustomExtractor(
        url: String,
        qualityLabel: String,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return

        if (cleanUrl.contains("t.me") || cleanUrl.contains("telegram") ||
            cleanUrl.contains("whatsapp") || cleanUrl.contains("facebook") || cleanUrl.contains("twitter") ||
            cleanUrl.contains("savelinks.me/login") || cleanUrl.contains("savelinks.me/register") ||
            cleanUrl.contains("mlsbd.co")
        ) {
            return
        }

        try {
            when {
                cleanUrl.contains("filepress", ignoreCase = true) ||
                    cleanUrl.contains("filebee", ignoreCase = true) -> {
                    Filepress().getUrl(cleanUrl, qualityLabel, subtitleCallback, callback)
                }

                cleanUrl.contains("multicloud", ignoreCase = true) -> {
                    MultiCloudLinks().getUrl(cleanUrl, qualityLabel, subtitleCallback, callback)
                }

                cleanUrl.contains("gdxfiles", ignoreCase = true) -> {
                    GDxFiles().getUrl(cleanUrl, qualityLabel, subtitleCallback, callback)
                }

                cleanUrl.contains("gdflix", ignoreCase = true) -> {
                    GDFlix().getUrl(cleanUrl, qualityLabel, subtitleCallback, callback)
                }

                cleanUrl.contains("hubcloud", ignoreCase = true) ||
                    cleanUrl.contains("shikshakdaak", ignoreCase = true) -> {
                    HubCloud().getUrl(cleanUrl, qualityLabel, subtitleCallback, callback)
                }

                cleanUrl.contains("gofile", ignoreCase = true) -> {
                    Gofile().getUrl(cleanUrl, qualityLabel, subtitleCallback, callback)
                }

                cleanUrl.contains("filesdl", ignoreCase = true) -> {
                    Filesdl().getUrl(cleanUrl, qualityLabel, subtitleCallback, callback)
                }

                cleanUrl.contains("pixeldrain.com", ignoreCase = true) -> {
                    val fileId = cleanUrl.substringAfterLast("/").substringBefore("?")
                    val directUrl = if (cleanUrl.contains("download", ignoreCase = true)) {
                        cleanUrl
                    } else {
                        "https://pixeldrain.com/api/file/$fileId?download"
                    }

                    callback.invoke(
                        newExtractorLink(
                            source = "Pixeldrain",
                            name = "Pixeldrain [$qualityLabel]",
                            url = directUrl,
                            type = INFER_TYPE
                        ) {
                            this.quality = getIndexQuality(qualityLabel)
                        }
                    )
                }

                else -> {
                    loadExtractor(cleanUrl, qualityLabel, subtitleCallback, callback)
                }
            }
        } catch (e: Exception) {
            Log.e("MlsbdProvider", "Error resolving $cleanUrl: ${e.message}")
        }
    }
}
```[span_0](start_span)[span_0](end_span)

---

### `Extractors.kt` (`package com.sturdyfishstick`)

```kotlin
package com.sturdyfishstick

import com.lagradost.cloudstream3.utils.Qualities

fun getIndexQuality(str: String?): Int {
    return Regex("(\\d{3,4})[pP]")
        .find(str ?: "")
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?: Qualities.Unknown.value
}
