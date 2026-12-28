package com.sturdyfishstick

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class HentaiFoxPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(HentaiPlayProvider())
        registerMainAPI(HstreamProvider())
        registerMainAPI(HentaimamaProvider())
    }
}

