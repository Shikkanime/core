package fr.shikkanime.database.repositories.impl

import fr.shikkanime.core.TimeUtils
import fr.shikkanime.database.entities.EpisodeLocalizationEntity
import fr.shikkanime.database.entities.EpisodeLocalizationTable
import fr.shikkanime.database.repositories.EpisodeLocalizationRepository
import fr.shikkanime.database.repositories.EpisodeRepository
import fr.shikkanime.models.EpisodeLocalization
import fr.shikkanime.models.Locale
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.koin.core.annotation.Single
import kotlin.uuid.Uuid

@Suppress("unused")
@Single(binds = [EpisodeLocalizationRepository::class])
internal class EpisodeLocalizationRepositoryImpl(
    private val episodeRepository: EpisodeRepository
) : EpisodeLocalizationRepository() {

    /**
     * Finds one localization row of an episode by its locale.
     *
     * @param episodeId identifier of the episode owning the localization.
     * @param locale locale of the localized text to load.
     * @return the matching entity, or `null` when the locale is not translated yet.
     * @see [EpisodeLocalization]
     */
    private fun findByIdAndLocale(episodeId: Uuid, locale: Locale): EpisodeLocalizationEntity? =
        EpisodeLocalizationEntity.find {
            (EpisodeLocalizationTable.episode eq episodeId) and
                (EpisodeLocalizationTable.locale eq locale)
        }
            .limit(1)
            .firstOrNull()

    /**
     * Tells whether a stored localization carries different texts than the given one.
     *
     * @param stored localization as currently stored in database.
     * @param candidate localization to persist.
     * @return `true` when the title or the description changed.
     * @see [EpisodeLocalization]
     */
    override fun hasChanged(stored: EpisodeLocalizationEntity, candidate: EpisodeLocalization): Boolean =
        stored.title != candidate.title || stored.description != candidate.description

    override fun findAllByEpisodeIds(episodeIds: List<Uuid>): Map<Uuid?, List<EpisodeLocalization>> =
        EpisodeLocalizationEntity.find { EpisodeLocalizationTable.episode inList episodeIds }
            .map(EpisodeLocalizationEntity::toModel)
            .groupBy(EpisodeLocalization::episodeId)

    override fun save(localization: EpisodeLocalization): EpisodeLocalization =
        findByIdAndLocale(requireNotNull(localization.episodeId), localization.locale)
            .ifExistsAndHasChanged(localization) { candidate ->
                title = candidate.title
                description = candidate.description
                updatedAt = TimeUtils.now()
            }
            .newIfNotExists(localization.id) {
                // The row belongs to the episode its localization already references
                episode = episodeRepository.getReference(requireNotNull(localization.episodeId))
                locale = localization.locale
                title = localization.title
                description = localization.description
            }
            .applyFlush()
            .toModel()

    override fun deleteAllByEpisodeId(episodeId: Uuid): Int =
        EpisodeLocalizationTable.deleteWhere { EpisodeLocalizationTable.episode eq episodeId }
}
