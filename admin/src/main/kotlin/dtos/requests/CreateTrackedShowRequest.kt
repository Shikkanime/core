package fr.shikkanime.admin.dtos.requests

import fr.shikkanime.models.Platform
import fr.shikkanime.validator.NotBlank
import fr.shikkanime.validator.NotNull
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Request registering a streaming platform show to track.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CreateTrackedShowRequest(
    @ProtoNumber(1)
    val platform: Platform,
    @ProtoNumber(2)
    @NotNull("Platform identifier cannot be null.")
    @NotBlank("Platform identifier cannot be blank.")
    val platformId: String,
    @ProtoNumber(3)
    val label: String?,
    @ProtoNumber(4)
    val enabled: Boolean = true
)
