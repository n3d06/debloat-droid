package io.github.n3d06.debloatdroid.packages

/** Removing these commonly breaks the device: boot loops, no UI, no calls or network. */
private val CRITICAL_PACKAGES = setOf(
    // Same list as the web version (app/page.js)
    "android",
    "com.android.systemui",
    "com.android.settings",
    "com.android.phone",
    "com.android.server.telecom",
    "com.android.bluetooth",
    "com.android.nfc",
    "com.android.shell",
    "com.android.packageinstaller",
    "com.google.android.packageinstaller",
    "com.android.permissioncontroller",
    "com.google.android.permissioncontroller",
    "com.google.android.gms",
    "com.google.android.gsf",
    "com.android.vending",
    "com.android.webview",
    "com.google.android.webview",

    // Android modules
    "com.google.android.bluetooth",
    "com.google.android.providers.media.module",
    "com.android.externalstorage",
    "com.android.keychain",
    "com.android.location.fused",
    "com.android.carrierconfig",
    "com.android.networkstack",
    "com.google.android.networkstack",
    "com.android.networkstack.tethering",
    "com.google.android.networkstack.tethering",
    "com.android.wifi.resources",
    "com.google.android.wifi.resources",
    "com.android.connectivity.resources",
    "com.google.android.connectivity.resources",
    "android.ext.services",
    "com.google.android.ext.services",

    // Launchers
    "com.android.launcher",
    "com.android.launcher3",
    "com.google.android.apps.nexuslauncher",
    "com.miui.home",
    "com.mi.android.globallauncher",
    "com.sec.android.app.launcher",
    "com.oppo.launcher",
    "net.oneplus.launcher",
    "com.bbk.launcher2",
    "com.huawei.android.launcher",

    // Xiaomi
    "com.miui.securitycenter",
    "com.xiaomi.finddevice",
    "com.miui.packageinstaller",

    // Calls
    "com.android.incallui",
    "com.samsung.android.incallui",
    "com.sec.imsservice",
)

internal fun isKnownCritical(packageName: String): Boolean =
    packageName in CRITICAL_PACKAGES || packageName.startsWith("com.android.providers.")
