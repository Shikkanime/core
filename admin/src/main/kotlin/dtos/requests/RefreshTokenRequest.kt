package fr.shikkanime.admin.dtos.requests

import fr.shikkanime.validator.NotBlank
import fr.shikkanime.validator.NotNull
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Request payload carrying a refresh token to exchange for a fresh token pair.
 *
 * @property refreshToken compact JWT refresh token presented by the client.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RefreshTokenRequest(
    @ProtoNumber(1)
    @NotNull("Refresh token cannot be null.")
    @NotBlank("Refresh token cannot be blank.")
    val refreshToken: String
)
