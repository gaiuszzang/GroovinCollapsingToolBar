package io.groovin.collapsingtoolbar

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollAnimationTest {
    private val toolbar = CollapsingToolBarState(
        Density(1f), 0.dp, 0.dp, CollapsingOption.EnterAlways
    )
    private val scope = CollapsingToolBarLayoutContentScope(toolbar)

    @Test
    fun userDragCancelsEntireAnimationBetweenFrames() = runBlocking {
        val frames = Channel<Long>()
        val clock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R =
                onFrame(frames.receive())
        }
        var distance = 0f
        val scrollable = ScrollableState { delta -> distance += delta; delta }
        val animation = launch(clock, start = CoroutineStart.UNDISPATCHED) {
            with(scope) {
                scrollable.animateScrollWithToolBarBy(100f, tween(100, easing = LinearEasing))
            }
        }
        frames.send(0L)
        frames.send(16_000_000L)
        yield()
        assertEquals(16f, distance, 0.001f)
        scrollable.scroll(MutatePriority.UserInput) { scrollBy(7f) }
        animation.join()
        assertTrue(animation.isCancelled)
        assertEquals(23f, distance, 0.001f)
    }

    @Test
    fun irregularFramesReachExactTargetInBothDirections() {
        for (target in listOf(100f, -100f)) {
            val frames = listOf(0L, 16L, 49L, 120L).iterator()
            val clock = object : MonotonicFrameClock {
                override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R =
                    onFrame(frames.next() * 1_000_000L)
            }
            var distance = 0f
            val scrollable = ScrollableState { delta -> distance += delta; delta }
            runBlocking(clock) {
                with(scope) {
                    scrollable.animateScrollWithToolBarBy(target, tween(100, easing = LinearEasing))
                }
            }
            assertEquals(target, distance, 0.001f)
            assertTrue(!frames.hasNext())
        }
    }

    @Test
    fun zeroDurationAppliesFullDistanceWithoutRequestingFrame() {
        var distance = 0f
        val scrollable = ScrollableState { delta -> distance += delta; delta }
        runBlocking {
            with(scope) { scrollable.animateScrollWithToolBarBy(75f, snap()) }
        }
        assertEquals(75f, distance, 0.001f)
    }

    @Test
    fun cancellationDoesNotApplyRemainingDistance() {
        var frame = 0
        val clock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                if (frame == 2) throw CancellationException("Gesture interrupted animation")
                return onFrame(frame++ * 16_000_000L)
            }
        }
        var distance = 0f
        val scrollable = ScrollableState { delta -> distance += delta; delta }
        var cancelled = false
        try {
            runBlocking(clock) {
                with(scope) {
                    scrollable.animateScrollWithToolBarBy(100f, tween(100, easing = LinearEasing))
                }
            }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertEquals(16f, distance, 0.001f)
    }
}
