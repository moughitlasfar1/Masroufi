package com.example.ui

import android.content.Context
import com.example.domain.AdaptiveHomeModule
import com.example.domain.ModuleOverrideMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight local-only store for [AdaptiveHomeEngine] Pin/Auto/Hide overrides
 * and rolling 7-day 1-Tap usage frequency. Preserves Room schema v6 untouched
 * and works identically on both Play and FOSS flavors.
 */
object AdaptiveHomePrefs {
    private const val PREFS_NAME = "masroufi_adaptive_home_prefs"
    private const val KEY_PREFIX_OVERRIDE = "override_"
    private const val KEY_ONE_TAP_TIMESTAMPS = "one_tap_timestamps_7d"
    private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L

    private val _overridesFlow = MutableStateFlow<Map<AdaptiveHomeModule, ModuleOverrideMode>>(emptyMap())
    val overridesFlow: StateFlow<Map<AdaptiveHomeModule, ModuleOverrideMode>> = _overridesFlow.asStateFlow()

    private val _oneTapCount7dFlow = MutableStateFlow(0)
    val oneTapCount7dFlow: StateFlow<Int> = _oneTapCount7dFlow.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureLoaded(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val loaded = buildMap {
                AdaptiveHomeModule.entries.forEach { module ->
                    val raw = prefs.getString("$KEY_PREFIX_OVERRIDE${module.name}", null)
                    val mode = raw?.let { runCatching { ModuleOverrideMode.valueOf(it) }.getOrNull() }
                        ?: ModuleOverrideMode.AUTO
                    put(module, mode)
                }
            }
            _overridesFlow.value = loaded
            _oneTapCount7dFlow.value = loadPrunedOneTapTimestamps(prefs, System.currentTimeMillis()).size
            initialized = true
        }
    }

    fun setModuleOverride(context: Context, module: AdaptiveHomeModule, mode: ModuleOverrideMode) {
        ensureLoaded(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("$KEY_PREFIX_OVERRIDE${module.name}", mode.name).apply()
        val updated = _overridesFlow.value.toMutableMap()
        updated[module] = mode
        _overridesFlow.value = updated
    }

    fun resetAllOverrides(context: Context) {
        ensureLoaded(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        AdaptiveHomeModule.entries.forEach { module ->
            editor.remove("$KEY_PREFIX_OVERRIDE${module.name}")
        }
        editor.apply()
        _overridesFlow.value = AdaptiveHomeModule.entries.associateWith { ModuleOverrideMode.AUTO }
    }

    fun recordOneTapUse(context: Context, nowMs: Long = System.currentTimeMillis()) {
        ensureLoaded(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pruned = loadPrunedOneTapTimestamps(prefs, nowMs) + nowMs
        prefs.edit().putString(KEY_ONE_TAP_TIMESTAMPS, pruned.joinToString(",")).apply()
        _oneTapCount7dFlow.value = pruned.size
    }

    private fun loadPrunedOneTapTimestamps(
        prefs: android.content.SharedPreferences,
        nowMs: Long
    ): List<Long> {
        val raw = prefs.getString(KEY_ONE_TAP_TIMESTAMPS, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        val cutoff = nowMs - SEVEN_DAYS_MS
        return raw.split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { it >= cutoff }
    }
}
