package fr.shikkanime.admin.dtos.requests

import fr.shikkanime.validator.NotNull
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Request overriding the broadcast date of an episode.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UpdateEpisodeReleaseDateRequest(
    @ProtoNumber(1)
    @NotNull("Release date cannot be null.")
    val releaseDateTime: LocalDateTime
)
