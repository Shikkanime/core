package fr.shikkanime.database.builders.impl

import fr.shikkanime.database.builders.TestBuilder
import fr.shikkanime.models.Platform
import fr.shikkanime.models.TrackedShow
import io.mockk.every
import io.mockk.mockk
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

class TrackedShowMockKBuilder(
    configuration: TrackedShowMockKBuilder.() -> Unit = {}
) : TestBuilder<TrackedShow> {
    var id: Uuid? = null
    var createdAt: LocalDateTime? = null
    var updatedAt: LocalDateTime? = null
    var platform: Platform? = null
    var platformId: String? = null
    var label: String? = null
    var enabled: Boolean? = null
    var lastDetectedAt: LocalDateTime? = null

    init {
        configuration(this)
    }

    override fun build(): TrackedShow {
        val mockK = mockk<TrackedShow>(relaxed = true)

        every { mockK.id } returns id
        every { mockK.createdAt } returns createdAt
        every { mockK.updatedAt } returns updatedAt
        platform?.let { every { mockK.platform } returns it }
        platformId?.let { every { mockK.platformId } returns it }
        every { mockK.label } returns label
        enabled?.let { every { mockK.enabled } returns it }
        every { mockK.lastDetectedAt } returns lastDetectedAt

        return mockK
    }
}
