package fr.shikkanime.admin.dtos.requests

import fr.shikkanime.validator.NotNull
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import kotlin.uuid.Uuid

/**
 * One episode broadcast date entry inside a bulk override request.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class EpisodeReleaseDateEntryRequest(
    @ProtoNumber(1)
    @NotNull("Episode identifier cannot be null.")
    val episodeId: Uuid,
    @ProtoNumber(2)
    @NotNull("Release date cannot be null.")
    val releaseDateTime: LocalDateTime
)
