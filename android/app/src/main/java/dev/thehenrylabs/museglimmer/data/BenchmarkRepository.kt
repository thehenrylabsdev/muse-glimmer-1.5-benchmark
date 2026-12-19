package dev.thehenrylabs.museglimmer.data

import android.content.Context
import kotlinx.serialization.json.Json

class BenchmarkRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun loadSummary(): BenchmarkSummary {
        return try {
            val raw = context.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
            if (raw.isBlank()) {
                BenchmarkSummary()
            } else {
                json.decodeFromString(BenchmarkSummary.serializer(), raw)
            }
        } catch (_: Exception) {
            BenchmarkSummary()
        }
    }

    companion object {
        private const val ASSET_NAME = "benchmark_summary.json"
    }
}
