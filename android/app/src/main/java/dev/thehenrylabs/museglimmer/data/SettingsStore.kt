package dev.thehenrylabs.museglimmer.data

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(seededTunnelUrl: String): AppSettings {
        val cleanSeed = normalizeBaseUrl(seededTunnelUrl)
        val hasOverride = prefs.getBoolean(KEY_TUNNEL_OVERRIDDEN, false)
        val savedUrl = prefs.getString(KEY_TUNNEL_URL, null)
        val effectiveUrl = when {
            hasOverride -> savedUrl.orEmpty()
            !savedUrl.isNullOrBlank() -> savedUrl
            else -> cleanSeed
        }

        return AppSettings(
            tunnelUrl = effectiveUrl,
            seededTunnelUrl = cleanSeed,
            sampling = SamplingConfig(
                modelAlias = prefs.getString(KEY_MODEL_ALIAS, DEFAULT_MODEL_ALIAS) ?: DEFAULT_MODEL_ALIAS,
                temperature = prefs.getFloat(KEY_TEMPERATURE, DEFAULT_TEMPERATURE),
                topP = prefs.getFloat(KEY_TOP_P, DEFAULT_TOP_P),
                topK = prefs.getInt(KEY_TOP_K, DEFAULT_TOP_K),
                maxTokens = prefs.getInt(KEY_MAX_TOKENS, DEFAULT_MAX_TOKENS),
                reasoningEffort = ReasoningEffort.fromWire(
                    prefs.getString(KEY_REASONING_EFFORT, ReasoningEffort.MEDIUM.wireValue)
                ),
            ),
        )
    }

    fun saveTunnelUrl(url: String) {
        prefs.edit()
            .putString(KEY_TUNNEL_URL, normalizeBaseUrl(url))
            .putBoolean(KEY_TUNNEL_OVERRIDDEN, true)
            .apply()
    }

    fun resetTunnelUrl(seededTunnelUrl: String): String {
        val clean = normalizeBaseUrl(seededTunnelUrl)
        prefs.edit()
            .remove(KEY_TUNNEL_URL)
            .putBoolean(KEY_TUNNEL_OVERRIDDEN, false)
            .apply()
        return clean
    }

    fun saveSampling(config: SamplingConfig) {
        prefs.edit()
            .putString(KEY_MODEL_ALIAS, config.modelAlias.trim().ifBlank { DEFAULT_MODEL_ALIAS })
            .putFloat(KEY_TEMPERATURE, config.temperature)
            .putFloat(KEY_TOP_P, config.topP)
            .putInt(KEY_TOP_K, config.topK)
            .putInt(KEY_MAX_TOKENS, config.maxTokens)
            .putString(KEY_REASONING_EFFORT, config.reasoningEffort.wireValue)
            .apply()
    }

    fun saveReasoningEffort(effort: ReasoningEffort) {
        prefs.edit().putString(KEY_REASONING_EFFORT, effort.wireValue).apply()
    }

    companion object {
        private const val PREFS_NAME = "muse_glimmer_settings"
        private const val KEY_TUNNEL_URL = "tunnel_url"
        private const val KEY_TUNNEL_OVERRIDDEN = "tunnel_overridden"
        private const val KEY_MODEL_ALIAS = "model_alias"
        private const val KEY_TEMPERATURE = "temperature"
        private const val KEY_TOP_P = "top_p"
        private const val KEY_TOP_K = "top_k"
        private const val KEY_MAX_TOKENS = "max_tokens"
        private const val KEY_REASONING_EFFORT = "reasoning_effort"

        const val DEFAULT_MODEL_ALIAS = "muse-glimmer-1.5-30b"
        const val DEFAULT_TEMPERATURE = 1.0f
        const val DEFAULT_TOP_P = 0.95f
        const val DEFAULT_TOP_K = 64
        const val DEFAULT_MAX_TOKENS = 1024

        fun normalizeBaseUrl(raw: String): String {
            return raw.trim().trimEnd('/').removeSuffix("/v1").trimEnd('/')
        }
    }
}
