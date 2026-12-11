package fr.shikkanime.models

/**
 * Canonical anime genres normalized across streaming platforms.
 *
 * Declaration order is part of the binary wire contract with the administration frontend: append
 * new constants only or update the matching Dart enum ordinals in lockstep.
 */
enum class Genre {
    ACTION,
    ADVENTURE,
    COMEDY,
    DRAMA,
    ECCHI,
    FANTASY,
    HAREM,
    HISTORICAL,
    HORROR,
    ISEKAI,
    JOSEI,
    KIDS,
    MARTIAL_ARTS,
    MECHA,
    MILITARY,
    MUSIC,
    MYSTERY,
    PSYCHOLOGICAL,
    ROMANCE,
    SCHOOL,
    SCI_FI,
    SEINEN,
    SHOJO,
    SHONEN,
    SLICE_OF_LIFE,
    SPORTS,
    SUPERNATURAL,
    THRILLER,
}
