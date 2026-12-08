package takagi.ru.monica.ui.components

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchFieldMenuPlacementTest {

    private val safe = IntRect(left = 24, top = 80, right = 1056, bottom = 2200)
    private val menu = IntSize(width = 640, height = 520)

    @Test
    fun ltrTapInUpperMiddlePlacesBelowTouchAndTracksHorizontally() {
        val leftTap = placeFieldMenu(
            point = IntOffset(120, 420),
            safe = safe,
            menu = menu,
            layoutDirection = LayoutDirection.Ltr,
            gap = 18,
            insetFromLeadingEdge = 64,
        )
        val rightTap = placeFieldMenu(
            point = IntOffset(360, 420),
            safe = safe,
            menu = menu,
            layoutDirection = LayoutDirection.Ltr,
            gap = 18,
            insetFromLeadingEdge = 64,
        )

        assertEquals(56, leftTap.offset.x)
        assertEquals(438, leftTap.offset.y)
        assertTrue(rightTap.offset.x > leftTap.offset.x + 150)
        assertTrue(leftTap.origin.pivotFractionX in 0f..1f)
        assertEquals(0f, leftTap.origin.pivotFractionY, 0.001f)
    }

    @Test
    fun rtlTapAlignsFromTrailingEdgeWithinSafeBounds() {
        val placement = placeFieldMenu(
            point = IntOffset(900, 500),
            safe = safe,
            menu = menu,
            layoutDirection = LayoutDirection.Rtl,
            gap = 18,
            insetFromLeadingEdge = 64,
        )

        assertEquals(900 - (menu.width - 64), placement.offset.x)
        assertEquals(518, placement.offset.y)
        assertTrue(placement.offset.x >= safe.left)
        assertTrue(placement.offset.x + menu.width <= safe.right)
    }

    @Test
    fun tapNearBottomFlipsAboveTouchWithBottomPivot() {
        val placement = placeFieldMenu(
            point = IntOffset(400, 2050),
            safe = safe,
            menu = menu,
            layoutDirection = LayoutDirection.Ltr,
            gap = 18,
            insetFromLeadingEdge = 64,
        )

        assertEquals(2050 - 18 - menu.height, placement.offset.y)
        assertTrue(placement.offset.y >= safe.top)
        assertEquals(1f, placement.origin.pivotFractionY, 0.001f)
    }

    @Test
    fun tapNearEdgesClampsStrictlyInsideSafeRect() {
        val nearRight = placeFieldMenu(
            point = IntOffset(1050, 300),
            safe = safe,
            menu = menu,
            layoutDirection = LayoutDirection.Ltr,
            gap = 18,
            insetFromLeadingEdge = 64,
        )
        assertEquals(safe.right - menu.width, nearRight.offset.x)

        val nearLeft = placeFieldMenu(
            point = IntOffset(30, 300),
            safe = safe,
            menu = menu,
            layoutDirection = LayoutDirection.Ltr,
            gap = 18,
            insetFromLeadingEdge = 64,
        )
        assertEquals(safe.left, nearLeft.offset.x)
    }
}
