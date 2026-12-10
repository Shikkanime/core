package fr.shikkanime.admin.dtos.requests

import fr.shikkanime.validator.NotNull
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Request overriding the broadcast dates of several episodes in one transaction.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BulkUpdateEpisodeReleaseDatesRequest(
    @ProtoNumber(1)
    @NotNull("Release date updates cannot be null.")
    val updates: List<EpisodeReleaseDateEntryRequest>
)
