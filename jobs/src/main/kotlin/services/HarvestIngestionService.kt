package fr.shikkanime.jobs.services

import fr.shikkanime.core.LoggerFactory
import fr.shikkanime.database.services.AnimeService
import fr.shikkanime.database.services.EpisodeService
import fr.shikkanime.jobs.SmartHttpClient
import fr.shikkanime.jobs.SmartResponse
import fr.shikkanime.jobs.platforms.models.PlatformAnime
import fr.shikkanime.jobs.platforms.models.PlatformEpisode
import fr.shikkanime.models.AgeRating
import fr.shikkanime.models.AnimePlatform
import fr.shikkanime.models.AnimeWithChildren
import fr.shikkanime.models.Episode
import fr.shikkanime.models.EpisodeWithChildren
import fr.shikkanime.models.Genre
import fr.shikkanime.models.Platform
import fr.shikkanime.models.canonicalTitle
import org.koin.core.annotation.Single
import java.util.Locale.ROOT
import kotlin.uuid.Uuid

/**
 * Saves the animes and episodes harvested from the streaming platforms into the database.
 *
 * An anime is identified across runs by its normalized title: the title shared by most of its
 * localized titles, computed by [canonicalTitle] and matched case-insensitively. One normalized
 * title, one anime - a second run of the same harvest never duplicates a row, and the same anime
 * harvested from two platforms lands on the same row even when casing differs. Its episodes are
 * identified by the anime they belong to, their season, their type and their number, so a release
 * harvested from two platforms lands on the same episode.
 *
 * Every platform link and every platform release of the harvest is persisted. The metadata - the
 * localized texts, the artwork, the normalized title, then the season, the number, the type, the
 * release date and the duration of an episode - belongs to the source with the best
 * [Platform.sortIndex]: a stored row already owned by a better source keeps its metadata while
 * gaining the new links and releases. Within a same platform, original audio releases keep
 * metadata ownership over dubbed versions.
 *
 * The save workflow is entered only when a streaming platform reports a change in its harvest,
 * through the same change detection [SmartHttpClient] applies to its cached responses: a tick
 * where no platform changed touches nothing, not even a database read.
 */
@Single
internal class HarvestIngestionService(
    private val animeService: AnimeService,
    private val episodeService: EpisodeService
) {
    private val logger = LoggerFactory.getLogger()

    /**
     * Upserts every anime and episode harvested from the streaming platforms.
     *
     * The workflow runs only when at least one platform reports a change in its harvest; a quiet
     * harvest is skipped before any database access and nothing is passed to the persistence. When
     * a change is reported, the episodes of every platform are pooled and processed together,
     * changed or not, so the priority rules apply to the whole harvest.
     *
     * @param harvest harvest of every streaming platform, episodes and change flag.
     * @return the number of animes passed to the persistence, `0` when no platform reported a
     * change or the harvest carries no episode.
     * @see [SmartResponse]
     * @see [AnimeService.save]
     * @see [EpisodeService.save]
     */
    fun saveAll(harvest: List<SmartResponse<List<PlatformEpisode>>>): Int {
        // A quiet harvest or one carrying no episode has nothing to persist, so no read either
        if (harvest.none(SmartResponse<*>::hasChanged) || harvest.all { it.data.isEmpty() }) {
            logger.fine("Nothing to persist, skipping the save workflow")
            return 0
        }

        // Group the pooled harvest case-insensitively: casing differences still identify one anime
        val episodesByLowerTitle = harvest.asSequence()
            .flatMap { it.data }
            .groupBy { it.animeNormalizedTitle.lowercase(ROOT) }

        // Load in one read the animes already stored under the normalized titles of this harvest
        val storedByLowerTitle = animeService
            .findAllByNormalizedTitles(episodesByLowerTitle.keys.toList())
            .entries
            .associate { (title, anime) -> title.lowercase(ROOT) to anime }

        var savedCount = 0

        episodesByLowerTitle.forEach { (lowerTitle, episodes) ->
            val existing = storedByLowerTitle[lowerTitle]
            val animeId = saveAnime(episodes, existing)

            // Process original releases before dubs so canonical metadata is written once
            episodes.sortedByDescending(PlatformEpisode::isOriginal)
                .forEach { episode -> saveEpisode(episode, animeId) }

            savedCount++
        }

        return savedCount
    }

    /**
     * Persists the anime of one normalized title and every platform link it is harvested under.
     *
     * The source with the best [Platform.sortIndex] owns the metadata - the normalized title, the
     * localized texts and the artwork. A stored anime already owned by a better source keeps its
     * metadata; the platform links of every source are persisted either way.
     *
     * @param episodes episodes harvested under this normalized title.
     * @param existing stored anime matching the title, or `null` when it is a new one.
     * @return the identifier of the stored anime.
     * @see [AnimeService.save]
     */
    private fun saveAnime(episodes: List<PlatformEpisode>, existing: AnimeWithChildren?): Uuid {
        val harvests = episodes.map(PlatformEpisode::anime)
            .distinctBy { it.platform to it.id }
            .sortedBy { it.platform.sortIndex }
        val bestHarvested = harvests.first()
        val storedSortIndex = existing?.platforms?.minOfOrNull { it.platform.sortIndex }
        val keepsStoredMetadata = storedSortIndex != null &&
            storedSortIndex < bestHarvested.platform.sortIndex

        if (keepsStoredMetadata)
            logger.fine(
                "The anime metadata of '${bestHarvested.normalizedTitle}' is kept, " +
                    "a better source owns it."
            )

        val model = bestHarvested.toModel()
        val preservedTitle = existing?.normalizedTitle
            ?.takeIf { keepsStoredMetadata && it.isNotBlank() }
        val resolvedTitle = preservedTitle ?: model.anime.normalizedTitle
        val saved = animeService.save(
            model.copy(
                anime = model.anime.copy(
                    id = existing?.id,
                    normalizedTitle = resolvedTitle,
                    ageRating = resolveAgeRating(harvests, existing, keepsStoredMetadata),
                    studio = resolveStudio(harvests, existing, keepsStoredMetadata),
                    genres = mergeGenres(harvests, existing)
                ),
                // An empty child list persists nothing: the stored rows are neither rewritten nor deleted
                images = if (keepsStoredMetadata)
                    emptyList()
                else
                    model.images,
                localizations = if (keepsStoredMetadata)
                    emptyList()
                else
                    model.localizations,
                // Every source link is persisted, whatever source owns the metadata
                platforms = resolvePlatforms(harvests, existing)
            )
        )

        return requireNotNull(saved.id)
    }

    /**
     * Resolves the canonical age rating according to source priority, keeping or falling back when a
     * source omits it.
     *
     * @param sortedHarvests harvested shows ordered from best to lowest [Platform.sortIndex].
     * @param existing stored anime aggregate, or `null` on creation.
     * @param keepsStoredMetadata whether an even better stored platform owns editorial fields.
     * @return resolved [AgeRating], or `null` when no source provides one.
     */
    private fun resolveAgeRating(
        sortedHarvests: List<PlatformAnime>,
        existing: AnimeWithChildren?,
        keepsStoredMetadata: Boolean
    ): AgeRating? =
        if (keepsStoredMetadata)
            existing?.ageRating ?: sortedHarvests.firstNotNullOfOrNull(PlatformAnime::ageRating)
        else
            sortedHarvests.firstNotNullOfOrNull(PlatformAnime::ageRating) ?: existing?.ageRating

    /**
     * Resolves the animation studio according to source priority, filling missing values from
     * lower-priority platforms (such as Prime Video when Crunchyroll omits it).
     *
     * @param sortedHarvests harvested shows ordered from best to lowest [Platform.sortIndex].
     * @param existing stored anime aggregate, or `null` on creation.
     * @param keepsStoredMetadata whether an even better stored platform owns editorial fields.
     * @return resolved studio name, or `null` when no source provides one.
     */
    private fun resolveStudio(
        sortedHarvests: List<PlatformAnime>,
        existing: AnimeWithChildren?,
        keepsStoredMetadata: Boolean
    ): String? =
        if (keepsStoredMetadata)
            existing?.studio ?: sortedHarvests.firstNotNullOfOrNull(PlatformAnime::studio)
        else
            sortedHarvests.firstNotNullOfOrNull(PlatformAnime::studio) ?: existing?.studio

    /**
     * Unions normalized genres across the stored aggregate and all harvested sources.
     *
     * @param harvests harvested shows of the current batch.
     * @param existing stored anime aggregate, or `null` on creation.
     * @return merged [Genre] set.
     */
    private fun mergeGenres(
        harvests: List<PlatformAnime>,
        existing: AnimeWithChildren?
    ): Set<Genre> =
        existing?.genres.orEmpty() + harvests.flatMap(PlatformAnime::genres)

    /**
     * Maps harvested platform links while preserving an already stored URL if the current harvest
     * omits it.
     *
     * @param harvests harvested shows of the current batch.
     * @param existing stored anime aggregate, or `null` on creation.
     * @return platform source links ready to persist.
     */
    private fun resolvePlatforms(
        harvests: List<PlatformAnime>,
        existing: AnimeWithChildren?
    ): List<AnimePlatform> {
        val existingUrls = existing?.platforms
            ?.associate { (it.platform to it.platformId) to it.url }
            .orEmpty()

        return harvests.map { harvested ->
            val link = harvested.toPlatformModel()
            if (link.url == null)
                link.copy(url = existingUrls[link.platform to link.platformId])
            else
                link
        }
    }

    /**
     * Persists one harvested episode, keeping the metadata of its best source.
     *
     * The episode is resolved by its platform release, then by its identity under the anime. When
     * a known release changes canonical identity and another episode already owns the target
     * identity, the release is reassigned to that canonical episode before persisting. The source
     * with the best [Platform.sortIndex] owns the metadata - and within a same platform, original
     * releases keep ownership over dubbed versions.
     *
     * @param episode harvested episode to persist.
     * @param animeId identifier of the anime owning the episode.
     * @return nothing; the episode is persisted as a side effect.
     * @see [EpisodeService.save]
     * @see [EpisodeService.reassignPlatformReleases]
     */
    private fun saveEpisode(episode: PlatformEpisode, animeId: Uuid) {
        val model = episode.toModel()
        val stored = resolveStoredEpisode(episode, model, animeId)
        val keepsStoredMetadata = keepsStoredMetadata(stored, episode)
        val metadata = if (stored != null && keepsStoredMetadata)
            stored.episode
        else
            model.episode

        // Persist the resolved episode row and refresh its children according to metadata ownership
        episodeService.save(
            model.copy(
                episode = metadata.copy(id = stored?.id, animeId = animeId),
                // An empty child list persists nothing: the stored rows are neither rewritten nor deleted
                images = if (keepsStoredMetadata)
                    emptyList()
                else
                    model.images,
                localizations = if (keepsStoredMetadata)
                    emptyList()
                else
                    model.localizations
            )
        )
    }

    /**
     * Resolves the stored episode owning [episode], reassigning releases on identity collisions.
     *
     * The release lookup runs first so an unchanged identity never pays for a second read. Only
     * when a stored release changes season, type or number is the target canonical identity
     * checked: if another episode already occupies that slot, the conflicting platform releases
     * are moved onto it and any orphaned source episode is deleted.
     *
     * @param episode harvested episode being ingested.
     * @param model canonical aggregate built from [episode].
     * @param animeId identifier of the owning anime.
     * @return the stored episode aggregate to update, or `null` when inserting a new episode.
     * @see [EpisodeService.reassignPlatformReleases]
     */
    private fun resolveStoredEpisode(
        episode: PlatformEpisode,
        model: EpisodeWithChildren,
        animeId: Uuid
    ): EpisodeWithChildren? {
        // Resolve an already known platform release under the same anime first
        val byRelease = episodeService.findByPlatformAndPlatformId(episode.platform, episode.id)
            ?.takeIf { it.animeId == animeId }

        if (byRelease == null)
            return episodeService.findByAnimeIdSeasonEpisodeTypeAndNumber(
                animeId,
                model.season,
                model.episodeType,
                model.number
            )

        if (!hasDifferentIdentity(byRelease.episode, model.episode))
            return byRelease

        // The release changed identity: check whether another episode already owns the target slot
        val byIdentity = episodeService.findByAnimeIdSeasonEpisodeTypeAndNumber(
            animeId,
            model.season,
            model.episodeType,
            model.number
        )
        val sourceId = byRelease.id
            ?: return byRelease
        val targetId = byIdentity?.id
            ?: return byRelease

        if (sourceId == targetId)
            return byRelease

        // Move the release onto the canonical episode and clean up the duplicate if orphaned
        episodeService.reassignPlatformReleases(sourceId, targetId, episode.platform, episode.id)
        return byIdentity
    }

    /**
     * Tells whether two episode rows carry different canonical identities under their anime.
     *
     * @param stored episode row currently stored in database.
     * @param candidate episode row built from the current harvest.
     * @return `true` when season, episode type or episode number differ.
     * @see [Episode]
     */
    private fun hasDifferentIdentity(stored: Episode, candidate: Episode): Boolean =
        stored.season != candidate.season ||
            stored.episodeType != candidate.episodeType ||
            stored.number != candidate.number

    /**
     * Tells whether [stored] must keep its editorial metadata instead of taking [episode]'s.
     *
     * A strictly higher-priority platform always keeps ownership. On the same platform, a dubbed
     * release never overwrites metadata while the episode already carries another release from
     * that platform, whereas an original release always refreshes or upgrades it.
     *
     * @param stored episode aggregate currently stored in database, or `null` when new.
     * @param episode harvested episode being ingested.
     * @return `true` when the stored episode metadata, images and localizations must be kept.
     * @see [Platform.sortIndex]
     * @see [PlatformEpisode.isOriginal]
     */
    private fun keepsStoredMetadata(
        stored: EpisodeWithChildren?,
        episode: PlatformEpisode
    ): Boolean {
        if (stored == null)
            return false

        val storedSortIndex = stored.releases.minOfOrNull { it.platform.sortIndex }
            ?: return false

        if (storedSortIndex < episode.platform.sortIndex)
            return true

        if (storedSortIndex > episode.platform.sortIndex)
            return false

        return !episode.isOriginal && hasOtherReleaseOnPlatform(stored, episode)
    }

    /**
     * Checks whether [stored] already owns another release on the same platform as [episode].
     *
     * @param stored episode aggregate currently stored in database.
     * @param episode harvested episode being ingested.
     * @return `true` when another video identifier of the same platform is already attached.
     * @see [EpisodeWithChildren]
     */
    private fun hasOtherReleaseOnPlatform(
        stored: EpisodeWithChildren,
        episode: PlatformEpisode
    ): Boolean =
        stored.releases.any { release ->
            release.platform == episode.platform && release.platformId != episode.id
        }
}
