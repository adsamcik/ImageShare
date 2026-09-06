package com.imageshare.app.sharing

import android.content.ComponentName
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import org.json.JSONArray

data class SharingTarget(
    val componentName: ComponentName,
    val count: Int,
    val lastUsedAt: Long,
)

interface SharingTargetsRepository {
    fun observeTopTargets(k: Int = 5): Flow<List<SharingTarget>>
    suspend fun updateAvailableTargets(components: List<ComponentName>) = Unit
    suspend fun recordSelection(componentName: ComponentName)
    suspend fun clearAll()
}

class DataStoreSharingTargetsRepository(
    private val dataStore: DataStore<Preferences>,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : SharingTargetsRepository {
    private var availableTargets: List<ComponentName>? = null

    override fun observeTopTargets(k: Int): Flow<List<SharingTarget>> =
        dataStore.data.map { prefs ->
            val usage = prefs[USAGE_KEY].orEmpty().decodeTargets()
            val slots = prefs[SLOTS_KEY].orEmpty().decodeComponents()
            val byPackage = usage.groupBy { it.componentName.packageName }
            (slots.map { component ->
                val history = byPackage[component.packageName].orEmpty()
                SharingTarget(component,
                    history.sumOf { it.count.toLong() }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    history.maxOfOrNull { it.lastUsedAt } ?: 0L)
            } + usage.sortedWith(targetOrdering).filter { target ->
                slots.none { it.packageName == target.componentName.packageName }
            }).take(k.coerceAtLeast(0))
        }

    override suspend fun updateAvailableTargets(components: List<ComponentName>) {
        availableTargets = components.distinctBy { it.packageName }
        dataStore.edit { prefs -> updateSlots(prefs) }
    }

    override suspend fun recordSelection(componentName: ComponentName) {
        dataStore.edit { prefs ->
            val current = prefs[USAGE_KEY].orEmpty().decodeTargets().associateBy { it.componentName }.toMutableMap()
            val existing = current[componentName]
            current[componentName] = SharingTarget(
                componentName = componentName,
                count = ((existing?.count ?: 0).toLong() + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                lastUsedAt = clock(),
            )
            if (current.size > MAX_TARGETS) {
                val eviction = current.values.minWith(targetEvictionOrdering)
                current.remove(eviction.componentName)
            }
            prefs[USAGE_KEY] = current.values
                .sortedWith(targetOrdering)
                .encodeTargets()
            updateSlots(prefs)
        }
    }

    override suspend fun clearAll() {
        dataStore.edit {
            it.remove(USAGE_KEY)
            it.remove(SLOTS_KEY)
        }
    }

    private fun updateSlots(prefs: androidx.datastore.preferences.core.MutablePreferences) {
        val usage = prefs[USAGE_KEY].orEmpty().decodeTargets()
        val available = availableTargets ?: usage.map { it.componentName }
        val slots = stableQuickTargets(usage, prefs[SLOTS_KEY].orEmpty().decodeComponents(), available)
        prefs[SLOTS_KEY] = JSONArray(slots.map { it.flattenToString() }).toString()
    }

    private companion object {
        val USAGE_KEY = stringPreferencesKey("sharing_target_usage")
        val SLOTS_KEY = stringPreferencesKey("sharing_target_slots")
        const val MAX_TARGETS = 50
    }
}

class AutoProcessOnShareSettings(
    private val dataStore: DataStore<Preferences>,
) {
    val enabled: Flow<Boolean> = dataStore.data.map { prefs -> prefs[AUTO_PROCESS_KEY] ?: true }

    suspend fun isEnabled(): Boolean = enabled.first()

    suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[AUTO_PROCESS_KEY] = enabled }
    }

    private companion object {
        val AUTO_PROCESS_KEY = booleanPreferencesKey("auto_process_on_share")
    }
}

private val targetOrdering = compareByDescending<SharingTarget> { it.count }
    .thenByDescending { it.lastUsedAt }
    .thenBy { it.componentName.flattenToString() }

/** Frequency chooses membership; persistent slots choose position. Ties retain incumbents. */
internal fun stableQuickTargets(
    usage: List<SharingTarget>,
    previous: List<ComponentName>,
    available: List<ComponentName>,
): List<ComponentName> {
    val candidates = available.distinctBy { it.packageName }
    val counts = usage.groupBy { it.componentName.packageName }
        .mapValues { (_, targets) -> targets.sumOf { it.count.toLong() } }
    // Resolve activity renames within an app without moving its slot.
    val oldSlots = previous.take(5).map { slot -> candidates.firstOrNull { it.packageName == slot.packageName } }
    val old = oldSlots.filterNotNull().distinct()
    val winners = candidates.sortedWith(
        compareByDescending<ComponentName> { counts[it.packageName] ?: 0L }
            .thenBy { if (it in old) 0 else 1 }
            .thenBy { candidates.indexOf(it) },
    ).take(5)
    val newcomers = ArrayDeque(winners.filter { it !in old })
    return buildList {
        oldSlots.forEach { slot ->
            if (slot != null && slot in winners && slot !in this) add(slot)
            else if (newcomers.isNotEmpty()) add(newcomers.removeFirst())
        }
        while (newcomers.isNotEmpty()) add(newcomers.removeFirst())
    }
}

private fun String.decodeComponents(): List<ComponentName> = runCatching {
    val array = JSONArray(this)
    (0 until array.length()).mapNotNull { ComponentName.unflattenFromString(array.optString(it)) }
}.getOrDefault(emptyList())

private val targetEvictionOrdering = compareBy<SharingTarget> { it.lastUsedAt }
    .thenBy { it.count }

private fun String.decodeTargets(): List<SharingTarget> = runCatching {
    if (isBlank()) return@runCatching emptyList()
    val root = JSONObject(this)
    root.keys().asSequence().mapNotNull { flattened ->
        val value = root.optJSONObject(flattened) ?: return@mapNotNull null
        val componentName = ComponentName.unflattenFromString(flattened) ?: return@mapNotNull null
        SharingTarget(
            componentName = componentName,
            count = value.optInt("count", 0),
            lastUsedAt = value.optLong("lastUsedAt", 0L),
        )
    }.filter { it.count > 0 }.toList()
}.getOrDefault(emptyList())

private fun Collection<SharingTarget>.encodeTargets(): String {
    val root = JSONObject()
    forEach { target ->
        root.put(
            target.componentName.flattenToString(),
            JSONObject()
                .put("count", target.count)
                .put("lastUsedAt", target.lastUsedAt),
        )
    }
    return root.toString()
}
