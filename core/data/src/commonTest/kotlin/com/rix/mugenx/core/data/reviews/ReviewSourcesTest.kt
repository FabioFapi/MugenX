package com.rix.mugenx.core.data.reviews

import com.rix.mugenx.core.data.myanimelist.parseReviews
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReviewSourcesTest {
    private val json = Json { ignoreUnknownKeys = true }

    private val page = """
        {
          "pagination": { "last_visible_page": 3, "has_next_page": true, "current_page": 1, "items": { "count": 3, "total": 57, "per_page": 20 } },
          "data": [
            { "mal_id": 11, "url": "https://myanimelist.net/reviews.php?id=11", "type": "anime", "reactions": { "overall": 9 },
              "date": "2021-04-17T00:00:00+00:00", "review": "A very good show.\nWorth it.", "score": 9, "tags": ["Recommended"],
              "is_spoiler": false, "is_preliminary": false, "episodes_watched": 24,
              "user": { "url": "https://myanimelist.net/profile/a", "username": "Alice",
                        "images": { "jpg": { "image_url": "https://cdn.myanimelist.net/a.jpg" }, "webp": { "image_url": "https://cdn.myanimelist.net/a.webp" } } } },
            { "mal_id": 12, "review": "The ending: he dies.", "score": 4, "is_spoiler": true, "user": { "username": "Bob" } },
            { "mal_id": 13, "review": "   ", "score": 5, "is_spoiler": false, "user": { "username": "Eve" } },
            { "mal_id": 14, "review": "No vote, no avatar.", "score": 0, "user": { "username": "Dan", "images": { "jpg": { "image_url": "" } } } }
          ]
        }
    """.trimIndent()

    @Test
    fun `jikan page - reviews, authors, votes and the total`() {
        val result = parseReviews(json, page)
        assertEquals(57, result.total)
        assertEquals(listOf(11, 14), result.reviews.map { it.id })
        val first = result.reviews.first()
        assertEquals("Alice", first.author)
        assertEquals("https://cdn.myanimelist.net/a.jpg", first.avatarUrl)
        assertEquals(9, first.score)
        assertEquals("2021-04-17T00:00:00+00:00", first.dateIso)
    }

    @Test
    fun `jikan page - spoilers and empty reviews are dropped, a zero vote is no vote`() {
        val result = parseReviews(json, page)
        assertTrue(result.reviews.none { it.id == 12 || it.id == 13 })
        val last = result.reviews.last()
        assertNull(last.score)
        assertNull(last.avatarUrl)
    }

    @Test
    fun `jikan page - the total is never below what came`() {
        val result = parseReviews(json, """{ "data": [ { "mal_id": 1, "review": "x" }, { "mal_id": 2, "review": "y" } ] }""")
        assertEquals(2, result.total)
    }

    @Test
    fun `jikan page - an empty answer is no reviews`() {
        assertEquals(0, parseReviews(json, """{ "data": [] }""").reviews.size)
    }

    private fun source(source: ReviewSource, reviews: Int, score: Double? = 8.0) = TitleReviews(
        source = source, score = score, voteCount = 10,
        reviews = (1..reviews).map { TitleReview("$source-$it", "a", null, null, null, "text", null, null) },
        totalReviews = reviews, pageUrl = "p", reviewsUrl = "r",
    )

    @Test
    fun `sources with reviews come first, each group as AniList, MyAnimeList, TMDB`() {
        val ordered = orderSources(
            listOf(
                source(ReviewSource.TMDB, 3),
                source(ReviewSource.MYANIMELIST, 20),
                source(ReviewSource.ANILIST, 1),
            ),
        )
        assertEquals(listOf(ReviewSource.ANILIST, ReviewSource.MYANIMELIST, ReviewSource.TMDB), ordered.map { it.source })
    }

    @Test
    fun `a source with only a score goes after those with reviews`() {
        val ordered = orderSources(listOf(source(ReviewSource.ANILIST, 0), source(ReviewSource.MYANIMELIST, 5)))
        assertEquals(listOf(ReviewSource.MYANIMELIST, ReviewSource.ANILIST), ordered.map { it.source })
    }

    @Test
    fun `a source with neither score nor reviews is left out`() {
        val ordered = orderSources(listOf(source(ReviewSource.ANILIST, 0, score = null), source(ReviewSource.TMDB, 2)))
        assertEquals(listOf(ReviewSource.TMDB), ordered.map { it.source })
    }
}
