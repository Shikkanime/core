package fr.shikkanime.media

import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("tests for MediaSelfCheck")
class MediaSelfCheckTest {
    @Test
    @DisplayName("should pass all native codec and ImageIO self-checks")
    fun `should pass all native codec and ImageIO self-checks`() {
        MediaSelfCheck.run()
    }
}
