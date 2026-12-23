package fr.shikkanime.admin.dtos.requests

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Request updating the label or enabled state of a tracked show.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UpdateTrackedShowRequest(
    @ProtoNumber(1)
    val label: String?,
    @ProtoNumber(2)
    val enabled: Boolean
)
