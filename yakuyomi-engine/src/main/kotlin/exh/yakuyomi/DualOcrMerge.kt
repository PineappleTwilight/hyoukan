package exh.yakuyomi

/**
 * Merges a second OCR model's read with the primary read for one line.
 *
 * The second model only exists to cross-check lines the primary model is unsure about: a
 * confident primary read is never overwritten, while a blank or low-confidence primary line
 * accepts a confident secondary read. Keeping this decision Android-free makes it testable in
 * the offline harness.
 */
internal object DualOcrMerge {
    /** Primary reads below this confidence are worth checking with the second model. */
    const val VERIFY_BELOW = 0.85f

    data class Read(val text: String, val confidence: Float)

    fun needsVerification(read: Read): Boolean =
        read.text.isBlank() || read.confidence < VERIFY_BELOW

    fun pick(primary: Read, secondary: Read): Read {
        val secondaryWins = secondary.text.isNotBlank() &&
            (primary.text.isBlank() || secondary.confidence > primary.confidence)
        return if (secondaryWins) secondary else primary
    }
}
