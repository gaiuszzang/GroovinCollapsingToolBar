package io.groovin.collapsingtoolbar

import androidx.compose.foundation.lazy.layout.LazyLayoutScrollScope
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemScrollAnimationTest {
    private val toolbar = CollapsingToolBarState(
        Density(1f), 200.dp, 50.dp, CollapsingOption.EnterAlwaysCollapsed
    )
    private val scope = CollapsingToolBarLayoutContentScope(toolbar)
    private val clock = object : MonotonicFrameClock {
        var time = -16_000_000L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            time += 16_000_000L
            return onFrame(time)
        }
    }

    // Variable item heights and 12px spacing; offscreen distance deliberately estimates
    // with a constant average, while visible targets use their actual position.
    private class ListScope(var sizes: List<Int>) : LazyLayoutScrollScope {
        var position = 0f
        var snaps = 0
        private fun start(index: Int) = sizes.take(index).sum() + index * 12
        override val itemCount get() = sizes.size
        override val firstVisibleItemIndex get() = sizes.indices.lastOrNull { start(it) <= position } ?: 0
        override val firstVisibleItemScrollOffset get() = (position - start(firstVisibleItemIndex)).toInt()
        override val lastVisibleItemIndex get() = (firstVisibleItemIndex + 1).coerceAtMost(sizes.lastIndex)
        override fun calculateDistanceTo(targetIndex: Int, targetOffset: Int): Int =
            if (targetIndex in firstVisibleItemIndex..lastVisibleItemIndex) {
                (start(targetIndex) - position + targetOffset).toInt()
            } else {
                (targetIndex - firstVisibleItemIndex) * 100 - firstVisibleItemScrollOffset + targetOffset
            }
        override fun scrollBy(pixels: Float): Float {
            val next = (position + pixels).coerceAtLeast(0f)
            return (next - position).also { position = next }
        }
        override fun snapToItem(index: Int, offset: Int) {
            snaps++
            position = (start(index) + offset).toFloat()
        }
    }

    @Test
    fun variableHeightsAndSpacingSettleAtRequestedItemAndOffset() = runBlocking(clock) {
        val list = ListScope(listOf(30, 280, 40, 190, 60, 300))
        scope.animateScrollWithToolBarToItemInScope(list, 4, 17)
        assertEquals(4, list.firstVisibleItemIndex)
        assertEquals(17, list.firstVisibleItemScrollOffset)
        scope.animateScrollWithToolBarToItemInScope(list, 0, 0)
        assertEquals(0f, list.position, 0.001f)
        assertEquals(0f, toolbar.contentOffset, 0.001f)
    }

    @Test
    fun emptyListNeedsNoFrameAndOversizedIndexClampsToLastItem() = runBlocking {
        val empty = ListScope(emptyList())
        scope.animateScrollWithToolBarToItemInScope(empty, 0, 0)
        assertEquals(0, empty.snaps)
        runBlocking(clock) {
            val list = ListScope(listOf(30, 280, 40))
            scope.animateScrollWithToolBarToItemInScope(list, 99, 0)
            assertEquals(2, list.firstVisibleItemIndex)
        }
    }

    @Test
    fun cancellationDoesNotSnapToDestination() {
        val list = ListScope(listOf(30, 280, 40, 190))
        val cancellingClock = object : MonotonicFrameClock {
            var frame = 0
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                if (frame == 2) throw CancellationException("User drag")
                return onFrame(frame++ * 16_000_000L)
            }
        }
        var cancelled = false
        try {
            runBlocking(cancellingClock) {
                scope.animateScrollWithToolBarToItemInScope(list, 3, 0)
            }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertEquals(0, list.snaps)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeIndexIsRejected() = runBlocking {
        scope.animateScrollWithToolBarToItemInScope(ListScope(listOf(100)), -1, 0)
    }
}
