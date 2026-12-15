package devtools.linter

import devtools.linter.formatting.LintReportFormatter
import devtools.linter.linelength.LineLengthRule
import devtools.linter.linelength.LineLengthStreamScanner
import java.io.StringReader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LineLengthRuleTest {
    @Test
    fun `leading indentation does not count toward line budget`() {
        val indentedCode = "                        val shortLine = \"1234567890\""
        val violations = LineLengthRule.analyzeSource(indentedCode, "Sample.kt", maxLength = 30)
        assertTrue(violations.isEmpty())
    }

    @Test
    fun `ignores single-line comments kdoc and block comments`() {
        val source = """
            // ${"x".repeat(150)}
            /**
             * ${"y".repeat(150)}
             */
            /* ${"z".repeat(150)} */
            val ok = 1
        """.trimIndent()
        val violations = LineLengthRule.analyzeSource(source, "Comments.kt", maxLength = 40)
        assertTrue(violations.isEmpty())
    }

    @Test
    fun `checks code trailing after closing block comment`() {
        val longTail = "val value = \"${"a".repeat(40)}\""
        val source = """
            /*
             * comment body
             */ $longTail
        """.trimIndent()
        val violations = LineLengthRule.analyzeSource(source, "Tail.kt", maxLength = 30)
        assertEquals(1, violations.size)
        assertEquals(3, violations.first().line)
        assertEquals(longTail.length, violations.first().length)
    }

    @Test
    fun `handles crlf line endings and exact threshold boundary`() {
        val exact = "a".repeat(20)
        val over = "b".repeat(21)
        val source = "    $exact\r\n    $over\r\n"
        val violations = LineLengthRule.analyzeSource(source, "Crlf.kt", maxLength = 20)
        assertEquals(1, violations.size)
        assertEquals(2, violations.first().line)
        assertEquals(21, violations.first().length)
    }

    @Test
    fun `formatter supports count-only text and json output`() {
        val violations = listOf(
            LineLengthViolation("b.kt", 10, 120, "val b = 1"),
            LineLengthViolation("a.kt", 5, 115, "val a1 = 1"),
            LineLengthViolation("a.kt", 9, 130, "val a2 = 2")
        )
        val countText = LintReportFormatter.formatLineLengthText(violations, 110, countOnly = true)
        assertTrue(countText.contains("   2  a.kt"))
        assertTrue(countText.contains("   1  b.kt"))
        assertTrue(countText.contains("3 code line(s) over 110 characters in 2 file(s)."))

        val json = LintReportFormatter.formatLineLengthJson(violations, 110)
        assertTrue(json.contains("\"maxLength\": 110"))
        assertTrue(json.contains("\"violationCount\": 3"))
        assertTrue(json.contains("\"fileCount\": 2"))
    }

    @Test
    fun `streaming scanner matches full-source scan even across tiny chunk boundaries`() {
        val longTail = "val trailing = \"${"a".repeat(35)}\""
        val longCode = "val overflow = \"${"b".repeat(35)}\""
        val source = "    // ${"c".repeat(60)}\r\n" +
            "    /*\r\n" +
            "     * ${"d".repeat(60)}\r\n" +
            "     */ $longTail\r\n" +
            "    $longCode"

        val expected = LineLengthRule.analyzeSource(source, "Chunked.kt", maxLength = 30)
        val scanner = LineLengthStreamScanner("Chunked.kt", maxLength = 30)
        val reader = StringReader(source)
        val chunk = CharArray(7)
        while (true) {
            val count = reader.read(chunk)
            if (count <= 0)
                break
            scanner.feed(chunk, count)
        }
        val actual = scanner.finish()

        assertEquals(expected, actual)
    }
}
