package eu.kanade.tachiyomi.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.outlined.Extension
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class SourcesTabIconTest {
    @Test
    fun `the sources icon is outlined until its tab is selected`() {
        sourcesTabIcon(false) shouldBe Icons.Outlined.Extension
        sourcesTabIcon(true) shouldBe Icons.Filled.Extension
        sourcesTabIcon(true) shouldNotBe sourcesTabIcon(false)
    }
}
