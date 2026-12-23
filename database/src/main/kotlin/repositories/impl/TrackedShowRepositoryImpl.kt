package fr.shikkanime.database.repositories.impl

import fr.shikkanime.core.TimeUtils
import fr.shikkanime.core.pagination.Page
import fr.shikkanime.core.pagination.PageRequest
import fr.shikkanime.database.entities.TrackedShowEntity
import fr.shikkanime.database.entities.TrackedShowTable
import fr.shikkanime.database.repositories.TrackedShowRepository
import fr.shikkanime.exposed.pagination.paginate
import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShow
import kotlinx.datetime.LocalDateTime
import org.jetbrains.exposed.v1.core.Op
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.core.lowerCase
import org.jetbrains.exposed.v1.core.or
import org.jetbrains.exposed.v1.jdbc.update
import org.koin.core.annotation.Single
import kotlin.uuid.Uuid

@Suppress("unused")
@Single(binds = [TrackedShowRepository::class])
internal class TrackedShowRepositoryImpl : TrackedShowRepository() {

    /**
     * Finds a tracked show entity by its platform and platform identifier.
     *
     * @param platform streaming platform owning the show.
     * @param platformId identifier of the show on the streaming platform.
     * @return the matching entity, or `null` when it does not exist.
     */
    private fun findEntityByPlatformAndPlatformId(
        platform: Platform,
        platformId: String
    ): TrackedShowEntity? =
        TrackedShowEntity.find {
            (TrackedShowTable.platform eq platform) and
                (TrackedShowTable.platformId eq platformId)
        }
            .limit(1)
            .firstOrNull()

    /**
     * Builds the predicate matching a free search term against identifier, label and row UUID.
     *
     * @param search term typed by the administrator.
     * @return predicate selecting matching tracked show rows.
     */
    private fun searchCondition(search: String): Op<Boolean> {
        val trimmed = search.trim()
        val term = "%${trimmed.lowercase()}%"
        val identifier = runCatching { Uuid.parse(trimmed) }
            .getOrNull()

        val conditions: MutableList<Op<Boolean>> = mutableListOf(
            TrackedShowTable.platformId.lowerCase() like term,
            TrackedShowTable.label.lowerCase() like term
        )

        if (identifier != null)
            conditions += TrackedShowTable.id eq identifier

        return conditions.reduce { left, right -> left or right }
    }

    /**
     * Builds the combined filter predicate for paged tracked show queries.
     *
     * @param platform optional platform filter.
     * @param search optional search term.
     * @return combined predicate, or `null` when no filter is applied.
     */
    private fun pageFilter(platform: Platform?, search: String?): Op<Boolean>? {
        val conditions = mutableListOf<Op<Boolean>>()
        if (platform != null)
            conditions += TrackedShowTable.platform eq platform
        if (!search.isNullOrBlank())
            conditions += searchCondition(search)

        return if (conditions.isEmpty())
            null
        else
            conditions.reduce { left, right -> left and right }
    }

    /**
     * Checks whether a candidate differs from the currently stored tracked show fields.
     *
     * @param stored entity currently stored in database.
     * @param candidate model the entity is compared against.
     * @return `true` when at least one tracked field changed.
     */
    private fun hasTrackedFieldsChanged(stored: TrackedShowEntity, candidate: TrackedShow): Boolean =
        stored.platform != candidate.platform ||
            stored.platformId != candidate.platformId ||
            stored.label != candidate.label

    override fun hasChanged(stored: TrackedShowEntity, candidate: TrackedShow): Boolean =
        hasTrackedFieldsChanged(stored, candidate) ||
            stored.enabled != candidate.enabled ||
            stored.lastDetectedAt != candidate.lastDetectedAt

    override fun findAllByPlatformAndEnabled(platform: Platform, enabled: Boolean): List<TrackedShow> =
        TrackedShowEntity.find {
            (TrackedShowTable.platform eq platform) and
                (TrackedShowTable.enabled eq enabled)
        }
            .orderBy(TrackedShowTable.platformId to SortOrder.ASC)
            .map(TrackedShowEntity::toModel)

    override fun findPage(
        request: PageRequest,
        platform: Platform?,
        search: String?
    ): Page<TrackedShow> {
        val filter = pageFilter(platform, search)
        val entities = if (filter != null)
            TrackedShowEntity.find { filter }
        else
            super.findAll()

        val page = entities.orderBy(
            TrackedShowTable.createdAt to SortOrder.DESC,
            TrackedShowTable.platformId to SortOrder.ASC
        )
            .paginate(request)

        return Page(
            data = page.data.map(TrackedShowEntity::toModel),
            page = page.page,
            size = page.size,
            totalElements = page.totalElements
        )
    }

    override fun findByPlatformAndPlatformId(platform: Platform, platformId: String): TrackedShow? =
        findEntityByPlatformAndPlatformId(platform, platformId)
            ?.toModel()

    override fun countByPlatform(platform: Platform): Long =
        TrackedShowEntity.find { TrackedShowTable.platform eq platform }
            .count()

    override fun save(trackedShow: TrackedShow): TrackedShow {
        val existing = trackedShow.id?.let(::findById)
            ?: findEntityByPlatformAndPlatformId(trackedShow.platform, trackedShow.platformId)

        return existing.ifExistsAndHasChanged(trackedShow) { candidate ->
            platform = candidate.platform
            platformId = candidate.platformId
            label = candidate.label
            enabled = candidate.enabled
            lastDetectedAt = candidate.lastDetectedAt
            updatedAt = TimeUtils.now()
        }
            .newIfNotExists(trackedShow.id) {
                platform = trackedShow.platform
                platformId = trackedShow.platformId
                label = trackedShow.label
                enabled = trackedShow.enabled
                lastDetectedAt = trackedShow.lastDetectedAt
            }
            .applyFlush()
            .toModel()
    }

    override fun updateLastDetectedAt(
        platform: Platform,
        platformIds: Collection<String>,
        detectedAt: LocalDateTime
    ): Int {
        if (platformIds.isEmpty())
            return 0

        val distinctIds = platformIds.distinct()
        return TrackedShowTable.update(
            where = {
                (TrackedShowTable.platform eq platform) and
                    (TrackedShowTable.platformId inList distinctIds)
            }
        ) {
            it[lastDetectedAt] = detectedAt
            it[updatedAt] = detectedAt
        }
    }

    override fun deleteById(id: Uuid): Boolean {
        val entity = findById(id) ?: return false
        entity.delete()
        return true
    }
}
