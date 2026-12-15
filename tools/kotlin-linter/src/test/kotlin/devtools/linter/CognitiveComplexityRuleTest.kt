package devtools.linter

import devtools.linter.complexity.CognitiveComplexityRule
import devtools.linter.formatting.LintReportFormatter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CognitiveComplexityRuleTest {
    private fun score(kotlinCode: String): Map<String, Int> =
        CognitiveComplexityRule.analyzeSource(kotlinCode).associate { it.name to it.complexity }

    @Test
    fun `straight line function scores zero`() {
        val scores = score(
            """
            fun add(a: Int, b: Int): Int {
                val c = a + b
                return c
            }
            """.trimIndent()
        )
        assertEquals(0, scores["add"])
    }

    @Test
    fun `if else-if else chain and braceless if`() {
        val scores = score(
            """
            fun classify(x: Int): String {
                if (x < 0)
                    return "neg"
                else if (x == 0)
                    return "zero"
                else
                    return "pos"
            }
            """.trimIndent()
        )
        assertEquals(3, scores["classify"])
    }

    @Test
    fun `nested if adds nesting penalty`() {
        val scores = score(
            """
            fun nested(a: Boolean, b: Boolean): Int {
                if (a) {
                    if (b) return 1
                }
                return 0
            }
            """.trimIndent()
        )
        assertEquals(3, scores["nested"])
    }

    @Test
    fun `when expression ignores else branch`() {
        val scores = score(
            """
            fun label(x: Int): String = when (x) {
                1 -> "one"
                2 -> if (x > 1) "two" else "other"
                else -> "many"
            }
            """.trimIndent()
        )
        assertEquals(4, scores["label"])
    }

    @Test
    fun `loops and labeled jumps`() {
        val scores = score(
            """
            fun loops(xs: List<Int>) {
                outer@ for (i in xs) {
                    while (i > 0) {
                        do {
                            if (i == 1) break@outer
                            if (i == 2) continue@outer
                            if (i == 3) break
                        } while (false)
                    }
                }
            }
            """.trimIndent()
        )
        assertEquals(20, scores["loops"])
    }

    @Test
    fun `try catch finally at root and in lambda`() {
        val scores = score(
            """
            fun rootTry() {
                try {
                    println()
                } catch (e: IllegalStateException) {
                    println(e)
                } catch (e: Exception) {
                    println(e)
                } finally {
                    println()
                }
            }

            fun lambdaTry(xs: List<Int>) {
                xs.forEach {
                    try {
                        println(it)
                    } catch (e: Exception) {
                        println(e)
                    }
                }
            }
            """.trimIndent()
        )
        assertEquals(2, scores["rootTry"])
        assertEquals(2, scores["lambdaTry"])
    }

    @Test
    fun `logical operator sequences`() {
        val scores = score(
            """
            fun sameOp(a: Boolean, b: Boolean, c: Boolean) = a && b && c
            fun mixedOps(a: Boolean, b: Boolean, c: Boolean, d: Boolean) = a && b || c && d
            fun parensSame(a: Boolean, b: Boolean, c: Boolean) = (a && b) && c
            fun negatedGroup(a: Boolean, b: Boolean, c: Boolean) = a && !(b && c)
            """.trimIndent()
        )
        assertEquals(1, scores["sameOp"])
        assertEquals(3, scores["mixedOps"])
        assertEquals(1, scores["parensSame"])
        assertEquals(2, scores["negatedGroup"])
    }

    @Test
    fun `lambdas anonymous and local functions add nesting only`() {
        val scores = score(
            """
            fun scopes(xs: List<Int>) {
                fun local(v: Int) {
                    if (v > 0) println(v)
                }
                val fn = fun(v: Int) {
                    if (v > 0) println(v)
                }
                xs.let { list ->
                    list.run {
                        if (isNotEmpty()) local(first()) else fn(0)
                    }
                }
            }
            """.trimIndent()
        )
        assertEquals(8, scores["scopes"])
    }

    @Test
    fun `safe calls elvis and labeled return score zero`() {
        val scores = score(
            """
            fun idiomatic(xs: List<String?>): List<String> =
                xs.mapNotNull { item ->
                    val clean = item?.trim() ?: return@mapNotNull null
                    clean.takeIf { it.isNotEmpty() }
                }
            """.trimIndent()
        )
        assertEquals(0, scores["idiomatic"])
    }

    @Test
    fun `direct recursion vs external method call`() {
        val scores = score(
            """
            class Node(val next: Node?) {
                fun depth(): Int = if (next == null) 1 else 1 + next.depth()
                fun countDown(n: Int): Int = if (n <= 0) 0 else countDown(n - 1)
                fun thisCall(n: Int): Int = if (n <= 0) 0 else this.thisCall(n - 1)
            }
            """.trimIndent()
        )
        assertEquals(2, scores["Node.depth"])
        assertEquals(3, scores["Node.countDown"])
        assertEquals(3, scores["Node.thisCall"])
    }

    @Test
    fun `property accessors init blocks constructors companions and enum entries`() {
        val scores = score(
            """
            class Sample(val flag: Boolean) {
                init {
                    if (flag) println("init")
                }

                constructor(x: Int) : this(x > 0) {
                    if (x > 10) println("big")
                }

                var value: Int = 0
                    get() = if (flag) field else -field
                    set(v) {
                        field = if (v > 0) v else 0
                    }

                companion object {
                    fun helper(a: Boolean, b: Boolean): Boolean = a && b
                }
            }

            enum class Mode {
                FAST {
                    fun run(ok: Boolean) {
                        if (ok) println("fast")
                    }
                }
            }
            """.trimIndent()
        )
        assertEquals(1, scores["Sample.init"])
        assertEquals(1, scores["Sample.<init>"])
        assertEquals(2, scores["Sample.value.get"])
        assertEquals(2, scores["Sample.value.set"])
        assertEquals(1, scores["Sample.Companion.helper"])
        assertEquals(1, scores["Mode.FAST.run"])
    }

    @Test
    fun `function line number points to fun keyword even with kdoc`() {
        val reports = CognitiveComplexityRule.analyzeSource(
            """
            /**
             * Multi-line KDoc.
             */
            fun documented(a: Boolean): Int =
                if (a) 1 else 0
            """.trimIndent(),
            "Sample.kt"
        )
        assertEquals(1, reports.size)
        assertEquals(4, reports.first().line)
    }

    @Test
    fun `handles fun interface annotated getter and multi-template raw strings`() {
        val scores = score(
            """
            fun interface Fetcher {
                fun fetch(url: String): ByteArray
            }

            class Cache {
                val size: Int
                    @Synchronized get() = if (true) 1 else 0

                fun render(a: String?, b: String?): String = ${"\"\"\""}
                    {
                      "a": ${"$"}{a?.let { "\"${"$"}it\"" } ?: "null"},
                      "b": ${"$"}{b?.let { "\"${"$"}it\"" } ?: "null"}
                    }
                ${"\"\"\""}.trimIndent()

                fun afterRender(x: Boolean): Int = if (x) 1 else 0
            }
            """.trimIndent()
        )
        assertEquals(null, scores["Fetcher"])
        assertEquals(2, scores["Cache.size.get"])
        assertEquals(0, scores["Cache.render"])
        assertEquals(2, scores["Cache.afterRender"])
    }

    @Test
    fun `original convertBrowseObjects snapshot scores 19`() {
        val scores = score(
            """
            class CrunchyrollPlatform {
                private suspend fun convertBrowseObjects(
                    browseObjects: List<CrunchyrollBrowseObject>,
                    country: Country
                ): List<PlatformEpisode> {
                    val episodeEntries = browseObjects.mapNotNull { browseObject ->
                        if (browseObject.id.isBlank())
                            return@mapNotNull null
                        browseObject.episodeMetadata?.let { metadata -> browseObject to metadata }
                    }

                    if (episodeEntries.isEmpty())
                        return emptyList()

                    val seriesById = fetchSeriesObjects(
                        country,
                        episodeEntries.mapNotNull { it.second.seriesId?.takeIf(String::isNotBlank) }.toSet()
                    )

                    val animes = mutableMapOf<String, PlatformAnime>()

                    return episodeEntries.mapNotNull { (browseObject, metadata) ->
                        val seriesId = metadata.seriesId?.takeIf(String::isNotBlank)
                            ?: return@mapNotNull null
                        val series = seriesById[seriesId]
                        if (series == null) {
                            logger.warning("skip")
                            return@mapNotNull null
                        }

                        val anime = animes[seriesId] ?: run {
                            val resolved = series.toPlatformAnime(seriesId, metadata.seriesTitle, country)
                            if (resolved == null) {
                                logger.fine("skip")
                                return@mapNotNull null
                            }
                            resolved.also { animes[seriesId] = it }
                        }

                        var conversionFailed = false
                        val episode = try {
                            browseObject.toPlatformEpisode(metadata, anime, series, country)
                        } catch (e: TeaserEpisodeException) {
                            logger.fine(e.message)
                            conversionFailed = true
                            null
                        } catch (e: MissingAudioLocaleException) {
                            logger.warning(e.message)
                            conversionFailed = true
                            null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            logger.warning("skip")
                            conversionFailed = true
                            null
                        }

                        if (episode == null && !conversionFailed)
                            logger.fine("filtered out")

                        episode
                    }
                }
            }
            """.trimIndent()
        )
        assertEquals(19, scores["CrunchyrollPlatform.convertBrowseObjects"])
    }

    @Test
    fun `formatter renders explain text and json`() {
        val reports = CognitiveComplexityRule.analyzeSource(
            """
            fun nested(a: Boolean, b: Boolean): Int {
                if (a) {
                    if (b) return 1
                }
                return 0
            }
            """.trimIndent(),
            "src/Nested.kt"
        )
        val text = LintReportFormatter.formatComplexityText(
            reports = reports,
            maxComplexity = 2,
            showAll = false,
            explain = true
        )
        assertTrue(text.contains("src/Nested.kt:1: nested = 3 [OVER, limit 2]"))
        assertTrue(text.contains("L2: +1 if (+1)"))
        assertTrue(text.contains("L3: +2 if (+1 + 1 nesting)"))

        val json = LintReportFormatter.formatComplexityJson(
            reports = reports,
            maxComplexity = 2,
            showAll = false
        )
        assertTrue(json.contains("\"maxComplexity\": 2"))
        assertTrue(json.contains("\"violationCount\": 1"))
        assertTrue(json.contains("\"name\": \"nested\""))
        assertTrue(json.contains("\"total\": 2"))
    }
}
