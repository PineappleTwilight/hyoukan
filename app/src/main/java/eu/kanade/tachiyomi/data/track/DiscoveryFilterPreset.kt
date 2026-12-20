package eu.kanade.tachiyomi.data.track

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * A named snapshot of one tracker's Discovery filters.
 *
 * Presets belong to the tracker they were saved under: a filter key or option value only means
 * something to the API that produced it.
 */
data class DiscoveryFilterPreset(
    val name: String,
    val filters: Map<String, DiscoveryFilterSelection>,
)

/**
 * The stored form of the Discovery presets: one line per filter,
 *
 * ```
 * trackerId|presetName|filterKey|included|excluded
 * ```
 *
 * every field percent-encoded, the two value lists comma-separated. One line per filter rather
 * than one blob per preset keeps the format append-friendly and lets a malformed line be skipped
 * without losing the rest - a preset store is restored from backups written by other builds, so
 * it is read defensively.
 *
 * Pure string handling, linked by `DiscoveryPolicyHarness`, so the round trip is asserted
 * offline rather than only through the UI.
 */
object DiscoveryFilterPresetCodec {

    private const val SEPARATOR = '|'
    private const val VALUE_SEPARATOR = ','

    /** Decodes the stored lines into tracker id -> presets, skipping lines it cannot read. */
    fun decode(raw: String): Map<Long, List<DiscoveryFilterPreset>> {
        val presets = linkedMapOf<Long, MutableList<DiscoveryFilterPreset>>()
        raw.lineSequence().forEach { line ->
            val parts = line.split(SEPARATOR, limit = 5)
            if (parts.size != 5) return@forEach
            val trackerId = parts[0].toLongOrNull() ?: return@forEach
            val name = decodeField(parts[1]).takeIf { it.isNotBlank() } ?: return@forEach
            val filterKey = decodeField(parts[2]).takeIf { it.isNotBlank() } ?: return@forEach
            val included = decodeValues(parts[3])
            val excluded = decodeValues(parts[4])
            if (included.isEmpty() && excluded.isEmpty()) return@forEach

            val list = presets.getOrPut(trackerId) { mutableListOf() }
            val selection = DiscoveryFilterSelection(included, excluded)
            val index = list.indexOfFirst { it.name == name }
            if (index >= 0) {
                val existing = list[index]
                list[index] = existing.copy(filters = existing.filters + (filterKey to selection))
            } else {
                list += DiscoveryFilterPreset(name, linkedMapOf(filterKey to selection))
            }
        }
        return presets.mapValues { it.value.toList() }
    }

    /** Encodes the presets back into the stored lines. Empty filters write nothing. */
    fun encode(presets: Map<Long, List<DiscoveryFilterPreset>>): String = buildString {
        presets.forEach { (trackerId, trackerPresets) ->
            trackerPresets.forEach { preset ->
                preset.filters.forEach { (key, selection) ->
                    if (selection.isEmpty) return@forEach
                    append(trackerId).append(SEPARATOR)
                    append(encodeField(preset.name)).append(SEPARATOR)
                    append(encodeField(key)).append(SEPARATOR)
                    append(selection.included.joinToString(VALUE_SEPARATOR.toString()) { encodeField(it) })
                    append(SEPARATOR)
                    append(selection.excluded.joinToString(VALUE_SEPARATOR.toString()) { encodeField(it) })
                    append('\n')
                }
            }
        }
    }

    /** Adds [preset], replacing a preset of the same name in place so its position stays. */
    fun upsert(
        presets: List<DiscoveryFilterPreset>,
        preset: DiscoveryFilterPreset,
    ): List<DiscoveryFilterPreset> {
        if (preset.name.isBlank() || preset.filters.values.all { it.isEmpty }) return presets
        val cleaned = preset.copy(filters = preset.filters.filterValues { !it.isEmpty })
        val index = presets.indexOfFirst { it.name == cleaned.name }
        return if (index >= 0) {
            presets.toMutableList().also { it[index] = cleaned }
        } else {
            presets + cleaned
        }
    }

    fun remove(presets: List<DiscoveryFilterPreset>, name: String): List<DiscoveryFilterPreset> =
        presets.filterNot { it.name == name }

    private fun encodeField(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun decodeField(raw: String): String =
        runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault("")

    private fun decodeValues(raw: String): List<String> = raw
        .split(VALUE_SEPARATOR)
        .filter { it.isNotEmpty() }
        .map(::decodeField)
        .filter { it.isNotEmpty() }
}
