package io.github.dominikponniah.verso

import io.github.dominikponniah.verso.data.ThumbHash
import io.github.dominikponniah.verso.data.TimelineIndex
import io.github.dominikponniah.verso.data.localTime
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineTest {
    @Test
    fun photosAreFoundInTheirMonths() {
        val index = TimelineIndex(listOf("2024-01-01", "2024-02-01", "2024-03-01"), listOf(2, 5, 1), 3)
        assertEquals(8, index.total)
        assertEquals(1, index.lead)
        assertEquals(9, index.cells)
        assertEquals(0 to 1, index.locate(1))
        assertEquals(1 to 0, index.locate(2))
        assertEquals(1 to 4, index.locate(6))
        assertEquals(2 to 0, index.locate(7))
    }

    @Test
    fun timeIsWhereThePhotoWasTaken() {
        assertEquals("2025-01-01T01:30+02:00", localTime("2024-12-31T23:30:00.000Z", 2.0).toString())
    }

    @Test
    fun thumbHashDecodes() {
        // The reference implementation's own example.
        val picture = ThumbHash.decode(java.util.Base64.getDecoder().decode("1QcSHQRnh493V4dIh4eXh1h4kJUI"))!!
        assertEquals(32, maxOf(picture.width, picture.height))
        assertEquals(picture.width * picture.height, picture.argb.size)
        assertEquals(255, picture.argb[0] ushr 24)
    }
}
