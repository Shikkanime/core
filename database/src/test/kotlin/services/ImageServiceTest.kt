package fr.shikkanime.database.services

import fr.shikkanime.database.builders.impl.ImageMockKBuilder
import fr.shikkanime.database.repositories.ImageRepository
import fr.shikkanime.database.services.impl.ImageServiceImpl
import fr.shikkanime.models.ImageType
import io.mockk.every
import io.mockk.impl.annotations.InjectMockKs
import io.mockk.impl.annotations.MockK
import io.mockk.junit5.MockKExtension
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.extension.ExtendWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.uuid.Uuid

@ExtendWith(MockKExtension::class)
@DisplayName("tests for the image service")
class ImageServiceTest {
    @MockK private lateinit var imageRepository: ImageRepository

    @InjectMockKs private lateinit var imageService: ImageServiceImpl

    @Nested
    @DisplayName("tests for the 'findById' method")
    inner class FindByIdTests {
        @Test
        @DisplayName("should return the stored image when it exists")
        fun `should return the stored image when it exists`() {
            // Given
            val imageId = Uuid.random()
            val stored = ImageMockKBuilder {
                id = imageId
                type = ImageType.BANNER
                url = "https://cdn.example.test/banner.jpg"
            }
                .build()
            every { imageRepository.findModelById(imageId) } returns stored

            // When
            val result = imageService.findById(imageId)

            // Then
            assertEquals(stored, result)
        }

        @Test
        @DisplayName("should return null when no image carries the identifier")
        fun `should return null when no image carries the identifier`() {
            // Given
            val unknown = Uuid.random()
            every { imageRepository.findModelById(unknown) } returns null

            // When
            val result = imageService.findById(unknown)

            // Then
            assertNull(result)
        }
    }
}
