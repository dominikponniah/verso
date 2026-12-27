package io.github.dominikponniah.verso

import io.github.dominikponniah.verso.data.sameOrigin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URL

class SameOriginTest {
    private val server = URL("https://photos.example/api/assets/1/video/playback")

    @Test
    fun theSameServerIsFollowed() {
        assertTrue(sameOrigin(server, URL("https://PHOTOS.example:443/elsewhere")))
    }

    @Test
    fun anotherHostSchemeOrPortIsNot() {
        assertFalse(sameOrigin(server, URL("https://cdn.example/video")))
        assertFalse(sameOrigin(server, URL("http://photos.example/video")))
        assertFalse(sameOrigin(server, URL("https://photos.example:8443/video")))
    }
}
