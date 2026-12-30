package dev.buildgate.app.shared.ui

/** One page of a list. A [requestedPage] past the end becomes the last page, because lists shrink on refresh. */
class PageSlice(val total: Int, val size: Int, requestedPage: Int) {
    val pageCount: Int = ((total + size - 1) / size).coerceAtLeast(1)
    val page: Int = requestedPage.coerceIn(0, pageCount - 1)
    private val start: Int = page * size

    /** Position of the first and last item on this page, counted from 1. */
    val first: Int = if (total == 0) 0 else start + 1
    val last: Int = (start + size).coerceAtMost(total)

    fun <T> of(items: List<T>): List<T> = items.drop(start).take(size)

    /** The page that holds the item now at the top, once pages have [newSize] items. */
    fun pageAfterResize(newSize: Int): Int = start / newSize
}
