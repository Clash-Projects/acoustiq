package com.clashprojects.acoustiq

import com.clashprojects.acoustiq.online.ArtistOnlineParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistOnlineParsersTest {

    @Test
    fun deezerArtistPicksHighestFanCountAmongExactMatches() {
        val json = """
            {
              "data": [
                {
                  "name": "Arijit Singh",
                  "nb_fan": 51,
                  "picture_xl": "https://cdn-images.dzcdn.net/images/artist/smalldup/1000x1000.jpg"
                },
                {
                  "name": "Arijit Singh",
                  "nb_fan": 234760,
                  "picture_xl": "https://cdn-images.dzcdn.net/images/artist/realarijit/1000x1000.jpg"
                },
                {
                  "name": "Sachin-Jigar",
                  "nb_fan": 999999,
                  "picture_xl": "https://cdn-images.dzcdn.net/images/artist/other/1000x1000.jpg"
                }
              ]
            }
        """.trimIndent()

        val result = ArtistOnlineParsers.parseDeezerArtistPhoto(json, "Arijit Singh")
        assertEquals("https://cdn-images.dzcdn.net/images/artist/realarijit/1000x1000.jpg", result)
    }

    @Test
    fun deezerArtistRejectsBlankAndPlaceholderImages() {
        val json = """
            {
              "data": [
                {
                  "name": "Coldplay",
                  "nb_fan": 18533404,
                  "picture_xl": "https://cdn-images.dzcdn.net/images/artist//1000x1000.jpg"
                },
                {
                  "name": "Coldplay",
                  "nb_fan": 500,
                  "picture_xl": "https://cdn-images.dzcdn.net/images/artist/d41d8cd98f00b204e9800998ecf8427e/1000x1000.jpg"
                }
              ]
            }
        """.trimIndent()

        assertNull(ArtistOnlineParsers.parseDeezerArtistPhoto(json, "Coldplay"))
    }

    @Test
    fun deezerArtistHandlesPunctuationAndSpaceCollapsedNames() {
        val json = """
            {
              "data": [
                {
                  "name": "AC/DC",
                  "nb_fan": 5000000,
                  "picture_big": "https://cdn-images.dzcdn.net/images/artist/acdc/500x500.jpg"
                }
              ]
            }
        """.trimIndent()

        assertEquals(
            "https://cdn-images.dzcdn.net/images/artist/acdc/500x500.jpg",
            ArtistOnlineParsers.parseDeezerArtistPhoto(json, "ACDC"),
        )
    }

    @Test
    fun deezerArtistReturnsNullWhenNoExactMatch() {
        val json = """
            {
              "data": [
                {
                  "name": "Katy Perry",
                  "nb_fan": 9870240,
                  "picture_xl": "https://cdn-images.dzcdn.net/images/artist/katy/1000x1000.jpg"
                }
              ]
            }
        """.trimIndent()

        assertNull(ArtistOnlineParsers.parseDeezerArtistPhoto(json, "Dua Lipa"))
    }

    @Test
    fun wikipediaAcceptsStandardMusicArticleAndTrimsToTwoSentences() {
        val json = """
            {
              "type": "standard",
              "title": "KR${'$'}NA",
              "description": "Indian rapper",
              "extract": "Krishna Kaul, known professionally as KR${'$'}NA, is an Indian rapper and songwriter. He is one of the earliest rappers to emerge in the Indian hip hop scene. He has released multiple acclaimed albums over the last decade."
            }
        """.trimIndent()

        val bio = ArtistOnlineParsers.parseWikipediaArtistBio(json, "KR\$NA")
        assertEquals(
            "Krishna Kaul, known professionally as KR\$NA, is an Indian rapper and songwriter. He is one of the earliest rappers to emerge in the Indian hip hop scene.",
            bio,
        )
    }

    @Test
    fun wikipediaAcceptsParenthesizedDisambiguatedArtistTitle() {
        val json = """
            {
              "type": "standard",
              "title": "Future (rapper)",
              "description": "American rapper and singer",
              "extract": "Nayvadius DeMun Cash, known professionally as Future, is an American rapper."
            }
        """.trimIndent()

        assertEquals(
            "Nayvadius DeMun Cash, known professionally as Future, is an American rapper.",
            ArtistOnlineParsers.parseWikipediaArtistBio(json, "Future"),
        )
    }

    @Test
    fun wikipediaRejectsNonMusicAndDisambiguationPages() {
        val futureTime = """
            {
              "type": "standard",
              "title": "Future",
              "description": "Time after the present",
              "extract": "The future is the time after the present. Its arrival is considered inevitable."
            }
        """.trimIndent()
        val drakeDisambig = """
            {
              "type": "disambiguation",
              "title": "Drake",
              "description": "Topics referred to by the same term",
              "extract": "Drake may refer to a male duck or a musician."
            }
        """.trimIndent()
        val wrongTitle = """
            {
              "type": "standard",
              "title": "Badshah of Delhi",
              "description": "Indian singer",
              "extract": "Some unrelated entry."
            }
        """.trimIndent()

        assertNull(ArtistOnlineParsers.parseWikipediaArtistBio(futureTime, "Future"))
        assertNull(ArtistOnlineParsers.parseWikipediaArtistBio(drakeDisambig, "Drake"))
        assertNull(ArtistOnlineParsers.parseWikipediaArtistBio(wrongTitle, "Badshah"))
    }

    @Test
    fun artistStorageKeyIsDeterministicAndFilesystemSafe() {
        val k1 = ArtistOnlineParsers.artistStorageKey("KR\$NA")
        val k2 = ArtistOnlineParsers.artistStorageKey(" kr\$na ")
        val k3 = ArtistOnlineParsers.artistStorageKey("AC/DC")

        assertEquals(k1, k2)
        assertNotEquals(k1, k3)
        assertTrue(k1.matches(Regex("[0-9a-f]{24}")))
    }
}
