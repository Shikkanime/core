package fr.shikkanime.database.entities

import fr.shikkanime.models.Episode
import fr.shikkanime.models.EpisodeType
import fr.shikkanime.models.ModelConvertible
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.dao.UuidEntityClass
import org.jetbrains.exposed.v1.datetime.datetime
import kotlin.uuid.Uuid

internal const val EPISODE_TABLE_NAME = "episode"
internal const val EPISODE_TABLE_ID = EPISODE_TABLE_NAME + ID

internal object EpisodeTable : ShikkTable(EPISODE_TABLE_NAME) {
    val anime = reference(
        ANIME_TABLE_ID,
        AnimeTable,
        fkName = EPISODE_TABLE_NAME + "_" + ANIME_TABLE_NAME + FK
    )
    val season = integer("season")
    val episodeType = enumerationByName<EpisodeType>("episode_type", 20)
    val number = integer("number")
    val releaseDateTime = datetime("release_date_time")
    val duration = long("duration")
    val manualReleaseDate = bool("manual_release_date")
        .clientDefault { false }

    init {
        // An episode is identified by its anime, its season, its type and its number: a release
        // harvested from two platforms lands on the same row.
        uniqueIndex(
            "${ANIME_TABLE_ID}_season_episode_type_number$UQ",
            anime,
            season,
            episodeType,
            number
        )

        // The recent release list reads the newest rows of the table: keep its sort on an index
        index("${EPISODE_TABLE_NAME}_release_date_time", false, releaseDateTime)
    }
}

internal class EpisodeEntity(id: EntityID<Uuid>) :
    ShikkEntity(id, EpisodeTable),
    ModelConvertible<Episode> {
    companion object : UuidEntityClass<EpisodeEntity>(EpisodeTable)

    var anime by EpisodeTable.anime
    var season by EpisodeTable.season
    var episodeType by EpisodeTable.episodeType
    var number by EpisodeTable.number
    var releaseDateTime by EpisodeTable.releaseDateTime
    var duration by EpisodeTable.duration
    var manualReleaseDate by EpisodeTable.manualReleaseDate

    /**
     * Maps this row to the flat episode identity.
     *
     * The rows owned by an episode are never walked here: localizations, releases and images are
     * composed into [fr.shikkanime.models.EpisodeWithChildren] by the repository, with one batch
     * read per relation, so this conversion stays a total function of this row.
     *
     * @return the [Episode] representation of this row.
     * @see [Episode]
     */
    override fun toModel(): Episode =
        Episode(
            id = id.value,
            createdAt = createdAt,
            updatedAt = updatedAt,
            animeId = anime.value,
            season = season,
            episodeType = episodeType,
            number = number,
            releaseDateTime = releaseDateTime,
            duration = duration,
            manualReleaseDate = manualReleaseDate
        )
}
