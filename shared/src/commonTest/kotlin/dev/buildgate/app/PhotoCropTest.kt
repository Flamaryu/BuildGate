package dev.buildgate.app

import dev.buildgate.app.shared.media.PhotoCrop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhotoCropTest {
    private val wide = PhotoCrop(400, 200)

    @Test
    fun itStartsWithTheMiddleOfThePhotoFillingTheFrame() {
        assertEquals(listOf(100, 0, 200), wide.source())
        assertEquals(listOf(0, 50, 100), PhotoCrop(100, 200).source())
    }

    @Test
    fun draggingThePhotoRightShowsMoreOfItsLeft() = assertEquals(listOf(50, 0, 200), wide.moved(panX = 0.25f).source())

    @Test
    fun thePhotoAlwaysCoversTheFrame() {
        assertEquals(listOf(0, 0, 200), wide.moved(panX = 9f, panY = 9f).source())
        assertEquals(listOf(200, 0, 200), wide.moved(panX = -9f, panY = -9f).source())
        // Zooming back out must pull a photo parked at its edge back into the frame.
        val parked = wide.moved(zoomBy = 4f).moved(panX = -9f, panY = -9f).moved(zoomBy = 0.01f)
        assertEquals(listOf(200, 0, 200), parked.source())
    }

    @Test
    fun zoomStaysWithinItsLimits() {
        assertEquals(PhotoCrop.MAX_ZOOM, wide.moved(zoomBy = 100f).zoom)
        assertEquals(1f, wide.moved(zoomBy = 0.1f).zoom)
        assertEquals(listOf(150, 50, 100), wide.zoomedTo(2f).source())
    }

    /** What is under the fingers stays under them. */
    @Test
    fun pinchingZoomsAroundTheFingers() {
        val zoomed = PhotoCrop(200, 200).moved(zoomBy = 2f, aroundX = -0.5f, aroundY = -0.5f)
        assertEquals(listOf(0, 0, 100), zoomed.source())
    }

    @Test
    fun theCutNeverLeavesThePhoto() {
        val odd = PhotoCrop(1601, 977).moved(panX = -9f, panY = -9f, zoomBy = 1.37f)
        val (left, top, side) = odd.source()
        assertTrue(left >= 0 && top >= 0 && left + side <= 1601 && top + side <= 977)
    }
}
