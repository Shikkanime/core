#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.11"
# dependencies = [
#     "tree-sitter>=0.23",
#     "tree-sitter-kotlin>=1.0",
# ]
# ///
"""Unit tests for tools/check_complexity.py."""

from __future__ import annotations

import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from check_complexity import analyze_source


def score(kotlin_code: str) -> dict[str, int]:
    return {r.name: r.complexity for r in analyze_source(kotlin_code.encode("utf-8"))}


class CheckComplexityTest(unittest.TestCase):
    def test_straight_line_function_is_zero(self) -> None:
        scores = score(
            """
            fun add(a: Int, b: Int): Int {
                val c = a + b
                return c
            }
            """
        )
        self.assertEqual(scores["add"], 0)

    def test_if_else_if_else_chain_and_braceless_if(self) -> None:
        scores = score(
            """
            fun classify(x: Int): String {
                if (x < 0)
                    return "neg"
                else if (x == 0)
                    return "zero"
                else
                    return "pos"
            }
            """
        )
        # if (+1) + else if (+1) + else (+1) = 3
        self.assertEqual(scores["classify"], 3)

    def test_nested_if_adds_nesting_penalty(self) -> None:
        scores = score(
            """
            fun nested(a: Boolean, b: Boolean): Int {
                if (a) {
                    if (b) return 1
                }
                return 0
            }
            """
        )
        # outer if (+1) + inner if (+1 + 1 nesting) = 3
        self.assertEqual(scores["nested"], 3)

    def test_when_expression_ignores_else_branch(self) -> None:
        scores = score(
            """
            fun label(x: Int): String = when (x) {
                1 -> "one"
                2 -> if (x > 1) "two" else "other"
                else -> "many"
            }
            """
        )
        # when (+1) + if inside when_entry (+1 + 1 nesting) + else (+1) = 4
        self.assertEqual(scores["label"], 4)

    def test_loops_and_labeled_jumps(self) -> None:
        scores = score(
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
            """
        )
        # for (+1, nest 0->1)
        # while (+1 + 1 = +2, nest 1->2)
        # do-while (+1 + 2 = +3, nest 2->3)
        # 3x if (+1 + 3 = +4 each = 12)
        # break@outer (+1), continue@outer (+1), unlabeled break (0)
        # Total = 1 + 2 + 3 + 12 + 2 = 20
        self.assertEqual(scores["loops"], 20)

    def test_try_catch_finally_at_root_and_in_lambda(self) -> None:
        scores = score(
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
            """
        )
        self.assertEqual(scores["rootTry"], 2)
        self.assertEqual(scores["lambdaTry"], 2)

    def test_logical_operator_sequences(self) -> None:
        scores = score(
            """
            fun sameOp(a: Boolean, b: Boolean, c: Boolean) = a && b && c
            fun mixedOps(a: Boolean, b: Boolean, c: Boolean, d: Boolean) = a && b || c && d
            fun parensSame(a: Boolean, b: Boolean, c: Boolean) = (a && b) && c
            fun negatedGroup(a: Boolean, b: Boolean, c: Boolean) = a && !(b && c)
            """
        )
        self.assertEqual(scores["sameOp"], 1)
        self.assertEqual(scores["mixedOps"], 3)
        self.assertEqual(scores["parensSame"], 1)
        self.assertEqual(scores["negatedGroup"], 2)

    def test_lambdas_anonymous_and_local_functions_add_nesting_only(self) -> None:
        scores = score(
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
            """
        )
        # local fn (nest 0->1): if (+1 + 1 = 2)
        # anon fn (nest 0->1): if (+1 + 1 = 2)
        # let (0->1) -> run (1->2): if (+1 + 2 = 3) + else (+1) = 4
        # Total = 2 + 2 + 4 = 8
        self.assertEqual(scores["scopes"], 8)

    def test_safe_calls_elvis_and_labeled_return_score_zero(self) -> None:
        scores = score(
            """
            fun idiomatic(xs: List<String?>): List<String> =
                xs.mapNotNull { item ->
                    val clean = item?.trim() ?: return@mapNotNull null
                    clean.takeIf { it.isNotEmpty() }
                }
            """
        )
        self.assertEqual(scores["idiomatic"], 0)

    def test_direct_recursion_vs_external_method_call(self) -> None:
        scores = score(
            """
            class Node(val next: Node?) {
                fun depth(): Int = if (next == null) 1 else 1 + next.depth()
                fun countDown(n: Int): Int = if (n <= 0) 0 else countDown(n - 1)
                fun thisCall(n: Int): Int = if (n <= 0) 0 else this.thisCall(n - 1)
            }
            """
        )
        # `next.depth()` calls another receiver, not direct recursion on self.
        self.assertEqual(scores["Node.depth"], 2)
        # `if` (+1) + `else` (+1) + `countDown(...)` (+1) = 3
        self.assertEqual(scores["Node.countDown"], 3)
        self.assertEqual(scores["Node.thisCall"], 3)

    def test_original_convert_browse_objects_snapshot_is_19(self) -> None:
        scores = score(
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
            """
        )
        self.assertEqual(scores["CrunchyrollPlatform.convertBrowseObjects"], 19)


if __name__ == "__main__":
    unittest.main()
