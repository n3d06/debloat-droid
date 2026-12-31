package io.github.n3d06.debloatdroid.packages

import androidx.annotation.StringRes
import io.github.n3d06.debloatdroid.R
import io.github.n3d06.debloatdroid.core.JunkInfo

/*
 * Preinstalled ad, tracking, app-pushing and promotional packages. Selected and described for this
 * app, then cross-checked against the community lists of Universal Android Debloater NG and
 * MuntashirAkon/android-debloat-list, which both rate them as fine to remove. Those lists are GPL
 * and AGPL, so do not copy their data or text here.
 *
 * Only a suggestion to the user: keep out anything other system features depend on.
 */
private val JUNK: Map<String, JunkInfo> = buildMap {
    fun group(@StringRes description: Int, vararg packages: String, losesFeature: Boolean = false) {
        val info = JunkInfo(description, losesFeature)
        packages.forEach { put(it, info) }
    }
    group(
        R.string.junk_fb,
        "com.facebook.appmanager",
        "com.facebook.services",
        "com.facebook.system",
    )
    group(
        R.string.junk_netflix,
        "com.netflix.partner.activation",
    )
    group(
        R.string.junk_installer,
        "com.digitalturbine.toolbar",
        "com.samsung.android.app.omcagent",
        "com.samsung.android.mapsagent",
        "com.samsung.preloadapp",
    )
    group(
        R.string.junk_ads,
        "com.miui.msa.global",
        "com.miui.systemAdSolution",
        "com.opos.ads",
        "com.opos.cs",
    )
    group(
        R.string.junk_telemetry,
        "com.heytap.habit.analysis",
        "com.huawei.bd",
        "com.miui.analytics",
        "com.miui.spock",
        "com.oplus.statistics.rom",
        "com.samsung.android.knox.analytics.uploader",
        "com.samsung.attribution",
        "com.samsung.logwriter",
        "com.sec.android.CcInfo",
        "com.transsion.statisticalsales",
        "com.transsion.trancare",
        "com.xiaomi.security.onetrack",
        "net.oneplus.odm",
        "net.oneplus.odm.provider",
    )
    group(
        R.string.junk_personal,
        "com.samsung.android.rubin.app",
        losesFeature = true,
    )
    group(
        R.string.junk_lockscreen,
        "com.heytap.pictorial",
        "com.miui.android.fashiongallery",
        "com.transsion.magazineservice.hios",
        "com.transsion.magazineservice.xos",
        "com.vivo.magazine",
    )
    group(
        R.string.junk_feedback,
        "com.miui.bugreport",
        "com.miui.miservice",
    )
    group(
        R.string.junk_yellowpage,
        "com.miui.yellowpage",
        losesFeature = true,
    )
    group(
        R.string.junk_quickapps,
        "com.miui.hybrid",
        "com.miui.hybrid.accessory",
        "com.nearme.instant.platform",
    )
    group(
        R.string.junk_browser,
        "com.heytap.browser",
        "com.mi.globalbrowser",
        "com.vivo.browser",
        losesFeature = true,
    )
    group(
        R.string.junk_feed,
        "com.mi.android.globalminusscreen",
        "com.mi.globalminusscreen",
        "com.miui.newhome",
        "com.samsung.android.app.spage",
        losesFeature = true,
    )
    group(
        R.string.junk_games,
        "com.nearme.gamecenter",
        "com.xiaomi.gamecenter",
        "com.xiaomi.glgm",
    )
    group(
        R.string.junk_store,
        "com.heytap.market",
        "com.vivo.appstore",
        "com.xiaomi.mipicks",
        losesFeature = true,
    )
    group(
        R.string.junk_video,
        "com.miui.videoplayer",
        losesFeature = true,
    )
    group(
        R.string.junk_shop,
        "com.realmestore.app",
        "com.transsion.tecnospot",
    )
    group(
        R.string.junk_tips,
        "com.samsung.android.app.tips",
    )
    group(
        R.string.junk_ar,
        "com.samsung.android.aremoji",
        "com.samsung.android.arzone",
        losesFeature = true,
    )
    group(
        R.string.junk_bixby,
        "com.samsung.android.bixby.agent",
        "com.samsung.android.bixby.wakeup",
        losesFeature = true,
    )
    group(
        R.string.junk_kids,
        "com.samsung.android.kidsinstaller",
        losesFeature = true,
    )
    group(
        R.string.junk_assistant,
        "com.transsion.aivoiceassistant",
        losesFeature = true,
    )
}

/** Services that install sponsored apps, with a different suffix per carrier or brand. */
private val INSTALLER_PREFIXES = listOf("com.aura.oobe.", "com.dti.", "com.ironsource.appcloud.oobe")
private val INSTALLER = JunkInfo(R.string.junk_installer, losesFeature = false)

internal fun junkInfo(packageName: String): JunkInfo? =
    JUNK[packageName] ?: INSTALLER.takeIf { INSTALLER_PREFIXES.any(packageName::startsWith) }
