package com.pocketdesk.app

import kotlin.math.hypot

data class Finger(val id: Long, val x: Float, val y: Float)

sealed interface PadAction {
    data class Move(val dx: Float, val dy: Float) : PadAction
    data class Scroll(val dx: Float, val dy: Float) : PadAction
    data class Button(val name: String, val down: Boolean) : PadAction
}

/**
 * Touchpad gestures, in dp. Tap: left click. Two-finger tap: right click.
 * Two-finger move: scroll. Tap, then press and move: drag.
 */
class Touchpad(private val slop: Float = 8f, private val tapMs: Long = 220, private val moveSlop: Float = 1.5f) {
    private var last = emptyMap<Long, Finger>()
    private var active = false
    private var started = 0L
    private var lastTap = -10_000L
    private var maxFingers = 0
    private var travel = 0f
    private var dragArmed = false
    private var dragging = false

    /** fingers: every finger currently touching the pad. */
    fun update(fingers: List<Finger>, time: Long): List<PadAction> {
        if (fingers.isEmpty()) return finish(time, cancelled = false)
        if (!active) {
            active = true
            started = time
            maxFingers = 0
            travel = 0f
            dragArmed = fingers.size == 1 && time - lastTap <= tapMs
        }
        maxFingers = maxOf(maxFingers, fingers.size)

        var dx = 0f
        var dy = 0f
        var matched = 0
        for (finger in fingers) {
            val before = last[finger.id] ?: continue
            dx += finger.x - before.x
            dy += finger.y - before.y
            matched++
        }
        last = fingers.associateBy { it.id }
        if (matched == 0) return emptyList()
        dx /= matched
        dy /= matched
        travel += hypot(dx, dy)
        // A lone finger moves the pointer at once; scrolling and dragging wait for a clear move.
        val needed = if (maxFingers == 1 && !dragArmed) moveSlop else slop
        if (travel <= needed || (dx == 0f && dy == 0f)) return emptyList()

        if (maxFingers >= 2) {
            return if (fingers.size >= 2) listOf(PadAction.Scroll(dx, dy)) else emptyList()
        }
        val actions = mutableListOf<PadAction>()
        if (dragArmed && !dragging) {
            dragging = true
            actions.add(PadAction.Button("left", true))
        }
        actions.add(PadAction.Move(dx, dy))
        return actions
    }

    fun finish(time: Long, cancelled: Boolean): List<PadAction> {
        if (!active) return emptyList()
        active = false
        last = emptyMap()
        if (dragging) {
            dragging = false
            lastTap = -10_000L
            return listOf(PadAction.Button("left", false))
        }
        if (cancelled || travel > slop || time - started > tapMs) return emptyList()
        val name = when (maxFingers) {
            1 -> "left"
            2 -> "right"
            else -> return emptyList()
        }
        lastTap = if (maxFingers == 1) time else -10_000L
        return listOf(PadAction.Button(name, true), PadAction.Button(name, false))
    }
}
