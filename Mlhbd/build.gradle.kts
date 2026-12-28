version 10
cloudstream {
    description = "MLHBD - Watch Porn Movies with original high speed servers"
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

    iconUrl = "https://mlhbd.xyz/wp-content/uploads/2025/08/WhatsApp_Image_2025-08-02_at_22.10.33_09607a23-removebg-preview-1.png"
}

android {
    defaultConfig {
        minSdk = 21
    }
}
