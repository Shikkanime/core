package fr.shikkanime.models

/**
 * Canonical age rating thresholds aligned with the French/European ARCOM scale.
 *
 * Each streaming platform publishes its own maturity classification (`"16+"`, `"TV-14"`,
 * `"cr-tv 16"`, `"Tous"`…); ingestion normalizes them onto this ordered scale so consumers read
 * one uniform rating regardless of the source platform.
 *
 * @property minimumAge minimum recommended viewer age in years (`0` for all audiences).
 */
enum class AgeRating(val minimumAge: Int) {
    ALL(0),
    AGE_10(10),
    AGE_12(12),
    AGE_16(16),
    AGE_18(18),
}
