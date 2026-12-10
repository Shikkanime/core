package fr.shikkanime.admin.dtos.episode

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Summary of a bulk manual broadcast date update.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class AdminBulkReleaseDatesResultDto(
    @ProtoNumber(1)
    val updatedCount: Int
)
