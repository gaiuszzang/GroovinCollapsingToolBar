package io.groovin.collapsingtoolbar

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolbarScrollEnabledTest {
    @Test
    fun progressOnlyInvalidatesObserverWhenEnabledChanges() {
        val state = CollapsingToolBarState(Density(1f), 200.dp, 50.dp, CollapsingOption.EnterAlwaysCollapsed)
        val scope = CollapsingToolBarLayoutToolBarScope(state)
        val observer = SnapshotStateObserver { it() }
        val token = Any()
        var invalidations = 0
        val onChanged: (Any) -> Unit = { invalidations++ }
        observer.start()
        try {
            observer.observeReads(token, onChanged) { assertTrue(scope.scrollEnabled) }
            for (progress in listOf(0.2f, 0.5f, 0.9f)) {
                Snapshot.withMutableSnapshot { state.progress = progress }
            }
            assertEquals(0, invalidations)
            Snapshot.withMutableSnapshot { state.progress = 1f }
            assertEquals(1, invalidations)
            observer.observeReads(token, onChanged) { assertFalse(scope.scrollEnabled) }
            Snapshot.withMutableSnapshot { state.progress = 0.9f }
            assertEquals(2, invalidations)
        } finally {
            observer.stop()
            observer.clear()
        }
    }

    @Test
    fun enterAlwaysRemainsEnabledWhenCollapsed() {
        val state = CollapsingToolBarState(Density(1f), 200.dp, 50.dp, CollapsingOption.EnterAlways)
        state.progress = 1f
        assertTrue(CollapsingToolBarLayoutToolBarScope(state).scrollEnabled)
    }
}
