package fr.shikkanime.jobs.platforms

import fr.shikkanime.models.AgeRating
import fr.shikkanime.models.Genre
import org.junit.jupiter.api.DisplayName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@DisplayName("tests for the metadata normalizer")
class MetadataNormalizerTest {

    @Test
    @DisplayName("should normalize age ratings across streaming platform formats")
    fun `should normalize age ratings across streaming platform formats`() {
        assertEquals(AgeRating.ALL, parseAgeRating("Tous"))
        assertEquals(AgeRating.ALL, parseAgeRating("0+"))
        assertEquals(AgeRating.AGE_10, parseAgeRating("TV-PG"))
        assertEquals(AgeRating.AGE_12, parseAgeRating("12+"))
        assertEquals(AgeRating.AGE_12, parseAgeRating("TV-14"))
        assertEquals(AgeRating.AGE_16, parseAgeRating("16+"))
        assertEquals(AgeRating.AGE_16, parseAgeRating("16"))
        assertEquals(AgeRating.AGE_16, parseAgeRating("M2"))
        assertEquals(AgeRating.AGE_18, parseAgeRating("18+"))
        assertEquals(AgeRating.AGE_18, parseAgeRating("TV-MA"))
        assertNull(parseAgeRating("NR"))
        assertNull(parseAgeRating("   "))
        assertNull(parseAgeRating(null))
    }

    @Test
    @DisplayName("should normalize multi-language genres and ignore meta or seasonal tags")
    fun `should normalize multi-language genres and ignore meta or seasonal tags`() {
        val genres = parseGenres(
            listOf(
                "Animation japonaise",
                "Anime",
                "av_genre_anime",
                "av_genre_action",
                "Fantastique",
                "Comédie",
                "Supernaturel",
                "Shônen",
                "summer-2025",
                "fall-2025"
            )
        )

        assertEquals(
            setOf(
                Genre.ACTION,
                Genre.FANTASY,
                Genre.COMEDY,
                Genre.SUPERNATURAL,
                Genre.SHONEN
            ),
            genres
        )
    }

    @Test
    @DisplayName("should accept http and https urls and reject unsafe or malformed ones")
    fun `should accept http and https urls and reject unsafe or malformed ones`() {
        assertEquals(
            "https://animationdigitalnetwork.com/video/1311-tougen-anki",
            sanitizeUrl("  https://animationdigitalnetwork.com/video/1311-tougen-anki  ")
        )
        assertNull(sanitizeUrl("javascript:alert(1)"))
        assertNull(sanitizeUrl("/video/1311-tougen-anki"))
        assertNull(sanitizeUrl("https://" + "a".repeat(1000)))
        assertNull(sanitizeUrl("   "))
        assertNull(sanitizeUrl(null))
    }

    @Test
    @DisplayName("should sanitize and bound studio names")
    fun `should sanitize and bound studio names`() {
        assertEquals("Studio Hibari", sanitizeStudio("  Studio\u00A0Hibari \n"))
        assertEquals(255, sanitizeStudio("A".repeat(300))?.length)
        assertNull(sanitizeStudio("   "))
        assertNull(sanitizeStudio(null))
    }
}
