package fr.shikkanime.jobs.platforms

import fr.shikkanime.models.AgeRating
import fr.shikkanime.models.Genre
import java.net.URI
import java.text.Normalizer

private const val MAX_URL_LENGTH = 1000
private const val MAX_STUDIO_LENGTH = 255
private val ALLOWED_URL_SCHEMES = setOf("http", "https")
private val DIACRITIC_REGEX = Regex("""\p{M}+""")
private val WHITESPACE_REGEX = Regex("""\s+""")
private val GENRE_SEPARATOR_REGEX = Regex("""[\s_-]+""")
private val AGE_NUMBER_REGEX = Regex("""^(\d{1,2})\+?$""")
private val IGNORED_AGE_RATINGS = setOf("NR", "UNRATED", "NON CLASSE", "N/A")

private val NAMED_AGE_RATINGS = mapOf(
    "ALL" to AgeRating.ALL,
    "TOUS" to AgeRating.ALL,
    "TOUT PUBLIC" to AgeRating.ALL,
    "TP" to AgeRating.ALL,
    "U" to AgeRating.ALL,
    "G" to AgeRating.ALL,
    "TV-Y" to AgeRating.ALL,
    "TV-G" to AgeRating.ALL,
    "TV-Y7" to AgeRating.AGE_10,
    "TV-PG" to AgeRating.AGE_10,
    "PG" to AgeRating.AGE_10,
    "TV-14" to AgeRating.AGE_12,
    "PG-13" to AgeRating.AGE_12,
    "M1" to AgeRating.AGE_12,
    "R" to AgeRating.AGE_16,
    "M2" to AgeRating.AGE_16,
    "TV-MA" to AgeRating.AGE_18,
    "NC-17" to AgeRating.AGE_18,
    "X" to AgeRating.AGE_18,
    "M3" to AgeRating.AGE_18
)

private val GENRE_ALIASES = mapOf(
    "action" to Genre.ACTION,
    "adventure" to Genre.ADVENTURE,
    "aventure" to Genre.ADVENTURE,
    "abenteuer" to Genre.ADVENTURE,
    "comedy" to Genre.COMEDY,
    "comedie" to Genre.COMEDY,
    "komodie" to Genre.COMEDY,
    "drama" to Genre.DRAMA,
    "drame" to Genre.DRAMA,
    "ecchi" to Genre.ECCHI,
    "fantasy" to Genre.FANTASY,
    "fantastique" to Genre.FANTASY,
    "fantaisie" to Genre.FANTASY,
    "harem" to Genre.HAREM,
    "historical" to Genre.HISTORICAL,
    "historique" to Genre.HISTORICAL,
    "histoire" to Genre.HISTORICAL,
    "history" to Genre.HISTORICAL,
    "horror" to Genre.HORROR,
    "horreur" to Genre.HORROR,
    "epouvante" to Genre.HORROR,
    "isekai" to Genre.ISEKAI,
    "josei" to Genre.JOSEI,
    "kids" to Genre.KIDS,
    "jeunesse" to Genre.KIDS,
    "enfant" to Genre.KIDS,
    "enfants" to Genre.KIDS,
    "family" to Genre.KIDS,
    "famille" to Genre.KIDS,
    "familie" to Genre.KIDS,
    "kinder" to Genre.KIDS,
    "martial arts" to Genre.MARTIAL_ARTS,
    "arts martiaux" to Genre.MARTIAL_ARTS,
    "kampfkunst" to Genre.MARTIAL_ARTS,
    "mecha" to Genre.MECHA,
    "military" to Genre.MILITARY,
    "militaire" to Genre.MILITARY,
    "war" to Genre.MILITARY,
    "guerre" to Genre.MILITARY,
    "military and war" to Genre.MILITARY,
    "music" to Genre.MUSIC,
    "musique" to Genre.MUSIC,
    "musical" to Genre.MUSIC,
    "musik" to Genre.MUSIC,
    "mystery" to Genre.MYSTERY,
    "mystere" to Genre.MYSTERY,
    "enquete" to Genre.MYSTERY,
    "policier" to Genre.MYSTERY,
    "crime" to Genre.MYSTERY,
    "krimi" to Genre.MYSTERY,
    "psychological" to Genre.PSYCHOLOGICAL,
    "psychologique" to Genre.PSYCHOLOGICAL,
    "psychologie" to Genre.PSYCHOLOGICAL,
    "romance" to Genre.ROMANCE,
    "romantique" to Genre.ROMANCE,
    "romantik" to Genre.ROMANCE,
    "school" to Genre.SCHOOL,
    "ecole" to Genre.SCHOOL,
    "vie scolaire" to Genre.SCHOOL,
    "scolaire" to Genre.SCHOOL,
    "schule" to Genre.SCHOOL,
    "sci fi" to Genre.SCI_FI,
    "science fiction" to Genre.SCI_FI,
    "sf" to Genre.SCI_FI,
    "seinen" to Genre.SEINEN,
    "shojo" to Genre.SHOJO,
    "shoujo" to Genre.SHOJO,
    "shonen" to Genre.SHONEN,
    "shounen" to Genre.SHONEN,
    "slice of life" to Genre.SLICE_OF_LIFE,
    "tranche de vie" to Genre.SLICE_OF_LIFE,
    "alltagsleben" to Genre.SLICE_OF_LIFE,
    "alltag" to Genre.SLICE_OF_LIFE,
    "sports" to Genre.SPORTS,
    "sport" to Genre.SPORTS,
    "supernatural" to Genre.SUPERNATURAL,
    "supernaturel" to Genre.SUPERNATURAL,
    "surnaturel" to Genre.SUPERNATURAL,
    "ubernaturlich" to Genre.SUPERNATURAL,
    "thriller" to Genre.THRILLER,
    "suspense" to Genre.THRILLER
)

/**
 * Removes Unicode combining marks from [raw] so accented platform labels match plain keys.
 *
 * @param raw source text harvested from a platform.
 * @return the accent-stripped text.
 */
private fun stripDiacritics(raw: String): String =
    Normalizer.normalize(raw, Normalizer.Form.NFD).replace(DIACRITIC_REGEX, "")

/**
 * Normalizes a raw age rating token for lookup in [NAMED_AGE_RATINGS].
 *
 * @param raw raw rating string from a platform.
 * @return trimmed uppercase token without diacritics, or `null` when blank.
 */
private fun normalizeAgeToken(raw: String): String? =
    stripDiacritics(raw)
        .trim()
        .replace(WHITESPACE_REGEX, " ")
        .uppercase()
        .takeIf(String::isNotEmpty)

/**
 * Buckets a numeric minimum age from any platform scale onto [AgeRating].
 *
 * @param age parsed viewer age in years.
 * @return the matching [AgeRating] tier.
 */
private fun ageBucket(age: Int): AgeRating =
    when {
        age <= 6 -> AgeRating.ALL
        age <= 10 -> AgeRating.AGE_10
        age <= 14 -> AgeRating.AGE_12
        age <= 17 -> AgeRating.AGE_16
        else -> AgeRating.AGE_18
    }

/**
 * Resolves a single raw platform genre label or identifier to a canonical [Genre].
 *
 * @param raw localized label or Prime Video `av_genre_*` identifier.
 * @return matching [Genre], or `null` for meta-tags such as `"Anime"` or seasonal keywords.
 */
private fun parseGenre(raw: String): Genre? {
    val cleaned = stripDiacritics(raw)
        .trim()
        .lowercase()
        .removePrefix("av_genre_")
        .replace(GENRE_SEPARATOR_REGEX, " ")
        .trim()

    return GENRE_ALIASES[cleaned]
}

/**
 * Validates and trims a series page URL harvested from an external platform.
 *
 * Only well-formed `http` and `https` URLs carrying a host and fitting within the persistence column
 * limit are kept; `javascript:`, relative paths, and overlong values become `null`.
 *
 * @param raw candidate URL string.
 * @return sanitized URL string, or `null` when missing or unsafe.
 */
internal fun sanitizeUrl(raw: String?): String? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_URL_LENGTH }
        ?: return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme !in ALLOWED_URL_SCHEMES || uri.host.isNullOrBlank())
        return null

    return trimmed
}

/**
 * Sanitizes an animation studio name harvested from a platform.
 *
 * @param raw raw studio name.
 * @return flattened non-blank studio name capped at the database column length, or `null`.
 */
internal fun sanitizeStudio(raw: String?): String? =
    raw.sanitizeText()?.trim()?.takeIf(String::isNotEmpty)?.take(MAX_STUDIO_LENGTH)

/**
 * Normalizes a platform maturity rating (`"16+"`, `"16"`, `"TV-14"`, `"Tous"`, `"M2"`…) onto
 * [AgeRating].
 *
 * @param raw raw maturity label or numeric age string.
 * @return the canonical [AgeRating], or `null` when absent or unmapped.
 */
internal fun parseAgeRating(raw: String?): AgeRating? {
    val token = raw?.let(::normalizeAgeToken)
        ?.takeUnless(IGNORED_AGE_RATINGS::contains)
        ?: return null

    NAMED_AGE_RATINGS[token]?.let { return it }

    return AGE_NUMBER_REGEX.matchEntire(token)
        ?.groupValues
        ?.get(1)
        ?.toIntOrNull()
        ?.let(::ageBucket)
}

/**
 * Normalizes raw genre labels and platform tags into a set of canonical [Genre] values.
 *
 * Unknown tags (such as `"Animation japonaise"`, `"Anime"`, or Crunchyroll `"summer-2025"`
 * season keywords) are ignored.
 *
 * @param rawValues raw genre labels or tag identifiers harvested from a platform.
 * @return deduplicated canonical [Genre] set.
 */
internal fun parseGenres(rawValues: Iterable<String>): Set<Genre> =
    rawValues.mapNotNull(::parseGenre).toSet()
