package com.sturdyfishstick

import com.hungrysturdy.extractors.Extractor
import com.lagradost.cloudstream3.plugins.BasePlugin
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin

@CloudstreamPlugin
class Plugin : BasePlugin() {
    override fun load() {
        registerMainAPI(MlbdProvider())
        registerExtractorAPI(BuzzheavierExtractor())
        registerExtractorAPI(GoFileExtractor())
        registerExtractorAPI(VikingFileExtractor())
        registerExtractorAPI(PixeldrainExtractor())
        registerExtractorAPI(XCloudExtractor())
        registerExtractorAPI(DlDokanExtractor())
    }
}

