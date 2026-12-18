package com.cosmos.unreddit.data.remote

import com.cosmos.unreddit.data.remote.api.imgur.model.Album
import com.cosmos.unreddit.data.remote.api.reddit.model.Listing
import com.cosmos.unreddit.data.remote.api.reddit.model.MoreChild
import com.cosmos.unreddit.di.NetworkModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parses JSON with the app's real Moshi instances. Neither instance has a reflection
 * fallback, so these tests also prove that compile-time adapter generation is working.
 */
class JsonParsingTest {

    private val redditMoshi = NetworkModule.provideRedditMoshi()
    private val imgurMoshi = NetworkModule.provideImgurMoshi()

    @Test
    fun `reddit listing with polymorphic more child`() {
        val json = """
            {
              "kind": "Listing",
              "data": {
                "modhash": null,
                "dist": 1,
                "after": "t1_after",
                "before": null,
                "children": [
                  {
                    "kind": "more",
                    "data": {
                      "count": 3,
                      "name": "t1_abc",
                      "id": "abc",
                      "depth": 1,
                      "parent_id": "t3_post",
                      "children": ["c1", "c2", "c3"]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val listing = redditMoshi.adapter(Listing::class.java).fromJson(json)!!

        assertEquals("Listing", listing.kind)
        assertEquals("t1_after", listing.data.after)
        assertNull(listing.data.before)
        val more = listing.data.children.single() as MoreChild
        assertEquals(3, more.data.count)
        assertEquals("t3_post", more.data.parentId)
        assertEquals(listOf("c1", "c2", "c3"), more.data.children)
    }

    @Test
    fun `imgur album object goes through the AlbumData qualifier`() {
        val json = """
            {
              "data": {
                "count": 1,
                "images": [
                  {"hash": "h1", "description": null, "size": 10, "ext": ".jpg", "prefer_video": false}
                ]
              },
              "success": true,
              "status": 200
            }
        """.trimIndent()

        val album = imgurMoshi.adapter(Album::class.java).fromJson(json)!!

        assertTrue(album.success)
        assertEquals(1, album.data.count)
        assertEquals("h1", album.data.images.single().hash)
    }

    @Test
    fun `imgur album with empty array data falls back to an empty album`() {
        val json = """{"data": [], "success": true, "status": 200}"""

        val album = imgurMoshi.adapter(Album::class.java).fromJson(json)!!

        assertEquals(0, album.data.count)
        assertTrue(album.data.images.isEmpty())
    }
}
