package eu.kanade.tachiyomi.data.coil

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Execution(ExecutionMode.CONCURRENT)
class CoverWarmUpGateTest {

    @Test
    fun `warm-up waits for release`() = runTest {
        val gate = CoverWarmUpGate(settle = 0.milliseconds)
        var ran = false
        val job = launch {
            gate.awaitTurn()
            ran = true
        }
        testScheduler.runCurrent()

        ran shouldBe false

        gate.release()
        job.join()
        ran shouldBe true
    }

    @Test
    fun `warm-up settles after release before running`() = runTest {
        val gate = CoverWarmUpGate(settle = 1.seconds)
        var ran = false
        val job = launch {
            gate.awaitTurn()
            ran = true
        }
        testScheduler.runCurrent()

        gate.release()
        testScheduler.runCurrent()
        ran shouldBe false

        testScheduler.advanceTimeBy(1_000)
        job.join()
        ran shouldBe true
    }

    @Test
    fun `warm-up gives up waiting after the timeout`() = runTest {
        val gate = CoverWarmUpGate(settle = 0.milliseconds)

        gate.awaitTurn(50.milliseconds) shouldBe false
    }

    @Test
    fun `release is idempotent and lets later waiters through`() = runTest {
        val gate = CoverWarmUpGate(settle = 0.milliseconds)

        gate.release()
        gate.release()

        gate.awaitTurn(50.milliseconds) shouldBe true
    }

    @Test
    fun `every parked cover resumes on release`() = runTest {
        val gate = CoverWarmUpGate(settle = 0.milliseconds)
        val waiters = List(3) { async { gate.awaitTurn() } }
        testScheduler.runCurrent()

        gate.release()

        waiters.awaitAll() shouldBe listOf(true, true, true)
    }
}
