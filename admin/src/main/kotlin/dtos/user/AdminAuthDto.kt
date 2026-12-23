package fr.shikkanime.admin.dtos.user

import kotlinx.serialization.Serializable

/**
 * Authentication response returned after a successful administrator login.
 *
 * @property user authenticated administrator details.
 * @property accessToken short-lived JWT access token sent on administration API calls.
 * @property refreshToken single-use refresh token used to rotate the session pair.
 */
@Serializable
data class AdminAuthDto(
    val user: AdminUserDto,
    val accessToken: String,
    val refreshToken: String
)
