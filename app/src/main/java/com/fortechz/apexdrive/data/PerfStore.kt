package com.fortechz.apexdrive.data

import com.fortechz.apexdrive.tracking.PerfRun
import com.fortechz.apexdrive.tracking.PerfTest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Saved 0–100 runs. Kept in the settings file, not the Room database: the database is
 * rebuilt from scratch on a schema change, which would wipe the trip and fuel logs.
 * Holds the latest [MAX_RUNS] runs plus each test's best, which is never dropped.
 */
class PerfStore(private val settings: Settings) {
    private val _runs = MutableStateFlow(load(KEY_RUNS))
    val runs: StateFlow<List<PerfRun>> = _runs.asStateFlow()

    private val _bests = MutableStateFlow(load(KEY_BESTS).associateBy { it.test })
    val bests: StateFlow<Map<PerfTest, PerfRun>> = _bests.asStateFlow()

    @Synchronized
    fun add(run: PerfRun) {
        _runs.value = (listOf(run) + _runs.value).take(MAX_RUNS)
        val best = _bests.value[run.test]
        if (best == null || run.timeMs < best.timeMs) _bests.value = _bests.value + (run.test to run)
        save()
    }

    @Synchronized
    fun delete(run: PerfRun) {
        _runs.value = _runs.value - run
        if (_bests.value[run.test] == run) {
            val next = _runs.value.filter { it.test == run.test }.minByOrNull { it.timeMs }
            _bests.value = if (next != null) _bests.value + (run.test to next) else _bests.value - run.test
        }
        save()
    }

    @Synchronized
    fun clear() {
        _runs.value = emptyList()
        _bests.value = emptyMap()
        save()
    }

    private fun save() {
        settings.putString(KEY_RUNS, toJson(_runs.value))
        settings.putString(KEY_BESTS, toJson(_bests.value.values.toList()))
    }

    private fun toJson(list: List<PerfRun>): String = JSONArray().apply {
        list.forEach {
            put(JSONObject().put("t", it.test.name).put("at", it.at).put("ms", it.timeMs)
                .put("m", it.distanceM).put("v", it.endKmh))
        }
    }.toString()

    private fun load(key: String): List<PerfRun> = runCatching {
        val a = JSONArray(settings.getString(key) ?: return emptyList())
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val test = runCatching { PerfTest.valueOf(o.getString("t")) }.getOrNull() ?: return@mapNotNull null
            PerfRun(test, o.getLong("at"), o.getLong("ms"), o.getDouble("m"), o.getDouble("v"))
        }
    }.getOrDefault(emptyList())

    companion object {
        private const val KEY_RUNS = "perf_runs"
        private const val KEY_BESTS = "perf_bests"
        private const val MAX_RUNS = 30
    }
}
