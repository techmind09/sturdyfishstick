package com.sturdyfishstick

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class MlhbdPlugin : Plugin() {
    override fun load(context: Context) {
        // Main provider register
        registerMainAPI(MlhbdProvider())

        // Custom extractor register (loadExtractor ke through direct call hoga)
        registerExtractorAPI(MlhbdExtractor())
    }
}

