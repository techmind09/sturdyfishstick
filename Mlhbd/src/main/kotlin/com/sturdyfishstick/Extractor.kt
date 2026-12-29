package com.sturdyfishstick

import com.lagradost.api.Log
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.loadExtractor
import com.lagradost.cloudstream3.utils.newExtractorLink
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URI

fun getIndexQuality(str: String?): Int {
    return Regex("(\\d{3,4})[pP]")
        .find(str ?: "")
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?: Qualities.Unknown.value
}

object Extractor {

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Infinix X6851) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val DIRECT_MEDIA_REGEX =
        Regex("""https?://[^\s"'<>\\)]+\.(?:mp4|mkv|webm|m3u8|mpd)(?:\?[^\s"'<>\\)]*)?""", RegexOption.IGNORE_CASE)

    private val SUBTITLE_REGEX =
        Regex("""https?://[^\s"'<>\\)]+\.(?:srt|vtt)(?:\?[^\s"'<>\\)]*)?""", RegexOption.IGNORE_CASE)

    private val JSON_D_REGEX =
        Regex("""var\s+D\s*=\s*(\{.*?\});""", setOf(RegexOption.DOT_MATCHES_ALL))

    private val VIEWER_DATA_REGEX =
        Regex("""window\.viewer_data\s*=\s*(\{.*?\});""", setOf(RegexOption.DOT_MATCHES_ALL))

    private val GOFILE_ID_REGEX =
        Regex("""gofile\.io/(?:\?c=|d/)([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)

    suspend fun extractAny(
        url: String,
        referer: String? = null,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit = {},
        grantHeader: String? = null,
        depth: Int = 0,
        visited: MutableSet<String> = mutableSetOf()
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() || depth > 4 || !visited.add(cleanUrl)) return

        if (cleanUrl.contains("t.me", true) ||
            cleanUrl.contains("telegram", true) ||
            cleanUrl.contains("whatsapp", true) ||
            cleanUrl.contains("facebook", true) ||
            cleanUrl.contains("twitter", true) ||
            cleanUrl.contains("savelinks.me/login", true) ||
            cleanUrl.contains("savelinks.me/register", true)
        ) {
            return
        }

        val host = runCatching { URI(cleanUrl).host.orEmpty().lowercase() }.getOrDefault("")
        val headers = buildHeaders(referer ?: cleanUrl, grantHeader)
        Log.d("MLHBD_DEBUG", "extractAny host=$host url=$cleanUrl depth=$depth")

        when {
            host.contains("pixeldrain.") -> extractPixeldrain(cleanUrl, headers, callback)
            host.contains("gofile.") -> extractGoFile(cleanUrl, headers, callback)
            host.contains("buzzheavier.") -> extractBuzzheavier(cleanUrl, headers, callback)
            host.contains("vikingfile.") -> extractVikingFile(cleanUrl, headers, callback)
            host.contains("xcloud") -> extractXCloud(cleanUrl, headers, callback, subtitleCallback)
            host.contains("filepress.") || host.contains("filebee.") ->
                extractFilePress(cleanUrl, headers, callback, subtitleCallback)
            host.contains("multicloud") ->
                extractGenericMirror(cleanUrl, "MultiCloud", headers, callback, subtitleCallback)
            host.contains("gdxfiles") ->
                extractGenericMirror(cleanUrl, "GDxFiles", headers, callback, subtitleCallback)
            host.contains("gdflix") ->
                extractGenericMirror(cleanUrl, "GDFlix", headers, callback, subtitleCallback)
            host.contains("hubcloud") || host.contains("shikshakdaak") ->
                extractGenericMirror(cleanUrl, "HubCloud", headers, callback, subtitleCallback)
            host.contains("filesdl") ->
                extractGenericMirror(cleanUrl, "FilesDL", headers, callback, subtitleCallback)
            host.contains("dldokan.") || host.contains("mlhbd.") || cleanUrl.contains("dldokan_play=") ->
                extractDlDokan(cleanUrl, headers, callback, subtitleCallback, grantHeader, depth, visited)
            host.endsWith(".r2.dev") -> {
                if (probeR2Stream(cleanUrl, referer ?: "https://mlhbd.xyz/", grantHeader)) {
                    emitLink(
                        callback = callback,
                        name = "R2 Direct",
                        url = cleanUrl,
                        referer = referer ?: "https://mlhbd.xyz/",
                        quality = Qualities.P720.value,
                        extraHeaders = grantHeader?.takeIf { it.isNotBlank() }?.let { mapOf("X-JDL-Grant" to it) }.orEmpty()
                    )
                }
            }
            else -> {
                val handled = runCatching {
                    loadExtractor(cleanUrl, referer ?: cleanUrl, subtitleCallback, callback)
                }.getOrDefault(false)
                if (!handled) {
                    extractGenericHtml(cleanUrl, headers, callback, subtitleCallback)
                }
            }
        }
    }

    suspend fun extractDlDokan(
        url: String,
        headers: Map<String, String> = buildHeaders(url),
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit = {},
        grantHeader: String? = null,
        depth: Int = 0,
        visited: MutableSet<String> = mutableSetOf()
    ) {
        val res = runCatching { app.get(url, headers = headers, timeout = 10L) }
            .onFailure { Log.e("MLHBD_DEBUG", "DlDokan fetch error: $url -> ${it.message}") }
            .getOrNull() ?: return

        val contentType = res.headers["Content-Type"].orEmpty().lowercase()
        val html = res.text

        if (!contentType.contains("text/html") && DIRECT_MEDIA_REGEX.containsMatchIn(res.url.ifBlank { url })) {
            val mediaUrl = res.url.ifBlank { url }
            emitLink(callback, "DLDokan Direct", mediaUrl, url, Qualities.P720.value, isM3u8 = mediaUrl.contains(".m3u8", true))
            return
        }

        val doc = Jsoup.parse(html, res.url.ifBlank { url })
        var emitted = false

        doc.select("a.download-btn-action[href], a.btn[href], a#mainDownloadBtn[href], a[href]").forEach { el ->
            val href = el.attr("abs:href").ifBlank { el.attr("href") }.trim()
            if (href.isBlank() || href.startsWith("javascript:") || href.contains("t.me/")) return@forEach

            val label = el.text().trim().ifBlank { "DL Dokan" }
            when {
                href.contains("gofile.") -> {
                    extractGoFile(href, headers, callback)
                    emitted = true
                }
                href.contains("pixeldrain.") -> {
                    extractPixeldrain(href, headers, callback)
                    emitted = true
                }
                href.contains("xcloud") -> {
                    extractXCloud(href, headers, callback, subtitleCallback)
                    emitted = true
                }
                href.contains("buzzheavier.") -> {
                    extractBuzzheavier(href, headers, callback)
                    emitted = true
                }
                href.contains("vikingfile.") -> {
                    extractVikingFile(href, headers, callback)
                    emitted = true
                }
                href.contains("gdflix") || href.contains("hubcloud") || href.contains("shikshakdaak") ||
                    href.contains("filesdl") || href.contains("multicloud") || href.contains("gdxfiles") ||
                    href.contains("filepress") || href.contains("filebee") -> {
                    if (depth < 3) {
                        extractAny(href, url, callback, subtitleCallback, grantHeader, depth + 1, visited)
                        emitted = true
                    }
                }
                href.contains("r2.dev") -> {
                    if (probeR2Stream(href, "https://mlhbd.xyz/", grantHeader)) {
                        emitLink(callback, "DLDokan R2 Direct", href, url, Qualities.P720.value)
                        emitted = true
                    }
                }
                href.contains("r2.cloudflarestorage.com") -> {
                    emitLink(callback, "DLDokan 1-Click", href, url, Qualities.P720.value)
                    emitted = true
                }
                href.contains("dldokan_play=") && depth < 3 -> {
                    extractAny(href, url, callback, subtitleCallback, grantHeader, depth + 1, visited)
                    emitted = true
                }
                DIRECT_MEDIA_REGEX.containsMatchIn(href) -> {
                    emitLink(callback, "DLDokan - $label", href, url, Qualities.P720.value, isM3u8 = href.contains(".m3u8", true))
                    emitted = true
                }
            }
        }

        doc.select("video source[src], video[src], source[src], iframe[src]").forEach { el ->
            val src = el.attr("abs:src").ifBlank { el.attr("src") }.trim()
            if (src.isBlank() || src.contains("video.min.js", true)) return@forEach
            if (DIRECT_MEDIA_REGEX.containsMatchIn(src)) {
                emitLink(callback, "DLDokan Player", src, url, Qualities.P720.value, isM3u8 = src.contains(".m3u8", true))
                emitted = true
            }
        }

        extractJsonDObject(html)?.let { d ->
            val provider = d.optString("label", "Mirror").ifBlank { "Mirror" }
            val readyUrl = d.optString("readyUrl").trim()
            if (readyUrl.isNotBlank()) {
                emitLink(callback, provider, readyUrl, url, Qualities.Unknown.value)
                emitted = true
            }
        }

        if (!emitted) {
            extractDirectMedia(html, url, "MLHBD Mirror", callback, subtitleCallback)
        }
    }

    suspend fun extractBuzzheavier(
        url: String,
        headers: Map<String, String> = buildHeaders(url),
        callback: (ExtractorLink) -> Unit
    ) {
        val html = runCatching { app.get(url, headers = headers).text }.getOrNull() ?: return
        val d = extractJsonDObject(html)
        val readyUrl = d?.optString("readyUrl").orEmpty().trim().ifBlank {
            Jsoup.parse(html, url).selectFirst("a#mainDownloadBtn[href]")?.attr("abs:href").orEmpty().trim()
        }
        if (readyUrl.isNotBlank()) {
            emitLink(callback, "Buzzheavier", readyUrl, url, Qualities.Unknown.value)
        }
    }

    suspend fun extractGoFile(
        url: String,
        headers: Map<String, String> = buildHeaders(url),
        callback: (ExtractorLink) -> Unit
    ) {
        val html = runCatching { app.get(url, headers = headers).text }.getOrNull() ?: return
        val d = extractJsonDObject(html)
        val readyUrl = d?.optString("readyUrl").orEmpty().trim().ifBlank {
            Jsoup.parse(html, url).selectFirst("a#mainDownloadBtn[href]")?.attr("abs:href").orEmpty().trim()
        }
        val readyAlt = d?.optString("readyAlt").orEmpty().trim()

        if (readyUrl.isNotBlank()) {
            val isDirect = readyUrl.contains("/download/") || d?.optString("readyKind") == "direct"
            emitLink(
                callback = callback,
                name = if (isDirect) "GoFile Direct" else "GoFile",
                url = readyUrl,
                referer = url,
                quality = Qualities.P1080.value
            )
        }
        if (readyAlt.isNotBlank() && readyAlt != readyUrl) {
            emitLink(callback, "GoFile Page", readyAlt, url, Qualities.P1080.value)
        }

        if (readyUrl.isBlank() && readyAlt.isBlank()) {
            val contentId = GOFILE_ID_REGEX.find(url)?.groupValues?.getOrNull(1) ?: return
            val accountJson = runCatching { app.post("https://api.gofile.io/accounts", headers = headers).text }.getOrNull() ?: return
            val token = runCatching { JSONObject(accountJson).optJSONObject("data")?.optString("token") }.getOrNull().orEmpty()
            if (token.isBlank()) return
            val contentJson = runCatching {
                app.get(
                    "https://api.gofile.io/contents/$contentId",
                    headers = headers + mapOf("Authorization" to "Bearer $token")
                ).text
            }.getOrNull() ?: return
            val children = runCatching { JSONObject(contentJson).optJSONObject("data")?.optJSONObject("children") }.getOrNull() ?: return
            val keys = children.keys()
            while (keys.hasNext()) {
                val item = children.optJSONObject(keys.next()) ?: continue
                if (item.optString("type") != "file") continue
                val link = item.optString("link").trim()
                if (link.startsWith("http")) {
                    val label = item.optString("name").ifBlank { "GoFile" }
                    emitLink(
                        callback = callback,
                        name = "GoFile - $label",
                        url = link,
                        referer = "https://gofile.io/",
                        quality = Qualities.P1080.value,
                        extraHeaders = mapOf("Cookie" to "accountToken=$token")
                    )
                }
            }
        }
    }

    suspend fun extractVikingFile(
        url: String,
        headers: Map<String, String> = buildHeaders(url),
        callback: (ExtractorLink) -> Unit
    ) {
        val html = runCatching { app.get(url, headers = headers).text }.getOrNull() ?: return
        val d = extractJsonDObject(html)
        val readyUrl = d?.optString("readyUrl").orEmpty().trim().ifBlank {
            Jsoup.parse(html, url).selectFirst("a#mainDownloadBtn[href]")?.attr("abs:href").orEmpty().trim()
        }
        if (readyUrl.isNotBlank()) {
            emitLink(callback, "VikingFile", readyUrl, url, Qualities.Unknown.value)
        }
    }

    suspend fun extractPixeldrain(
        url: String,
        headers: Map<String, String> = buildHeaders(url),
        callback: (ExtractorLink) -> Unit
    ) {
        val html = runCatching { app.get(url, headers = headers).text }.getOrNull().orEmpty()
        val match = VIEWER_DATA_REGEX.find(html)?.groupValues?.getOrNull(1)
        val fileId = match?.let {
            runCatching {
                JSONObject(it).optJSONObject("api_response")?.optString("id")
            }.getOrNull()
        }.orEmpty().trim().ifBlank {
            url.substringAfterLast("/").substringBefore("?")
        }

        if (fileId.isNotBlank()) {
            val uri = runCatching { URI(url) }.getOrNull() ?: return
            val origin = "${uri.scheme ?: "https"}://${uri.host}"
            val apiUrl = "$origin/api/file/$fileId?download"
            emitLink(callback, "Pixeldrain", apiUrl, "$origin/", Qualities.P1080.value)
        }
    }

    suspend fun extractXCloud(
        url: String,
        headers: Map<String, String> = buildHeaders(url),
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit = {}
    ) {
        val res = runCatching { app.get(url, headers = headers) }.getOrNull() ?: return
        val html = res.text
        val doc = Jsoup.parse(html, url)

        val quality = getIndexQuality(html)

        doc.select("div.vd a[href]").forEach { a ->
            val href = a.attr("abs:href").ifBlank { a.attr("href") }.trim()
            val text = a.text().trim()
            if (href.isBlank()) return@forEach

            when {
                text.contains("Subtitle", ignoreCase = true) || href.contains("/subtitle_") -> {
                    subtitleCallback.invoke(newSubtitleFile("English", href))
                }
                text.contains("Streaming", ignoreCase = true) || href.contains("/stream_") -> {
                    emitLink(callback, "xCloud Stream", href, url, quality, isM3u8 = href.contains(".m3u8", true))
                }
                href.contains("token=") || text.contains("Direct Download", ignoreCase = true) -> {
                    emitLink(callback, "xCloud Direct", href, url, quality)
                }
            }
        }
    }

    private suspend fun extractGenericMirror(
        url: String,
        label: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val handled = runCatching {
            loadExtractor(url, headers["Referer"] ?: url, subtitleCallback, callback)
        }.getOrDefault(false)
        if (handled) return

        val html = runCatching { app.get(url, headers = headers).text }.getOrNull() ?: return
        extractDirectMedia(html, url, label, callback, subtitleCallback)
    }

    private suspend fun extractFilePress(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        extractGenericMirror(url, "FilePress", headers, callback, subtitleCallback)
    }

    private suspend fun extractGenericHtml(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val html = runCatching { app.get(url, headers = headers).text }.getOrNull() ?: return
        extractDirectMedia(html, url, "Mirror", callback, subtitleCallback)
    }

    private suspend fun extractDirectMedia(
        html: String,
        referer: String,
        label: String,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        DIRECT_MEDIA_REGEX.findAll(html).map { it.value.replace("\\/", "/") }.distinct().forEach { mediaUrl ->
            if (mediaUrl.contains(".r2.dev", true) && !probeR2Stream(mediaUrl, referer)) return@forEach
            val isHls = mediaUrl.contains(".m3u8", ignoreCase = true)
            emitLink(callback, label, mediaUrl, referer, getIndexQuality(mediaUrl), isM3u8 = isHls)
        }
        SUBTITLE_REGEX.findAll(html).map { it.value.replace("\\/", "/") }.distinct().forEach { subUrl ->
            subtitleCallback.invoke(newSubtitleFile("Sub", subUrl))
        }
    }

    private suspend fun probeR2Stream(url: String, referer: String, grantHeader: String? = null): Boolean {
        return try {
            val extra = buildMap {
                put("Range", "bytes=0-1")
                grantHeader?.takeIf { it.isNotBlank() }?.let { put("X-JDL-Grant", it) }
            }
            val res = app.get(url, headers = buildHeaders(referer, grantHeader) + extra, timeout = 5L)
            val contentType = res.headers["Content-Type"].orEmpty().lowercase()
            (res.code == 200 || res.code == 206) && !contentType.contains("text/html")
        } catch (_: Exception) {
            false
        }
    }

    private fun extractJsonDObject(html: String): JSONObject? {
        val raw = JSON_D_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return null
        return runCatching { JSONObject(raw) }.getOrNull()
    }

    suspend fun emitLink(
        callback: (ExtractorLink) -> Unit,
        name: String,
        url: String,
        referer: String,
        quality: Int,
        isM3u8: Boolean = false,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val clean = url.replace("\\/", "/").trim()
        if (clean.isBlank()) return
        val link = newExtractorLink(
            source = name,
            name = name,
            url = clean,
            type = if (isM3u8) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
        ) {
            this.referer = referer
            this.quality = quality
            this.headers = buildHeaders(referer) + extraHeaders
        }
        callback.invoke(link)
    }

    fun buildHeaders(referer: String, grantHeader: String? = null): Map<String, String> = buildMap {
        put("User-Agent", USER_AGENT)
        put("Referer", referer)
        put("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        grantHeader?.takeIf { it.isNotBlank() }?.let { put("X-JDL-Grant", it) }
    }
}

class BuzzheavierExtractor : ExtractorApi() {
    override val name = "Buzzheavier"
    override val mainUrl = "https://buzzheavier.com"
    override val requiresReferer = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        Extractor.extractBuzzheavier(url, Extractor.buildHeaders(referer ?: url), callback)
    }
}

class GoFileExtractor : ExtractorApi() {
    override val name = "GoFile"
    override val mainUrl = "https://gofile.io"
    override val requiresReferer = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        Extractor.extractGoFile(url, Extractor.buildHeaders(referer ?: url), callback)
    }
}

class VikingFileExtractor : ExtractorApi() {
    override val name = "VikingFile"
    override val mainUrl = "https://vikingfile.com"
    override val requiresReferer = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        Extractor.extractVikingFile(url, Extractor.buildHeaders(referer ?: url), callback)
    }
}

class PixeldrainExtractor : ExtractorApi() {
    override val name = "Pixeldrain"
    override val mainUrl = "https://pixeldrain.com"
    override val requiresReferer = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        Extractor.extractPixeldrain(url, Extractor.buildHeaders(referer ?: url), callback)
    }
}

class XCloudExtractor : ExtractorApi() {
    override val name = "xCloud"
    override val mainUrl = "https://xcloud.example"
    override val requiresReferer = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        Extractor.extractXCloud(url, Extractor.buildHeaders(referer ?: url), callback, subtitleCallback)
    }
}

class DlDokanExtractor : ExtractorApi() {
    override val name = "DLDokan"
    override val mainUrl = "https://dldokan.example"
    override val requiresReferer = false
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        Extractor.extractDlDokan(url, Extractor.buildHeaders(referer ?: url), callback, subtitleCallback)
    }
}

class MlhbdExtractor : ExtractorApi() {
    override val name = "MLHBD"
    override val mainUrl = "https://mlhbd.xyz"
    override val requiresReferer = true
    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        Extractor.extractAny(url, referer, callback, subtitleCallback)
    }
}

