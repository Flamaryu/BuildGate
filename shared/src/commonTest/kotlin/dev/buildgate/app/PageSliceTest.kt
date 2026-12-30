package dev.buildgate.app

import dev.buildgate.app.shared.ui.PageSlice
import kotlin.test.Test
import kotlin.test.assertEquals

class PageSliceTest {
    private val items = (1..20).toList()

    @Test
    fun eachPageHoldsItsOwnItemsAndTheLastHoldsTheRest() {
        assertEquals((1..9).toList(), PageSlice(20, 9, 0).of(items))
        assertEquals((10..18).toList(), PageSlice(20, 9, 1).of(items))
        assertEquals(listOf(19, 20), PageSlice(20, 9, 2).of(items))
        assertEquals(3, PageSlice(20, 9, 0).pageCount)
    }

    @Test
    fun anExactFitAddsNoEmptyPage() = assertEquals(2, PageSlice(18, 9, 0).pageCount)

    /** A refresh can shorten the list while someone is on its last page. */
    @Test
    fun aPagePastTheEndShowsTheLastPage() {
        val slice = PageSlice(10, 9, 5)
        assertEquals(1, slice.page)
        assertEquals(listOf(10), slice.of((1..10).toList()))
    }

    @Test
    fun anEmptyListIsOneEmptyPage() {
        val slice = PageSlice(0, 9, 3)
        assertEquals(1, slice.pageCount)
        assertEquals(emptyList(), slice.of(emptyList<Int>()))
    }

    @Test
    fun theRangeIsWrittenForPeople() {
        val slice = PageSlice(20, 9, 2)
        assertEquals(19 to 20, slice.first to slice.last)
    }

    @Test
    fun changingTheSizeKeepsTheSameItemsInView() {
        assertEquals(1, PageSlice(60, 9, 2).pageAfterResize(18))
        assertEquals(2, PageSlice(60, 18, 1).pageAfterResize(9))
    }
}
