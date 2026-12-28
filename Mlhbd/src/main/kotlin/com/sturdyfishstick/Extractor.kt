package com.sturdyfishstick

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URI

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

    suspend fun extractAny(
        url: String,
        referer: String? = null,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit = {}
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return

        val host = runCatching { URI(cleanUrl).host.orEmpty().lowercase() }.getOrDefault("")
        val headers = buildHeaders(referer ?: cleanUrl)

        when {
            host.contains("pixeldrain.") -> extractPixeldrain(cleanUrl, headers, callback)
            host.contains("gofile.") -> extractGoFile(cleanUrl, headers, callback)
            host.contains("buzzheavier.") -> extractBuzzheavier(cleanUrl, headers, callback)
            host.contains("vikingfile.") -> extractVikingFile(cleanUrl, headers, callback)
            host.contains("xcloud") -> extractXCloud(cleanUrl, headers, callback, subtitleCallback)
            host.contains("filepress.") || host.contains("filebee.") ->
                extractFilePress(cleanUrl, headers, callback, subtitleCallback)
            host.contains("dldokan.") -> extractDlDokan(cleanUrl, headers, callback, subtitleCallback)
            else -> extractGenericHtml(cleanUrl, headers, callback, subtitleCallback)
        }
    }

    suspend fun extractDlDokan(
        url: String,
        headers: Map<String, String> = buildHeaders(url),
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit = {}
    ) {
        val res = runCatching { app.get(url, headers = headers) }.getOrNull() ?: return
        val html = res.text
        val doc = Jsoup.parse(html, url)

        doc.select("a.download-btn-action[href], a.btn[href], a#mainDownloadBtn[href]").forEach { el ->
            val href = el.attr("abs:href").ifBlank { el.attr("href") }.trim()
            if (href.isBlank() || href.startsWith("javascript:") || href.contains("t.me/")) return@forEach

            val label = el.text().trim().ifBlank { "DL Dokan" }
            when {
                href.contains("r2.dev") -> emitLink(callback, "DLDokan R2 Direct", href, url, Qualities.Unknown.value)
                href.contains("r2.cloudflarestorage.com") -> emitLink(callback, "DLDokan 1-Click", href, url, Qualities.Unknown.value)
                href.contains("buzzheavier.") -> extractBuzzheavier(href, headers, callback)
                href.contains("gofile.") -> extractGoFile(href, headers, callback)
                href.contains("vikingfile.") -> extractVikingFile(href, headers, callback)
                href.contains("pixeldrain.") -> extractPixeldrain(href, headers, callback)
                href.contains("xcloud") -> extractXCloud(href, headers, callback, subtitleCallback)
                else -> emitLink(callback, "DLDokan - $label", href, url, Qualities.Unknown.value)
            }
        }

        extractJsonDObject(html)?.let { d ->
            val provider = d.optString("label", "Mirror").ifBlank { "Mirror" }
            val readyUrl = d.optString("readyUrl").trim()
            if (readyUrl.isNotBlank()) {
                emitLink(callback, provider, readyUrl, url, Qualities.Unknown.value)
            }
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
                quality = Qualities.Unknown.value
            )
        }
        if (readyAlt.isNotBlank() && readyAlt != readyUrl) {
            emitLink(callback, "GoFile Page", readyAlt, url, Qualities.Unknown.value)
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
        val html = runCatching { app.get(url, headers = headers).text }.getOrNull() ?: return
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
            val apiUrl = "$origin/api/file/$fileId"
            emitLink(callback, "Pixeldrain", apiUrl, url, Qualities.Unknown.value)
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

        val quality = when {
            html.contains("1080p", ignoreCase = true) -> Qualities.P1080.value
            html.contains("720p", ignoreCase = true) || html.contains("1280 x 720") -> Qualities.P720.value
            html.contains("480p", ignoreCase = true) -> Qualities.P480.value
            else -> Qualities.Unknown.value
        }

        doc.select("div.vd a[href]").forEach { a ->
            val href = a.attr("abs:href").ifBlank { a.attr("href") }.trim()
            val text = a.text().trim()
            if (href.isBlank()) return@forEach

            when {
                text.contains("Subtitle", ignoreCase = true) || href.contains("/subtitle_") -> {
                    subtitleCallback.invoke(SubtitleFile("English", href))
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

    private suspend fun extractFilePress(
        url: String,
        headers: Map<String, String>,
        callback: (ExtractorLink) -> Unit,
        subtitleCallback: (SubtitleFile) -> Unit
    ) {
        val html = runCatching { app.get(url, headers = headers).text }.getOrNull() ?: return
        extractDirectMedia(html, url, "FilePress", callback, subtitleCallback)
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
            val isHls = mediaUrl.contains(".m3u8", ignoreCase = true)
            emitLink(callback, label, mediaUrl, referer, Qualities.Unknown.value, isM3u8 = isHls)
        }
        SUBTITLE_REGEX.findAll(html).map { it.value.replace("\\/", "/") }.distinct().forEach { subUrl ->
            subtitleCallback.invoke(SubtitleFile("Sub", subUrl))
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
        isM3u8: Boolean = false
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
            this.headers = buildHeaders(referer)
        }
        callback.invoke(link)
    }

    fun buildHeaders(referer: String): Map<String, String> = mapOf(
        "User-Agent" to USER_AGENT,
        "Referer" to referer,
        "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    )
}

class BuzzheavierExtractor : ExtractorApi() {
    override val name = "Buzzheavier"
    override val mainUrl = "https://buzzheavier.com"
    override val requiresReferer = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val out = mutableListOf<ExtractorLink>()
        Extractor.extractBuzzheavier(url, Extractor.buildHeaders(referer ?: url)) { out.add(it) }
        out.forEach(callback)
        return out.isNotEmpty()
    }
}

class GoFileExtractor : ExtractorApi() {
    override val name = "GoFile"
    override val mainUrl = "https://gofile.io"
    override val requiresReferer = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val out = mutableListOf<ExtractorLink>()
        Extractor.extractGoFile(url, Extractor.buildHeaders(referer ?: url)) { out.add(it) }
        out.forEach(callback)
        return out.isNotEmpty()
    }
}

class VikingFileExtractor : ExtractorApi() {
    override val name = "VikingFile"
    override val mainUrl = "https://vikingfile.com"
    override val requiresReferer = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val out = mutableListOf<ExtractorLink>()
        Extractor.extractVikingFile(url, Extractor.buildHeaders(referer ?: url)) { out.add(it) }
        out.forEach(callback)
        return out.isNotEmpty()
    }
}

class PixeldrainExtractor : ExtractorApi() {
    override val name = "Pixeldrain"
    override val mainUrl = "https://pixeldrain.com"
    override val requiresReferer = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val out = mutableListOf<ExtractorLink>()
        Extractor.extractPixeldrain(url, Extractor.buildHeaders(referer ?: url)) { out.add(it) }
        out.forEach(callback)
        return out.isNotEmpty()
    }
}

class XCloudExtractor : ExtractorApi() {
    override val name = "xCloud"
    override val mainUrl = "https://xcloud.example"
    override val requiresReferer = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val out = mutableListOf<ExtractorLink>()
        Extractor.extractXCloud(url, Extractor.buildHeaders(referer ?: url), { out.add(it) }, subtitleCallback)
        out.forEach(callback)
        return out.isNotEmpty()
    }
}

class DlDokanExtractor : ExtractorApi() {
    override val name = "DLDokan"
    override val mainUrl = "https://dldokan.example"
    override val requiresReferer = false
    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val out = mutableListOf<ExtractorLink>()
        Extractor.extractDlDokan(url, Extractor.buildHeaders(referer ?: url), { out.add(it) }, subtitleCallback)
        out.forEach(callback)
        return out.isNotEmpty()
    }
}

