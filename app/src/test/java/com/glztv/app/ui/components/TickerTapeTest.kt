package com.glztv.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TickerTapeTest {
    private val viewport = 1000

    /** Runs [frames] frames of [step] px, "laying out" every item [width] px wide after each frame. */
    private fun TickerTape<Int>.run(frames: Int, step: Float, width: Int, next: () -> Int?, check: () -> Unit = {}) {
        repeat(frames) {
            advance(step, viewport, 16f, next)
            items.forEach { onMeasured(it.id, width) }
            check()
        }
    }

    @Test
    fun keepsTheBarFilledAndDropsWhatLeft() {
        val tape = TickerTape<Int>()
        var n = 0
        tape.run(5_000, 3f, 300, next = { n++ }) {
            assertTrue("only items on or near the screen are kept", tape.items.size <= 7)
        }
        assertTrue(tape.items.size * 300 - tape.scroll >= viewport)
        assertTrue(tape.scroll < 300f)
        assertEquals("nothing is skipped", (tape.items.first().value until tape.items.first().value + tape.items.size).toList(), tape.items.map { it.value })
        assertEquals(tape.items[0].value, tape.items[1].previous)
    }

    @Test
    fun itemsMoveSmoothlyWhenOneIsDropped() {
        val tape = TickerTape<Int>()
        var n = 0
        val last = HashMap<Long, Float>()
        tape.run(3_000, 3f, 310, next = { n++ }) {
            tape.items.forEachIndexed { i, item ->
                val x = i * 310 - tape.scroll
                last[item.id]?.let { assertEquals(3f, it - x, 0.01f) }
                last[item.id] = x
            }
        }
    }

    @Test
    fun theRibbonNeverGoesBack() {
        val tape = TickerTape<Int>()
        var n = 0
        var seen = -1
        tape.run(4_000, 3f, 200, next = { n++ }) {
            tape.current?.let {
                assertTrue(it.value >= seen)
                seen = it.value
                tape.ribbonWidth = if (it.value % 2 == 0) 80 else 180
            }
        }
        assertTrue(seen > 10)
    }

    @Test
    fun aSectionChangeShowsABumperAndLosesNoText() {
        val tape = TickerTape<Int> { if (it / 3 % 2 == 0) "NFL" else "NEWS" }
        tape.ribbonWidth = 150
        var n = 0
        var bumpers = 0
        var last: TickerTape.Item<Int>? = null
        tape.run(4_000, 3f, 400, next = { n++ }) {
            val bumper = tape.bumper
            if (bumper != null && last == null) {
                bumpers++
                assertEquals("only where the section changes", 0, bumper.value % 3)
                assertTrue("the ribbon waits until it is covered", tape.current!!.value < bumper.value)
            }
            if (bumper == null && last != null) {
                assertEquals(last, tape.current)
                val x = tape.items.indexOf(last) * 400 - tape.scroll
                assertTrue("the item starts by the ribbon, was $x", x in 60f..150f)
            }
            last = bumper
        }
        assertTrue(bumpers > 4)
    }

    @Test
    fun heldItemsAreShownOneAtATimeAndStandStill() {
        // NEWS 0-2, then TRAFFIC 3-5 (4 is too long for the bar), and so on.
        fun isTraffic(n: Int) = n / 3 % 2 == 1
        val tape = TickerTape<Int>(holds = ::isTraffic) { if (isTraffic(it)) "TRAFFIC" else "NEWS" }
        tape.ribbonWidth = 200
        var n = 0
        var stillFrames = 0
        var lastX = Float.NaN
        val shown = LinkedHashSet<Int>()
        repeat(9_000) {
            tape.advance(3f, viewport, 16f) { n++ }
            tape.items.forEach { item ->
                val content = if (item.value % 3 == 1) 1100 else 500
                tape.onMeasured(item.id, if (tape.isHeld(item)) maxOf(content, viewport) else content, content)
            }
            val current = tape.current
            if (current != null && shown.add(current.value)) { stillFrames = 0; lastX = Float.NaN }
            if (tape.bumper == null && current != null && tape.isHeld(current)) {
                var x = -tape.scroll
                tape.items.forEach { item ->
                    if (item.id > current.id && tape.isHeld(item)) assertTrue("the next one waits its turn", !tape.isVisible(item))
                    if (item.id < current.id) x += if (tape.isHeld(item)) maxOf(if (item.value % 3 == 1) 1100 else 500, viewport) else if (item.value % 3 == 1) 1100 else 500
                }
                if (x == lastX) stillFrames++
                lastX = x
                if (stillFrames == 100) {
                    val end = x + if (current.value % 3 == 1) 1100 else 500
                    assertTrue("it starts at the ribbon or shows its end, was $x", x == 200f || (current.value % 3 == 1 && end == viewport.toFloat()))
                }
            }
        }
        assertTrue("it moves on, got $shown", shown.size > 12)
        assertEquals("traffic items are never skipped", (3..11).filter(::isTraffic), shown.filter { it <= 11 && isTraffic(it) })
    }

    @Test
    fun nothingToShowIsFine() {
        val tape = TickerTape<Int>()
        tape.run(10, 3f, 100, next = { null })
        assertTrue(tape.items.isEmpty())
    }
}
