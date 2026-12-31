package io.github.n3d06.saca.data

import io.github.n3d06.saca.core.AppEntry
import io.github.n3d06.saca.core.AppStatus
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val FORMAT = "saca-removed-apps"

/** The removed and disabled apps of this phone, to apply again after a reset or on another phone. */
fun encodeBackup(apps: List<AppEntry>): String {
    val changed = apps.filter { it.status != AppStatus.ENABLED }.map {
        JSONObject()
            .put("package", it.packageName)
            .put("label", it.label)
            .put("status", it.status.name.lowercase())
    }
    return JSONObject().put("format", FORMAT).put("version", 1).put("apps", JSONArray(changed)).toString(2)
}

/** Package names in a backup, or null when [text] is not one. */
fun decodeBackup(text: String): Set<String>? = try {
    val root = JSONObject(text)
    if (root.optString("format") != FORMAT) {
        null
    } else {
        root.getJSONArray("apps").objects().mapTo(LinkedHashSet()) { it.getString("package") }
    }
} catch (_: JSONException) {
    null
}
