package eu.kanade.presentation.more.settings

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

/**
 * Covers the expression every preference subtitle provider evaluates by default
 * (`ListPreference`, `BasicListPreference`, `MultiSelectListPreference`, `EditTextPreference`).
 */
@Execution(ExecutionMode.CONCURRENT)
class PreferenceSubtitleTest {
    @Test
    fun `the value is substituted into the default template`() {
        formatPreferenceSubtitle("%s", "English") shouldBe "English"
        formatPreferenceSubtitle("Language: %s", "English") shouldBe "Language: English"
    }

    @Test
    fun `a template without placeholders is unchanged`() {
        formatPreferenceSubtitle("No subtitle template here", "value") shouldBe "No subtitle template here"
    }

    @Test
    fun `a literal conversion that cannot format the value is kept verbatim`() {
        // The reported crash (issue #206): %e expects a number, the value is a String.
        formatPreferenceSubtitle("%e", "English") shouldBe "%e"
        formatPreferenceSubtitle("Speed 100%e · %s", "fast") shouldBe "Speed 100%e · %s"
    }

    @Test
    fun `an escaped percent still renders`() {
        formatPreferenceSubtitle("100%% %s", "sure") shouldBe "100% sure"
    }

    @Test
    fun `positional indexes still work`() {
        formatPreferenceSubtitle("%1\$s items", "3") shouldBe "3 items"
    }

    @Test
    fun `a template with too few arguments falls back to its raw text`() {
        formatPreferenceSubtitle("%s and %s", "one") shouldBe "%s and %s"
    }

    @Test
    fun `a null template stays null`() {
        formatPreferenceSubtitle(null, "value") shouldBe null
    }
}
