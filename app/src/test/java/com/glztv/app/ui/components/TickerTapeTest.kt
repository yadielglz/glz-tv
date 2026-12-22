package com.glztv.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TickerTapeTest {
    private val viewport = 1000

    /** Runs [frames] frames of [step] px, "laying out" every item [width] px wide after each frame. */
    private fun TickerTape<Int>.run(frames: Int, step: Float, width: Int, next: () -> Int?, check: () -> Unit = {}) {
        repeat(frames) {
            advance(step, viewport, next)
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
    fun nothingToShowIsFine() {
        val tape = TickerTape<Int>()
        tape.run(10, 3f, 100, next = { null })
        assertTrue(tape.items.isEmpty())
    }
}
