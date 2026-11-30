package com.sturdyfishstick

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.extractors.DoodLaExtractor
import com.lagradost.cloudstream3.extractors.StreamTape
import com.lagradost.cloudstream3.extractors.Voe
import com.lagradost.cloudstream3.utils.*

// Built-in extractors (agar site mirror domain use kare toh yahan mainUrl change kar dena)
class StreamVOE : Voe() {
    override val name = "StreamVOE"
    override val mainUrl = "https://voe.sx"
}

class StreamST : StreamTape() {
    override val name = "StreamST"
    override val mainUrl = "https://streamtape.com"
}

class StreamDood : DoodLaExtractor() {
    override val name = "DoodStream"
    override var mainUrl = "https://doodstream.com"
}

// Custom Extractor: embedorigin.cc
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

        // Packed JS (eval(function(p,a,c,k,e,d)...)) unpack karo agar present ho
        val unpacked = getAndUnpack(res)
        val sourceText = if (unpacked.isNotBlank()) unpacked else res

        // HLS (.m3u8) link dhoondo
        val m3u8Regex = Regex("""["'](https?://[^"']+\.m3u8[^"']*)["']""")
        val m3u8Url = m3u8Regex.find(sourceText)?.groupValues?.get(1)

        if (!m3u8Url.isNullOrBlank()) {
            M3u8Helper.generateM3u8(
                name,
                m3u8Url,
                referer = "$mainUrl/",
                headers = headers
            ).forEach(callback)
            return
        }

        // Fallback: direct .mp4 link
        val mp4Regex = Regex("""["'](https?://[^"']+\.mp4[^"']*)["']""")
        val mp4Url = mp4Regex.find(sourceText)?.groupValues?.get(1)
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

// Custom Extractor: vidara.so (StreamVS)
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

        // 1. Direct m3u8 check (file:"..." / sources:[{file:"..."}])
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

        // 2. Fallback: direct mp4 check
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
