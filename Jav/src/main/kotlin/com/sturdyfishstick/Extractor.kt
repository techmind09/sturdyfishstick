package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.extractors.DoodLaExtractor
import com.lagradost.cloudstream3.extractors.StreamTape
import com.lagradost.cloudstream3.extractors.Voe
import com.lagradost.cloudstream3.utils.*

class StreamVOE : Voe() {
    override val name = "StreamVOE"
    override val mainUrl = "https://voe.sx"
}

class StreamST : StreamTape() {
    override var name = "StreamST"
    override var mainUrl = "https://streamtape.com"
}

class StreamDood : DoodLaExtractor() {
    override var name = "DoodStream"
    override var mainUrl = "https://doodstream.com"
}

class EmbedOrigin : ExtractorApi() {
    override val name = "EmbedOrigin"
    override val mainUrl = "https://embedorigin.cc"
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val headers = mapOf(
            "Referer" to (referer ?: "$mainUrl/"),
            "User-Agent" to USER_AGENT
        )
        val res = app.get(url, headers = headers).text

        val unpacked = getAndUnpack(res)
        val sourceText = if (unpacked.isNotBlank()) unpacked else res

        val m3u8Url = Regex("""["'](https?://[^"']+\.m3u8[^"']*)["']""")
            .find(sourceText)?.groupValues?.get(1)

        if (!m3u8Url.isNullOrBlank()) {
            M3u8Helper.generateM3u8(
                name,
                m3u8Url,
                referer = "$mainUrl/",
                headers = headers
            ).forEach(callback)
            return
        }

        val mp4Url = Regex("""["'](https?://[^"']+\.mp4[^"']*)["']""")
            .find(sourceText)?.groupValues?.get(1)

        if (!mp4Url.isNullOrBlank()) {
            callback.invoke(
                newExtractorLink(
                    source = name,
                    name = name,
                    url = mp4Url,
                    type = ExtractorLinkType.VIDEO
                ) {
                    this.referer = "$mainUrl/"
                    this.quality = Qualities.Unknown.value
                }
            )
        }
    }
}

class Vidara : ExtractorApi() {
    override val name = "StreamVS"
    override val mainUrl = "https://vidara.so"
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val headers = mapOf(
            "Referer" to (referer ?: "$mainUrl/"),
            "User-Agent" to USER_AGENT
        )
        val res = app.get(url, headers = headers).text
        val unpacked = getAndUnpack(res)
        val sourceText = if (unpacked.isNotBlank()) unpacked else res

        val m3u8Url = Regex("""["'](https?://[^"']+\.m3u8[^"']*)["']""")
            .find(sourceText)?.groupValues?.get(1)

        if (!m3u8Url.isNullOrBlank()) {
            M3u8Helper.generateM3u8(
                name,
                m3u8Url,
                referer = "$mainUrl/",
                headers = headers
            ).forEach(callback)
            return
        }

        val mp4Url = Regex("""["'](https?://[^"']+\.mp4[^"']*)["']""")
            .find(sourceText)?.groupValues?.get(1)

        if (!mp4Url.isNullOrBlank()) {
            callback.invoke(
                newExtractorLink(
                    source = name,
                    name = name,
                    url = mp4Url,
                    type = ExtractorLinkType.VIDEO
                ) {
                    this.referer = "$mainUrl/"
                    this.quality = Qualities.Unknown.value
                }
            )
        }
    }
}

