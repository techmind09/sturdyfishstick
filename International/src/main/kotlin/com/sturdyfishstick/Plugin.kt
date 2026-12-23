package com.sturdyfishstick

import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin
import android.content.Context

@CloudstreamPlugin
class Plugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(WatchPorn())
        registerMainAPI(ThePornBangProvider())
        registerMainAPI(TaboodaddyProvider())
        registerMainAPI(BrazzPW())
        registerMainAPI(PornHd3xProvider())
        registerMainAPI(FullVideosProvider())
    }
}
