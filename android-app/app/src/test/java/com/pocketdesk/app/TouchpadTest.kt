package com.pocketdesk.app

import org.junit.Assert.assertEquals
import org.junit.Test

class TouchpadTest {
    private fun one(x: Float, y: Float = 0f) = listOf(Finger(1, x, y))
    private fun two(y: Float) = listOf(Finger(1, 0f, y), Finger(2, 50f, y))
    private val left = listOf(PadAction.Button("left", true), PadAction.Button("left", false))

    @Test
    fun tapIsLeftClick() {
        val pad = Touchpad()
        pad.update(one(0f), 0)
        assertEquals(left, pad.update(emptyList(), 80))
    }

    @Test
    fun movingDoesNotClick() {
        val pad = Touchpad()
        pad.update(one(0f), 0)
        assertEquals(listOf(PadAction.Move(20f, 0f)), pad.update(one(20f), 16))
        assertEquals(emptyList<PadAction>(), pad.update(emptyList(), 40))
    }

    @Test
    fun twoFingerTapIsRightClickAndMoveIsScroll() {
        val pad = Touchpad()
        pad.update(two(0f), 0)
        assertEquals("right", (pad.update(emptyList(), 80).first() as PadAction.Button).name)
        pad.update(two(0f), 1000)
        assertEquals(listOf(PadAction.Scroll(0f, 30f)), pad.update(two(30f), 1016))
    }

    @Test
    fun tapThenHoldAndMoveDragsAndReleases() {
        val pad = Touchpad()
        pad.update(one(0f), 0)
        pad.update(emptyList(), 80)
        pad.update(one(0f), 150)
        assertEquals(
            listOf(PadAction.Button("left", true), PadAction.Move(20f, 0f)),
            pad.update(one(20f), 170),
        )
        assertEquals(listOf(PadAction.Button("left", false)), pad.update(emptyList(), 600))
    }
}
