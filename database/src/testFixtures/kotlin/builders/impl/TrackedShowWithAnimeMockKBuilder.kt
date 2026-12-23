package fr.shikkanime.database.builders.impl

import fr.shikkanime.database.builders.TestBuilder
import fr.shikkanime.models.TrackedShow
import fr.shikkanime.models.TrackedShowWithAnime
import io.mockk.every
import io.mockk.mockk
import kotlin.uuid.Uuid

class TrackedShowWithAnimeMockKBuilder(
    configuration: TrackedShowWithAnimeMockKBuilder.() -> Unit = {}
) : TestBuilder<TrackedShowWithAnime> {
    var trackedShow: TrackedShow? = null
    var animeId: Uuid? = null
    var animeTitle: String? = null

    init {
        configuration(this)
    }

    override fun build(): TrackedShowWithAnime {
        val mockK = mockk<TrackedShowWithAnime>(relaxed = true)

        trackedShow?.let { every { mockK.trackedShow } returns it }
        every { mockK.animeId } returns animeId
        every { mockK.animeTitle } returns animeTitle
        every { mockK.id } answers { mockK.trackedShow.id }
        every { mockK.createdAt } answers { mockK.trackedShow.createdAt }
        every { mockK.updatedAt } answers { mockK.trackedShow.updatedAt }
        every { mockK.platform } answers { mockK.trackedShow.platform }
        every { mockK.platformId } answers { mockK.trackedShow.platformId }
        every { mockK.label } answers { mockK.trackedShow.label }
        every { mockK.enabled } answers { mockK.trackedShow.enabled }
        every { mockK.lastDetectedAt } answers { mockK.trackedShow.lastDetectedAt }

        return mockK
    }
}
