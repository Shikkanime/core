package fr.shikkanime.database.builders.impl

import fr.shikkanime.database.builders.TestBuilder
import fr.shikkanime.models.AgeRating
import fr.shikkanime.models.Anime
import fr.shikkanime.models.Genre
import io.mockk.every
import io.mockk.mockk
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

class AnimeMockKBuilder(
    configuration: AnimeMockKBuilder.() -> Unit = {}
) : TestBuilder<Anime> {
    var id: Uuid? = null
    var createdAt: LocalDateTime? = null
    var updatedAt: LocalDateTime? = null
    var normalizedTitle: String? = null
    var ageRating: AgeRating? = null
    var studio: String? = null
    var genres: Set<Genre> = emptySet()

    init {
        configuration(this)
    }

    override fun build(): Anime {
        val mockK = mockk<Anime>(relaxed = true)

        id?.let { every { mockK.id } returns it }
        createdAt?.let { every { mockK.createdAt } returns it }
        updatedAt?.let { every { mockK.updatedAt } returns it }
        normalizedTitle?.let { every { mockK.normalizedTitle } returns it }
        // Nullable/default fields must be stubbed unconditionally so relaxed MockK never fabricates values
        every { mockK.ageRating } returns ageRating
        every { mockK.studio } returns studio
        every { mockK.genres } returns genres

        every { mockK.copy(any(), any(), any(), any(), any(), any(), any()) } answers {
            Anime(
                id = firstArg(),
                createdAt = secondArg(),
                updatedAt = thirdArg(),
                normalizedTitle = arg(3),
                ageRating = arg(4),
                studio = arg(5),
                genres = arg(6)
            )
        }

        return mockK
    }
}
