package com.sturdyfishstick

import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.BasePlugin

@CloudstreamPlugin
class Plugin: BasePlugin() {
    override fun load() {
    registerMainAPI(JavSubbedProvider())
    registerMainAPI(JavtifulProvider())
    registerExtractorAPI(StreamVOE())
    registerExtractorAPI(StreamST())
    registerExtractorAPI(StreamDood())
    registerExtractorAPI(EmbedOrigin())
    registerExtractorAPI(Vidara())
 }
}
