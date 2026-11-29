package io.groovin.collapsingtoolbar

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class StretchEffectTest {
    @Test
    fun newPullInterruptsReturnAnimationWithoutWaitingForNextFrame() {
        val waitingForFrame = Channel<Unit>(Channel.UNLIMITED)
        val clock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
                waitingForFrame.send(Unit)
                awaitCancellation()
            }
        }
        val scale = Animatable(0f)
        runBlocking(clock) {
            withTimeout(2_000) {
                flow {
                    emit(100f)
                    emit(0f)
                    waitingForFrame.receive()
                    emit(200f)
                }.collectStretchScale(scale, 0.01f)
            }
        }
        assertEquals(2f, scale.value, 0.001f)
    }
}
