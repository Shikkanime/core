package fr.shikkanime.database.entities

import fr.shikkanime.models.ModelConvertible
import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShow
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.dao.UuidEntityClass
import org.jetbrains.exposed.v1.datetime.datetime
import kotlin.uuid.Uuid

internal const val TRACKED_SHOW_TABLE_NAME = "tracked_show"

internal object TrackedShowTable : ShikkTable(TRACKED_SHOW_TABLE_NAME) {
    val platform = enumerationByName<Platform>("platform", 30)
    val platformId = varchar("platform_id", 255)
    val label = varchar("label", 255)
        .nullable()
    val enabled = bool("enabled")
        .clientDefault { true }
    val lastDetectedAt = datetime("last_detected_at")
        .nullable()

    init {
        uniqueIndex("${TRACKED_SHOW_TABLE_NAME}_platform_platform_id$UQ", platform, platformId)
        index("${TRACKED_SHOW_TABLE_NAME}_platform_enabled", false, platform, enabled)
    }
}

internal class TrackedShowEntity(id: EntityID<Uuid>) :
    ShikkEntity(id, TrackedShowTable),
    ModelConvertible<TrackedShow> {
    companion object : UuidEntityClass<TrackedShowEntity>(TrackedShowTable)

    var platform by TrackedShowTable.platform
    var platformId by TrackedShowTable.platformId
    var label by TrackedShowTable.label
    var enabled by TrackedShowTable.enabled
    var lastDetectedAt by TrackedShowTable.lastDetectedAt

    override fun toModel(): TrackedShow =
        TrackedShow(
            id = id.value,
            createdAt = createdAt,
            updatedAt = updatedAt,
            platform = platform,
            platformId = platformId,
            label = label,
            enabled = enabled,
            lastDetectedAt = lastDetectedAt
        )
}
