package io.github.n3d06.saca.packages

/**
 * Preinstalled ad, tracking, app-pushing and promotional packages. Only a suggestion to the user, so
 * keep out anything many people use on purpose or that other system features depend on.
 */
private val JUNK_PACKAGES = setOf(
    // Facebook background installers; the Facebook app itself is not listed
    "com.facebook.appmanager",
    "com.facebook.services",
    "com.facebook.system",
    "com.netflix.partner.activation",

    // Xiaomi, Redmi, POCO
    "com.miui.analytics",
    "com.miui.msa.global",
    "com.miui.systemAdSolution",
    "com.miui.android.fashiongallery",
    "com.miui.bugreport",
    "com.miui.miservice",
    "com.miui.yellowpage",
    "com.miui.hybrid",
    "com.miui.hybrid.accessory",
    "com.mi.globalbrowser",
    "com.mi.globalminusscreen",
    "com.xiaomi.glgm",
    "com.xiaomi.mipicks",

    // Samsung
    "com.samsung.android.app.spage",
    "com.samsung.android.app.tips",
    "com.samsung.android.arzone",
    "com.samsung.android.aremoji",
    "com.samsung.android.bixby.agent",
    "com.samsung.android.bixby.wakeup",
    "com.samsung.android.kidsinstaller",
    "com.samsung.android.rubin.app",
    "com.samsung.android.tvplus",
    "com.samsung.sree",

    // Oppo, Realme, OnePlus
    "com.heytap.browser",
    "com.heytap.market",
    "com.heytap.pictorial",
    "com.nearme.instant.platform",
    "com.opos.ads",
    "com.opos.cs",
    "com.realmecomm.app",
    "com.realmestore.app",

    // Vivo
    "com.vivo.appstore",
    "com.vivo.browser",
    "com.vivo.magazine",
)

/** Services that install sponsored apps, with a different suffix per carrier or brand. */
private val JUNK_PREFIXES = listOf("com.aura.oobe.", "com.dti.", "com.ironsource.appcloud.oobe")

internal fun isKnownJunk(packageName: String): Boolean =
    packageName in JUNK_PACKAGES || JUNK_PREFIXES.any(packageName::startsWith)
