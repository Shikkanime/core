package fr.shikkanime.admin.usecases

/**
 * Raised when attempting to register a tracked show whose `(platform, platformId)` already exists.
 *
 * @param message human-readable conflict description.
 */
class DuplicateTrackedShowException(message: String) : IllegalStateException(message)
