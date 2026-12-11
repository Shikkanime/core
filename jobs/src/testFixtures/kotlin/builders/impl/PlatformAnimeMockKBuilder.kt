package fr.shikkanime.jobs.builders.impl

import fr.shikkanime.database.builders.TestBuilder
import fr.shikkanime.jobs.platforms.models.PlatformAnime
import fr.shikkanime.jobs.platforms.models.PlatformAnimeLocalization
import fr.shikkanime.jobs.platforms.models.PlatformImage
import fr.shikkanime.models.AgeRating
import fr.shikkanime.models.Genre
import fr.shikkanime.models.Platform
import io.mockk.every
import io.mockk.mockk

class PlatformAnimeMockKBuilder(
    configuration: PlatformAnimeMockKBuilder.() -> Unit = {}
) : TestBuilder<PlatformAnime> {
    var id: String? = null
    var platform: Platform? = null
    var images: List<PlatformImage>? = null
    var localizations: List<PlatformAnimeLocalization>? = null
    var normalizedTitle: String? = null
    var url: String? = null
    var ageRating: AgeRating? = null
    var studio: String? = null
    var genres: Set<Genre> = emptySet()

    init {
        configuration(this)
    }

    override fun build(): PlatformAnime {
        val mockK = mockk<PlatformAnime>(relaxed = true)
        id?.let { every { mockK.id } returns it }
        platform?.let { every { mockK.platform } returns it }
        images?.let { every { mockK.images } returns it }
        localizations?.let { every { mockK.localizations } returns it }
        every { mockK.url } returns url
        every { mockK.ageRating } returns ageRating
        every { mockK.studio } returns studio
        every { mockK.genres } returns genres

        every { mockK.toPlatformModel() } answers { callOriginal() }
        every { mockK.toModel() } answers { callOriginal() }

        normalizedTitle?.let { every { mockK.normalizedTitle } returns it }

        return mockK
    }
}
