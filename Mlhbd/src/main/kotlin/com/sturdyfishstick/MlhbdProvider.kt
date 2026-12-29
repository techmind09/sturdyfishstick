package com.sturdyfishstick

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class MlhbdProvider : MainAPI() {
    override var mainUrl = "https://mlhbd.xyz"
    override var name = "MLHBD"
    override val hasMainPage = true
    override var lang = "hi"
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(
        TvType.Movie,
        TvType.TvSeries,
        TvType.NSFW
    )

    private val extractor = MlhbdExtractor()

    override val mainPage = mainPageOf(
        "$mainUrl/movies/page/" to "Latest Movies",
        "$mainUrl/genre/ullu-orginal/page/" to "ULLU Originals",
        "$mainUrl/genre/hindi/page/" to "Hindi",
        "$mainUrl/genre/hindi-dubbbed/page/" to "Hindi Dubbed",
        "$mainUrl/genre/bangla/page/" to "Bangla",
        "$mainUrl/genre/bangla-dubbed/page/" to "Bangla Dubbed",
        "$mainUrl/genre/filipino/page/" to "Filipino",
        "$mainUrl/genre/english/page/" to "English",
        "$mainUrl/genre/18-adult/page/" to "18+ Adults"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page == 1) {
            request.data.replace("page/", "")
        } else {
            "${request.data}$page/"
        }
        val document = app.get(url).document
        val home = document.select("article.item").mapNotNull { it.toSearchResult() }
        return newHomePageResponse(request.name, home)
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val title = this.selectFirst("h3 a")?.text()
            ?: this.selectFirst("h3.title")?.text()
            ?: this.selectFirst(".poster img")?.attr("alt")
            ?: return null

        val href = fixUrlNull(
            this.selectFirst("h3 a")?.attr("href")
                ?: this.selectFirst(".poster a")?.attr("href")
                ?: this.selectFirst(".image a")?.attr("href")
        ) ?: return null

        val posterUrl = fixUrlNull(
            this.selectFirst(".poster img")?.attr("src")
                ?: this.selectFirst(".image img")?.attr("src")
        )

        val quality = this.selectFirst(".mepo span.quality")?.text()?.trim()
        val typeText = this.selectFirst("span.ttype2, span.item_type")?.text()?.lowercase()
        val isSeries = typeText?.contains("series") == true || href.contains("/tvshows/")

        return if (isSeries) {
            newTvSeriesSearchResponse(title, href, TvType.TvSeries) {
                this.posterUrl = posterUrl
                if (!quality.isNullOrBlank()) addQuality(quality)
            }
        } else {
            newMovieSearchResponse(title, href, TvType.Movie) {
                this.posterUrl = posterUrl
                if (!quality.isNullOrBlank()) addQuality(quality)
            }
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val document = app.get("$mainUrl/?s=$query").document
        return document.select("div.result-item, article.item").mapNotNull { el ->
            val title = el.selectFirst(".details .title a, h3 a")?.text() ?: return@mapNotNull null
            val href = fixUrlNull(el.selectFirst(".details .title a, h3 a")?.attr("href")) ?: return@mapNotNull null
            val posterUrl = fixUrlNull(el.selectFirst(".image img, .poster img")?.attr("src"))
            val isSeries = href.contains("/tvshows/") || el.selectFirst(".tvshows") != null

            if (isSeries) {
                newTvSeriesSearchResponse(title, href, TvType.TvSeries) {
                    this.posterUrl = posterUrl
                }
            } else {
                newMovieSearchResponse(title, href, TvType.Movie) {
                    this.posterUrl = posterUrl
                }
            }
        }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url).document

        val title = document.selectFirst("div.sheader .data h1")?.text()?.trim() ?: return null
        val poster = fixUrlNull(document.selectFirst("div.sheader .poster img")?.attr("src"))
        val tags = document.select("div.sgeneros a").map { it.text() }

        val dateText = document.selectFirst("div.extra span.date")?.text()
        val year = Regex("""(\d{4})""").find(dateText ?: "")?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("""\((\d{4})\)""").find(title)?.groupValues?.get(1)?.toIntOrNull()

        val duration = document.selectFirst("div.extra span.runtime")?.text()
            ?.filter { it.isDigit() }?.toIntOrNull()

        val recommendations = document.select("#single_relacionados article").mapNotNull { rec ->
            val recHref = fixUrlNull(rec.selectFirst("a")?.attr("href")) ?: return@mapNotNull null
            val recImg = rec.selectFirst("img")
            val recTitle = recImg?.attr("alt") ?: "Similar"
            val recPoster = fixUrlNull(recImg?.attr("src"))
            newMovieSearchResponse(recTitle, recHref, TvType.Movie) {
                this.posterUrl = recPoster
            }
        }

        val iframeSrc = fixUrlNull(document.selectFirst(".dldokan-player-frame iframe")?.attr("src"))
        val dldokanEpButtons = document.select(".dldokan-eps-track button.dldokan-ep")

        val downloadLinks = document.select("td.download-action").mapNotNull { td ->
            fixUrlNull(td.selectFirst("a")?.attr("href"))
        }

        val isSeries = url.contains("/tvshows/") || dldokanEpButtons.isNotEmpty()

        return if (isSeries) {
            val episodes = if (dldokanEpButtons.isNotEmpty() && iframeSrc != null) {
                val baseIframe = iframeSrc.substringBefore("&ep=")
                dldokanEpButtons.mapIndexed { index, btn ->
                    val epNum = btn.text().filter { it.isDigit() }.toIntOrNull() ?: (index + 1)
                    newEpisode("$baseIframe&ep=$index") {
                        this.name = "Episode $epNum"
                        this.episode = epNum
                    }
                }
            } else {
                document.select("#seasons ul.episodios li").mapNotNull { ep ->
                    val epHref = fixUrlNull(ep.selectFirst("a")?.attr("href")) ?: return@mapNotNull null
                    val epTitle = ep.selectFirst(".episodiotitle a")?.text() ?: "Episode"
                    newEpisode(epHref) {
                        this.name = epTitle
                    }
                }
            }

            newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
                this.posterUrl = poster
                this.year = year
                this.duration = duration
                this.tags = tags
                this.recommendations = recommendations
            }
        } else {
            val dataPayload = buildList {
                if (iframeSrc != null) add(iframeSrc)
                addAll(downloadLinks)
            }.joinToString("\n").ifBlank { url }

            newMovieLoadResponse(title, url, TvType.Movie, dataPayload) {
                this.posterUrl = poster
                this.year = year
                this.duration = duration
                this.tags = tags
                this.recommendations = recommendations
            }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val urls = data.lines().map { it.trim() }.filter { it.startsWith("http") }.distinct()
        var found = false

        for (targetUrl in urls) {
            runCatching<Unit> {
                extractor.getUrl(targetUrl, mainUrl, subtitleCallback) { link: ExtractorLink ->
                    found = true
                    callback.invoke(link)
                }
            }
        }
        return found
    }
}

