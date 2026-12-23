package fr.shikkanime.jobs.platforms.impl

import fr.shikkanime.models.Country
import fr.shikkanime.models.Locale
import java.time.format.DateTimeFormatter

// Prime Video portrait posters (`poster2x3` assets, 2000x3000) curated in the production
// database, indexed by compact show identifier. Shows absent from this map fall back to the
// center-cropped packshot.
internal val DEFAULT_PRIME_VIDEO_THUMBNAILS = mapOf(
    "0FHCA8284A4JP1BGB6EZM1UHXM" to
        "https://images-eu.ssl-images-amazon.com/images/S/pv-target-images/" +
            "14e3ba0d7a47b0d39c9734ba7d16ea233ed6b16936cb6d8c45a34cf8e02a1e6e.jpg",
    "0G5HKRN0W1F71INMKBJE3UJDL" to
        "https://m.media-amazon.com/images/S/pv-target-images/" +
            "0903a8ee4fc60a17cc409aa83ec0b011852310a1c034864e05c459d532ea5f7b.jpg",
    "0GMSR5WMNJ6EMYQRQ6Y2587WAF" to
        "https://images-eu.ssl-images-amazon.com/images/S/pv-target-images/" +
            "3e7d1cac716822d6c04c861587d13fb7e34257188ea0661515ffe737a11c21bd.jpg",
    "0J35D20PPSSNACER7Z6BEAHQFW" to
        "https://images-eu.ssl-images-amazon.com/images/S/pv-target-images/" +
            "a63a0079db34affeb26672ff67b1847700a766b61acd54702f2d54109af16f7f.png",
    "0LW570H4NYAE6XSCD8I7KZMVNH" to
        "https://images-eu.ssl-images-amazon.com/images/S/pv-target-images/" +
            "4f82235783e63fa70ae6e3dfed772e75e78e3911625d504d9effaab4f0c04ad9.png",
    "0MRWXUDE3L303XFEJRNWB20S3O" to
        "https://images-eu.ssl-images-amazon.com/images/S/pv-target-images/" +
            "dc699c57fc921d616ba132ed6c082fbdbd9106e02516db611d2c9585c9624cbe.jpg",
    "0SMLN9RBRDL719Y0K5J00JHJ3G" to
        "https://m.media-amazon.com/images/S/pv-target-images/" +
            "b2874eea83724714a98402fbf1048b2f27430a2c09ebea33841ef3637df7e51e.jpg"
)

// Prime Video page identifiers of the anime catalog harvested by this platform.
internal val DEFAULT_PRIME_VIDEO_SHOW_IDS = setOf(
    "0FDNZG74Z3YIIIQ4HPWX966TO2",
    "0FHCA8284A4JP1BGB6EZM1UHXM",
    "0FYBTVJ1JB731K9U0XDE7U20F1",
    "0G5HKRN0W1F71INMKBJE3UJDL",
    "0GMSR5WMNJ6EMYQRQ6Y2587WAF",
    "0J35D20PPSSNACER7Z6BEAHQFW",
    "0JHJJJYBCOBY4LZFYHGU6JJDWX",
    "0K39YOLXXIAWD38NPGL4W9D6F2",
    "0KF5WYD9EMI7DIYOVTH56ANAN2",
    "0KFD79CBVX90IWRIG5NLAGJ7R1",
    "0LT5I796GDNEXFC0NA9A653MJR",
    "0LW570H4NYAE6XSCD8I7KZMVNH",
    "0MNO6WKB8I3016041RSOV5NKH4",
    "0MRWXUDE3L303XFEJRNWB20S3O",
    "0MWCE6QKWI8NTMW0R53A91T2HY",
    "0NDRDUXY9Z9S36DIFNZY6X3HD4",
    "0NV4FUWKV9BQN8VDIIH1DWEEHH",
    "0NYLPINCP0E62I4RU0VCLOK7EE",
    "0O1YMOCTYRHW1QWHTGOS6YASPJ",
    "0OTYB5HOFEGL63J0E2NDCL4UCM",
    "0QA3P8T387P0WAV0KXUYBWDDYR",
    "0QN9ZXJ935YBTNK8U9FV5OAX5B",
    "0QTHN6BJ67YJNWF5JMME3RK5D7",
    "0S1DSDV3YPNM8W8GZQK8FJTZ9H",
    "0S9PUSDV9DM67VQNLIRJJV5N9F",
    "0SMLN9RBRDL719Y0K5J00JHJ3G",
    "0TKRFV2FB8U18G5WS16GFOXNG2",
    "0TRGLGKLJS99OYM9647IM6Y1N0",
    "0U1JU7SSQMNO2O1760K77BR184"
)

// Release date formatters shared by every page language, tried after the language ones.
internal val PRIME_VIDEO_FALLBACK_DATE_FORMATTERS = listOf(
    DateTimeFormatter.ISO_LOCAL_DATE,
    DateTimeFormatter.ofPattern("MMMM d, uuuu", java.util.Locale.ENGLISH),
    DateTimeFormatter.ofPattern("d MMMM uuuu", java.util.Locale.FRENCH),
    DateTimeFormatter.ofPattern("d MMM uuuu", java.util.Locale.FRENCH)
)

// Track name to ISO 639-1 language code, covering the localized and native labels
// Prime Video publishes for audio tracks and subtitles.
internal val PRIME_VIDEO_TRACK_LANGUAGE_CODES = mapOf(
    "francais" to "fr", "francaise" to "fr",
    "french" to "fr", "franzosisch" to "fr", "francuski" to "fr",
    "japonais" to "ja", "japonaise" to "ja",
    "japanese" to "ja", "japanisch" to "ja", "japonski" to "ja", "日本語" to "ja",
    "anglais" to "en", "anglaise" to "en",
    "english" to "en", "englisch" to "en", "angielski" to "en",
    "allemand" to "de", "allemande" to "de",
    "german" to "de", "deutsch" to "de", "niemiecki" to "de",
    "espagnol" to "es", "espagnole" to "es",
    "spanish" to "es", "spanisch" to "es", "hiszpanski" to "es",
    "italien" to "it", "italienne" to "it",
    "italian" to "it", "italienisch" to "it", "wloski" to "it",
    "portugais" to "pt", "portugaise" to "pt",
    "portuguese" to "pt", "portugiesisch" to "pt", "portugalski" to "pt",
    "polonais" to "pl", "polonaise" to "pl",
    "polish" to "pl", "polnisch" to "pl",
    "coreen" to "ko", "coreenne" to "ko",
    "korean" to "ko", "koreanisch" to "ko", "koreanski" to "ko", "한국어" to "ko",
    "chinois" to "zh", "chinoise" to "zh",
    "chinese" to "zh", "chinesisch" to "zh", "chinski" to "zh", "中文" to "zh",
    "neerlandais" to "nl", "neerlandaise" to "nl",
    "dutch" to "nl", "niederlandisch" to "nl", "holenderski" to "nl",
    "russe" to "ru", "russian" to "ru", "russisch" to "ru",
    "rosyjski" to "ru", "русский" to "ru",
    "suedois" to "sv", "suedoise" to "sv",
    "swedish" to "sv", "schwedisch" to "sv", "szwedzki" to "sv", "svenska" to "sv",
    "danois" to "da", "danish" to "da", "danisch" to "da",
    "dunski" to "da", "dansk" to "da",
    "norvegien" to "no", "norwegian" to "no", "norwegisch" to "no",
    "norweski" to "no", "norsk" to "no",
    "finnois" to "fi", "finnish" to "fi", "finnisch" to "fi",
    "finski" to "fi", "suomi" to "fi",
    "tcheque" to "cs", "czech" to "cs", "tschechisch" to "cs",
    "czeski" to "cs", "cestina" to "cs",
    "hongrois" to "hu", "hungarian" to "hu", "ungarisch" to "hu",
    "wegierski" to "hu", "magyar" to "hu",
    "roumain" to "ro", "roumaine" to "ro", "romanian" to "ro",
    "rumannisch" to "ro", "rumunski" to "ro", "romana" to "ro",
    "turc" to "tr", "turque" to "tr", "turkish" to "tr",
    "turkisch" to "tr", "turecki" to "tr", "turkce" to "tr",
    "thailandais" to "th", "thai" to "th", "thailandisch" to "th",
    "tajski" to "th", "ไทย" to "th",
    "indonesien" to "id", "indonesian" to "id", "indonesisch" to "id",
    "indonezyjski" to "id", "bahasa indonesia" to "id",
    "malais" to "ms", "malay" to "ms", "malaiisch" to "ms", "malajski" to "ms",
    "hindi" to "hi", "हिन्दी" to "hi", "हिंदी" to "hi",
    "arabe" to "ar", "arabic" to "ar", "arabisch" to "ar",
    "arabski" to "ar", "العربية" to "ar",
    "hebreu" to "he", "hebrew" to "he", "hebraisch" to "he",
    "hebrajski" to "he", "עברית" to "he",
    "ukrainien" to "uk", "ukrainian" to "uk", "ukrainisch" to "uk",
    "ukrainski" to "uk", "українська" to "uk",
    "grec" to "el", "greek" to "el", "griechisch" to "el",
    "grecki" to "el", "ελληνικά" to "el",
    "vietnamien" to "vi", "vietnamese" to "vi", "vietnamesisch" to "vi",
    "wietnamski" to "vi", "tieng viet" to "vi"
)

/**
 * Resolves the page language segment of a country distribution.
 *
 * @param country Target country distribution.
 * @return The language prefix of the country default locale, lowercased.
 */
internal fun primeVideoPageLanguage(country: Country): String =
    country.defaultLocale.code
        .substringBefore('-')
        .lowercase()

/**
 * Maps a Prime Video audio or subtitle track name to its ISO 639-1 language code.
 *
 * Track names are rendered in the page language but some languages keep their native name
 * (`日本語` on a French page); both localized and native labels are recognized. Decorations
 * such as `[Audiodescription]`, `[CC]`, `[auto]` and `Dialogue Boost` qualifiers are ignored.
 *
 * @param name The raw track name of the platform.
 * @return The ISO 639-1 language code, or `null` when the name is unknown.
 */
internal fun primeVideoTrackLanguage(name: String): String? =
    PRIME_VIDEO_TRACK_LANGUAGE_CODES[normalizeTrackName(name)]

/**
 * Resolves the canonical [Locale] of an audio track language for a country distribution.
 *
 * The French audio of a Francophone distribution resolves to the default locale of the
 * country (so `fr-BE` keeps its own locale); the other languages resolve to their canonical
 * locale of the [Locale] enum, and unmapped languages return `null`.
 *
 * @param language The ISO 639-1 language code of the track.
 * @param country Target country distribution.
 * @return The canonical [Locale], or `null` when the language is not distributed.
 */
internal fun primeVideoAudioLocale(language: String, country: Country): Locale? =
    when (language) {
        "fr" -> if (country.defaultLocale.code.startsWith("fr"))
            country.defaultLocale
        else
            Locale.FR_FR
        "ja" -> Locale.JA_JP
        "en" -> Locale.EN_US
        "de" -> Locale.DE_DE
        "pl" -> Locale.PL_PL
        "zh" -> Locale.ZH_CN
        "ko" -> Locale.KO_KR
        else -> null
    }
