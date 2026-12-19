package eu.kanade.tachiyomi.data.backup

import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import java.io.IOException

/**
 * Drops the fields a foreign app's backup writes at numbers this app assigns to a different type.
 *
 * Every Mihon descendant shares the backup format, but the field numbers were never reserved.
 * Mihon writes `BackupManga` 114/115 as alt titles and the banner, and a chapter's 14 as its
 * volume, where this fork writes next update, fetch interval and bookmark colour. kotlinx
 * serialization then fails the entry on the wire type, and the user sees the whole restore
 * reported as "backup is corrupted" (issue #194, the other direction).
 *
 * The foreign shapes are dropped rather than remapped: this app has no alt-title, banner or
 * volume column to put them in. This fork's own shapes - varints at those numbers - pass through
 * untouched, so a Hyoukan backup is restored byte for byte as before.
 *
 * Pure byte handling, no models, so the rule is asserted in a JVM test against mirrors of both
 * schemas.
 */
internal fun removeForeignFieldShapes(bytes: ByteArray): ByteArray {
    if (!walk(Buffer().write(bytes), output = null, rules = MANGA_RULES)) return bytes
    val output = Buffer()
    walk(Buffer().write(bytes), output, MANGA_RULES)
    return output.readByteArray()
}

/**
 * One field this app owns, and the wire type a foreign app uses for it instead.
 *
 * [nested] marks a repeated message field that is walked with [CHAPTER_RULES] rather than copied.
 */
private class FieldRule(val field: Int, val foreignWireType: Int, val nested: Boolean = false)

// BackupManga 114/115 and BackupChapter 14, as Mihon declares them.
private val MANGA_RULES = listOf(
    FieldRule(field = 114, foreignWireType = WIRE_TYPE_LENGTH_DELIMITED),
    FieldRule(field = 115, foreignWireType = WIRE_TYPE_LENGTH_DELIMITED),
    FieldRule(field = 16, foreignWireType = WIRE_TYPE_LENGTH_DELIMITED, nested = true),
)
private val CHAPTER_RULES = listOf(
    FieldRule(field = 14, foreignWireType = WIRE_TYPE_LENGTH_DELIMITED),
)

/**
 * Walks one message, copying it into [output] when that is not null.
 *
 * @return true when at least one foreign field was found and dropped.
 */
private fun walk(input: BufferedSource, output: BufferedSink?, rules: List<FieldRule>): Boolean {
    var dropped = false
    while (!input.exhausted()) {
        val tag = input.readVarint()
        val field = (tag ushr 3).toInt()
        val wireType = (tag and 0x7).toInt()
        if (field == 0) throw IOException("Invalid field number 0")

        val rule = rules.firstOrNull { it.field == field && it.foreignWireType == wireType }
        when {
            rule == null -> {
                output?.writeVarint(tag)
                copyValue(input, output, wireType)
            }

            rule.nested -> {
                val nested = input.readByteArray(input.readLength(MAX_ENTRY_BYTES))
                val nestedOutput = output?.let { Buffer() }
                val nestedDropped = walk(Buffer().write(nested), nestedOutput, CHAPTER_RULES)
                if (output != null && nestedOutput != null) {
                    val rewritten = nestedOutput.readByteArray()
                    output.writeVarint(tag)
                    output.writeVarint(rewritten.size.toLong())
                    output.write(rewritten)
                }
                dropped = dropped || nestedDropped
            }

            // The foreign shape: skip its payload and leave the field out of the output.
            else -> {
                input.skip(input.readLength(MAX_ENTRY_BYTES))
                dropped = true
            }
        }
    }
    return dropped
}

private fun copyValue(input: BufferedSource, output: BufferedSink?, wireType: Int) {
    when (wireType) {
        WIRE_TYPE_VARINT -> {
            val value = input.readVarint()
            output?.writeVarint(value)
        }

        WIRE_TYPE_FIXED64 -> copyBytes(input, output, 8)

        WIRE_TYPE_LENGTH_DELIMITED -> {
            val length = input.readLength(MAX_ENTRY_BYTES)
            output?.writeVarint(length)
            copyBytes(input, output, length)
        }

        WIRE_TYPE_FIXED32 -> copyBytes(input, output, 4)

        else -> throw IOException("Unsupported wire type $wireType")
    }
}

private fun copyBytes(input: BufferedSource, output: BufferedSink?, count: Long) {
    if (output != null) output.write(input, count) else input.skip(count)
}

internal fun BufferedSource.readVarint(): Long {
    var result = 0L
    for (shift in 0 until Long.SIZE_BITS step 7) {
        val byte = readByte().toInt()
        result = result or ((byte and 0x7F).toLong() shl shift)
        if ((byte and 0x80) == 0) return result
    }
    throw IOException("Malformed varint")
}

internal fun BufferedSource.readLength(max: Long): Long {
    val length = readVarint()
    if (length !in 0..max) throw IOException("Invalid length $length (limit $max)")
    return length
}

/**
 * Writes [value] back out as a varint, so a tag or length read off the source can be copied
 * unchanged.
 */
internal fun BufferedSink.writeVarint(value: Long) {
    var remaining = value
    while ((remaining and 0x7FL.inv()) != 0L) {
        writeByte((remaining and 0x7F).toInt() or 0x80)
        remaining = remaining ushr 7
    }
    writeByte(remaining.toInt())
}

internal const val WIRE_TYPE_VARINT = 0
internal const val WIRE_TYPE_FIXED64 = 1
internal const val WIRE_TYPE_LENGTH_DELIMITED = 2
internal const val WIRE_TYPE_FIXED32 = 5
