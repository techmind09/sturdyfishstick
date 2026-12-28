version = 10

cloudstream {
    description = "HentaiFox - Watch Hentai Anime videos in HD 1080p/720p with Tags, Series, and Random"
    authors = listOf("sturdyfishstick")
    requiresResources = false

    /**
    * Status int as the following:
    * 0: Down
    * 1: Ok
    * 2: Slow
    * 3: Beta only
    * */
    status = 1 // will be 3 if unspecified

    // List of video source types. Users are able to filter for extensions in a given category.
    // You can find a list of available types here:
    // https://recloudstream.github.io/cloudstream/html/app/com.lagradost.cloudstream3/-tv-type/index.html
    tvTypes = listOf(
        "NSFW"
    )
    language = "en"

    iconUrl = "https://www.google.com/s2/favicons?sz=128&domain=hentaifox.tv"
}

android {
    defaultConfig {
        minSdk = 21
    }
}
