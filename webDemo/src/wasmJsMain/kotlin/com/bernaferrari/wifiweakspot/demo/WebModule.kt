package com.bernaferrari.wifiweakspot.demo

import com.bernaferrari.wifiweakspot.core.export.ExportManager
import com.bernaferrari.wifiweakspot.core.platform.PlatformActions
import com.bernaferrari.wifiweakspot.core.platform.PlatformTheme
import org.koin.dsl.module

val webModule = module {
    includes(simulationModule)
    single<ExportManager> {
        object : ExportManager {
            override suspend fun exportCsv(lines: List<String>, fileName: String, chooserTitle: String) = Unit
        }
    }
    single<PlatformActions> { WebPlatformActions() }
    single<PlatformTheme> { WebPlatformTheme() }
}
