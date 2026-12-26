package com.glztv.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TickerTapeTest {
    private val viewport = 1000
    private val ribbon = 200

    /** Runs the tape at 60 frames a second, "laying out" every item [content] px wide after each frame. */
    private fun TickerTape<Int>.run(frames: Int, content: (Int) -> Int = { 500 }, next: () -> Int?, check: (Int) -> Unit = {}) {
        ribbonWidth = ribbon
        repeat(frames) { frame ->
            advance(3f, viewport, 16f, next)
            items.forEach { onMeasured(it.id, maxOf(content(it.value), viewport), content(it.value)) }
            check(frame)
        }
    }

    /** Where the shown item starts on the bar. */
    private fun TickerTape<Int>.x(content: (Int) -> Int = { 500 }): Float =
        items.takeWhile { it !== current }.sumOf { maxOf(content(it.value), viewport) } - scroll

    @Test
    fun itemsAreShownOneAtATimeAndNoneIsSkipped() {
        val tape = TickerTape<Int>()
        var n = 0
        val shown = mutableListOf<Int>()
        val still = HashMap<Int, Int>()
        tape.run(3_000, next = { n++ }) {
            assertTrue("only a few around the shown one are kept", tape.items.size <= 4)
            val current = tape.current ?: return@run
            if (shown.lastOrNull() != current.value) shown += current.value
            tape.items.filter { it.id > current.id }.forEach { assertTrue("the next one waits its turn", !tape.isVisible(it)) }
            if (tape.x() == ribbon.toFloat()) still.merge(current.value, 1, Int::plus)
        }
        assertTrue("it moves on, got $shown", shown.size > 9)
        assertEquals(shown.indices.toList(), shown)
        shown.dropLast(1).forEach { assertTrue("$it stands still by the ribbon for over 3 s", still.getValue(it) * 16 > 3_000) }
    }

    @Test
    fun anItemSlidesInFromTheRight() {
        val tape = TickerTape<Int>()
        var n = 0
        var last = Float.MAX_VALUE
        var id = -1L
        tape.run(1_000, next = { n++ }) {
            val current = tape.current ?: return@run
            val x = tape.x()
            if (current.id != id) assertTrue("it comes from the right, was $x", x > viewport / 2f) else assertTrue("and never goes back", x <= last)
            id = current.id
            last = x
        }
        assertTrue(id > 1)
    }

    @Test
    fun aLongItemCrawlsToItsEndAndAShortOneIsReadSooner() {
        val widths = listOf(1_300, 800, 150)
        val content = { value: Int -> widths[value % 3] }
        val tape = TickerTape<Int>()
        var n = 0
        val frames = IntArray(3)
        val end = FloatArray(3) { Float.MAX_VALUE }
        tape.run(2_000, content, next = { n++ }) {
            val value = tape.current?.value?.takeIf { it < 3 } ?: return@run
            frames[value]++
            end[value] = minOf(end[value], tape.x(content) + content(value))
        }
        assertEquals("the end of a long one is shown", viewport.toFloat(), end[0], 0.5f)
        assertTrue("one that fits stays put", end[1] == 1_000f && end[2] == 350f)
        assertTrue("reading time follows the length: ${frames.toList()}", frames[0] > frames[1] && frames[1] > frames[2] && frames[2] * 16 > 3_000)
    }

    @Test
    fun aSectionChangeShowsABumperAndTheItemIsReadFromItsStart() {
        val tape = TickerTape<Int> { if (it / 3 % 2 == 0) "NFL" else "NEWS" }
        var n = 0
        var bumpers = 0
        var last: TickerTape.Item<Int>? = null
        tape.run(5_000, next = { n++ }) {
            val bumper = tape.bumper
            if (bumper != null && last == null) {
                bumpers++
                assertEquals("only where the section changes", 0, bumper.value % 3)
                assertTrue("the ribbon waits until it is covered", tape.current!!.value < bumper.value)
            }
            if (bumper == null && last != null) {
                assertEquals(last, tape.current)
                assertEquals("the item stands by the ribbon", ribbon.toFloat(), tape.x(), 0.01f)
            }
            last = bumper
        }
        assertTrue(bumpers > 4)
    }

    @Test
    fun nothingToShowIsFine() {
        val tape = TickerTape<Int>()
        tape.run(10, next = { null })
        assertTrue(tape.items.isEmpty())
    }
}
