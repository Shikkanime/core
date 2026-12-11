package fr.shikkanime.database.entities

import fr.shikkanime.database.enumSet
import fr.shikkanime.models.AgeRating
import fr.shikkanime.models.Anime
import fr.shikkanime.models.AnimeWithChildren
import fr.shikkanime.models.Genre
import fr.shikkanime.models.ModelConvertible
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.dao.UuidEntityClass
import kotlin.uuid.Uuid

internal const val ANIME_TABLE_NAME = "anime"
internal const val ANIME_TABLE_ID = ANIME_TABLE_NAME + ID

internal object AnimeTable : ShikkTable(ANIME_TABLE_NAME) {
    val normalizedTitle = varchar("normalized_title", 255)
        .uniqueIndex()
    val ageRating = enumerationByName<AgeRating>("age_rating", 20).nullable()
    val studio = varchar("studio", 255).nullable()
    val genres = enumSet<Genre>("genres", 1000).clientDefault { emptySet() }
}

internal class AnimeEntity(id: EntityID<Uuid>) :
    ShikkEntity(id, AnimeTable),
    ModelConvertible<Anime> {
    companion object : UuidEntityClass<AnimeEntity>(AnimeTable)

    var normalizedTitle by AnimeTable.normalizedTitle
    var ageRating by AnimeTable.ageRating
    var studio by AnimeTable.studio
    var genres by AnimeTable.genres

    /**
     * Maps this row to the flat anime identity.
     *
     * The rows owned by an anime are never walked here: localizations, platforms and images are
     * composed into [AnimeWithChildren] by the repository, with one batch read per relation, so
     * this conversion stays a total function of this row.
     *
     * @return the [Anime] representation of this row.
     * @see [AnimeWithChildren]
     */
    override fun toModel(): Anime =
        Anime(
            id = id.value,
            createdAt = createdAt,
            updatedAt = updatedAt,
            normalizedTitle = normalizedTitle,
            ageRating = ageRating,
            studio = studio,
            genres = genres
        )
}
