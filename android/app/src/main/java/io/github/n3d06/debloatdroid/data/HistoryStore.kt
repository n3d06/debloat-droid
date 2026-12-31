package io.github.n3d06.debloatdroid.data

import io.github.n3d06.debloatdroid.core.RunMode
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

data class HistoryApp(val packageName: String, val label: String)

/** What one run changed. [time] identifies it. */
data class HistoryBatch(val time: Long, val mode: RunMode, val apps: List<HistoryApp>)

/** Newest first. Not thread safe: use from one coroutine at a time. */
class HistoryStore(private val file: File) {

    fun load(): List<HistoryBatch> = try {
        decodeHistory(file.readText())
    } catch (_: IOException) { // nothing saved yet
        emptyList()
    }

    fun save(history: List<HistoryBatch>) {
        try {
            val temporary = File(file.path + ".tmp")
            temporary.writeText(encodeHistory(history))
            temporary.renameTo(file)
        } catch (_: IOException) { // a full disk must not stop the run itself
        }
    }
}

private const val MAX_BATCHES = 200

/** Replaces the batch with the same time, or adds it on top. */
internal fun List<HistoryBatch>.with(batch: HistoryBatch): List<HistoryBatch> =
    (listOf(batch) + filter { it.time != batch.time }).take(MAX_BATCHES)

internal fun encodeHistory(history: List<HistoryBatch>): String = JSONArray(
    history.map { batch ->
        JSONObject()
            .put("time", batch.time)
            .put("mode", batch.mode.name)
            .put("apps", JSONArray(batch.apps.map { JSONObject().put("package", it.packageName).put("label", it.label) }))
    },
).toString()

internal fun decodeHistory(text: String): List<HistoryBatch> = try {
    JSONArray(text).objects().map { batch ->
        HistoryBatch(
            time = batch.getLong("time"),
            mode = RunMode.valueOf(batch.getString("mode")),
            apps = batch.getJSONArray("apps").objects()
                .map { HistoryApp(it.getString("package"), it.getString("label")) },
        )
    }
} catch (_: JSONException) {
    emptyList()
} catch (_: IllegalArgumentException) { // a mode from a newer version
    emptyList()
}

internal fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
