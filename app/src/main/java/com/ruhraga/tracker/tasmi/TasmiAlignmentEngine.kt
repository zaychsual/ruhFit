package com.ruhraga.tracker.tasmi

import com.ruhraga.tracker.ui.state.MushafWord

enum class TasmiIntroType {
    TAAWUDZ,
    BASMALAH
}

data class AlignmentStepResult(
    val newlyRevealedWordIds: List<Int>,
    val newlyMissedWordIds: List<Int>,
    val nextCursorIndex: Int,
    val matchedCount: Int,
    val mismatchDetected: Boolean,
    val pageCompleted: Boolean,
    val introRecited: TasmiIntroType? = null
)

/**
 * Sliding-window fuzzy word alignment engine comparing Whisper Arabic transcripts
 * against normalized Uthmani Mushaf words on the active page.
 */
class TasmiAlignmentEngine(
    allWords: List<MushafWord>
) {
    private val pageWords: List<MushafWord> = allWords.filter { !it.isAyahEnd }
    private val skeletons: List<String> = pageWords.map { ArabicNormalizer.rasmSkeleton(it.textClean) }

    var cursorIndex: Int = 0
        private set

    var segmentStartCursor: Int = 0
        private set

    fun jumpCursorTo(index: Int) {
        val clamped = index.coerceIn(0, pageWords.size)
        cursorIndex = clamped
        segmentStartCursor = clamped
    }

    fun jumpAfterWordId(wordId: Int) {
        val idx = pageWords.indexOfFirst { it.id == wordId }
        if (idx >= 0) {
            jumpCursorTo(idx + 1)
        }
    }

    fun jumpToSurahStart(surahId: Int): Boolean {
        val idx = pageWords.indexOfFirst { it.surahId == surahId }
        if (idx < 0) return false
        jumpCursorTo(idx)
        return true
    }

    fun reset() {
        cursorIndex = 0
        segmentStartCursor = 0
    }

    fun currentTargetWord(): MushafWord? = pageWords.getOrNull(cursorIndex)

    fun currentTargetWordId(): Int? = pageWords.getOrNull(cursorIndex)?.id

    fun processTranscript(rawTranscript: String, isFinal: Boolean): AlignmentStepResult {
        var spokenTokens = ArabicNormalizer.tokenize(rawTranscript)
        if (spokenTokens.isEmpty() || segmentStartCursor >= pageWords.size) {
            if (isFinal) {
                segmentStartCursor = cursorIndex
            }
            return AlignmentStepResult(
                newlyRevealedWordIds = emptyList(),
                newlyMissedWordIds = emptyList(),
                nextCursorIndex = cursorIndex,
                matchedCount = 0,
                mismatchDetected = false,
                pageCompleted = cursorIndex >= pageWords.size
            )
        }

        var detectedIntro: TasmiIntroType? = null
        val startWord = pageWords.getOrNull(segmentStartCursor)
        val isAtSurahOpening = startWord != null &&
            startWord.ayahNumber == 1 &&
            startWord.wordPosition <= 2

        val (afterTaawudz, taawudzMatched) = stripLeadingPhrase(
            tokens = spokenTokens,
            phrase = TAAWUDZ_TOKENS,
            minMatches = 3,
            requiredAnchors = TAAWUDZ_ANCHORS
        )
        if (taawudzMatched) {
            spokenTokens = afterTaawudz
            detectedIntro = TasmiIntroType.TAAWUDZ
        }

        val isFatihahAyah1 = startWord != null &&
            startWord.surahId == 1 &&
            startWord.ayahNumber == 1
        if (!isFatihahAyah1 && isAtSurahOpening && spokenTokens.isNotEmpty()) {
            val (afterBasmalah, basmalahMatched) = stripLeadingPhrase(
                tokens = spokenTokens,
                phrase = BASMALAH_TOKENS,
                minMatches = 3,
                requiredAnchors = BASMALAH_ANCHORS
            )
            if (basmalahMatched) {
                spokenTokens = afterBasmalah
                detectedIntro = TasmiIntroType.BASMALAH
            }
        }

        if (detectedIntro != null && spokenTokens.isEmpty()) {
            if (isFinal) {
                segmentStartCursor = cursorIndex
            }
            return AlignmentStepResult(
                newlyRevealedWordIds = emptyList(),
                newlyMissedWordIds = emptyList(),
                nextCursorIndex = cursorIndex,
                matchedCount = 0,
                mismatchDetected = false,
                pageCompleted = cursorIndex >= pageWords.size,
                introRecited = detectedIntro
            )
        }

        val matchedIds = mutableListOf<Int>()
        val skippedIds = mutableListOf<Int>()
        var scanCursor = segmentStartCursor
        var i = 0

        while (i < spokenTokens.size && scanCursor < pageWords.size) {
            val spoken = spokenTokens[i]

            // Guard against harmlessly repeating the word just before segmentStartCursor
            if (matchedIds.isEmpty() && scanCursor > 0) {
                val prev1 = pageWords[scanCursor - 1]
                val prev2 = pageWords.getOrNull(scanCursor - 2)
                val simPrev1 = wordSimilarity(spoken, prev1.textClean, skeletons[scanCursor - 1])
                val simPrev2 = if (prev2 != null) {
                    wordSimilarity(spoken, prev2.textClean, skeletons[scanCursor - 2])
                } else 0f
                val simCurr = wordSimilarity(spoken, pageWords[scanCursor].textClean, skeletons[scanCursor])
                if (simCurr < DIRECT_THRESHOLD && maxOf(simPrev1, simPrev2) >= 0.82f) {
                    i += 1
                    continue
                }
            }

            // 2-to-1 spoken merge (e.g. "يا" + "ايها" -> "يايها")
            if (i + 1 < spokenTokens.size) {
                val mergedSpoken = spoken + spokenTokens[i + 1]
                val simMerged = wordSimilarity(
                    mergedSpoken,
                    pageWords[scanCursor].textClean,
                    skeletons[scanCursor]
                )
                if (simMerged >= MERGE_THRESHOLD) {
                    matchedIds.add(pageWords[scanCursor].id)
                    scanCursor += 1
                    i += 2
                    continue
                }
            }

            // 1-to-2 expected merge (e.g. "الا" -> "ان" + "لا")
            if (scanCursor + 1 < pageWords.size) {
                val mergedExpected = pageWords[scanCursor].textClean + pageWords[scanCursor + 1].textClean
                val simMerged = wordSimilarity(
                    spoken,
                    mergedExpected,
                    ArabicNormalizer.rasmSkeleton(mergedExpected)
                )
                if (simMerged >= MERGE_THRESHOLD) {
                    matchedIds.add(pageWords[scanCursor].id)
                    matchedIds.add(pageWords[scanCursor + 1].id)
                    scanCursor += 2
                    i += 1
                    continue
                }
            }

            // Sliding-window lookahead match
            var matchedOffset = -1
            for (offset in 0..MAX_LOOKAHEAD) {
                val candidateIdx = scanCursor + offset
                if (candidateIdx >= pageWords.size) break
                val sim = wordSimilarity(spoken, pageWords[candidateIdx].textClean, skeletons[candidateIdx])
                val accepted = when (offset) {
                    0 -> sim >= DIRECT_THRESHOLD
                    1 -> sim >= SKIP_ONE_THRESHOLD
                    else -> {
                        val strongLongWord = sim >= SKIP_MULTI_THRESHOLD && spoken.length >= 4
                        val confirmedByNext = sim >= 0.72f &&
                            i + 1 < spokenTokens.size &&
                            candidateIdx + 1 < pageWords.size &&
                            wordSimilarity(
                                spokenTokens[i + 1],
                                pageWords[candidateIdx + 1].textClean,
                                skeletons[candidateIdx + 1]
                            ) >= DIRECT_THRESHOLD
                        strongLongWord || confirmedByNext
                    }
                }
                if (accepted) {
                    matchedOffset = offset
                    break
                }
            }

            if (matchedOffset >= 0) {
                for (k in 0 until matchedOffset) {
                    skippedIds.add(pageWords[scanCursor + k].id)
                }
                matchedIds.add(pageWords[scanCursor + matchedOffset].id)
                scanCursor += matchedOffset + 1
            }
            i += 1
        }

        val newCursor = maxOf(cursorIndex, scanCursor)
        cursorIndex = newCursor
        if (isFinal) {
            segmentStartCursor = newCursor
        }

        val mismatchDetected = isFinal && matchedIds.isEmpty() && spokenTokens.size >= 2
        val reportedMissed = if (isFinal) skippedIds.filter { it !in matchedIds } else emptyList()

        return AlignmentStepResult(
            newlyRevealedWordIds = matchedIds,
            newlyMissedWordIds = reportedMissed,
            nextCursorIndex = newCursor,
            matchedCount = matchedIds.size,
            mismatchDetected = mismatchDetected,
            pageCompleted = newCursor >= pageWords.size,
            introRecited = detectedIntro
        )
    }

    private fun stripLeadingPhrase(
        tokens: List<String>,
        phrase: List<String>,
        minMatches: Int,
        requiredAnchors: Set<String>
    ): Pair<List<String>, Boolean> {
        if (tokens.size < minMatches) return tokens to false
        var tokenIdx = 0
        var phraseIdx = 0
        var matches = 0
        var anchorMatched = false
        var lastMatchedTokenIdx = -1
        val maxScan = minOf(tokens.size, phrase.size + 1)

        while (tokenIdx < maxScan && phraseIdx < phrase.size) {
            val tok = tokens[tokenIdx]
            var matchedAt = -1
            for (p in phraseIdx until phrase.size) {
                val target = phrase[p]
                if (wordSimilarity(tok, target, ArabicNormalizer.rasmSkeleton(target)) >= 0.72f) {
                    matchedAt = p
                    break
                }
            }
            if (matchedAt >= 0) {
                matches += 1
                if (phrase[matchedAt] in requiredAnchors) {
                    anchorMatched = true
                }
                lastMatchedTokenIdx = tokenIdx
                phraseIdx = matchedAt + 1
            }
            tokenIdx += 1
        }

        return if (matches >= minMatches && anchorMatched && lastMatchedTokenIdx >= 0) {
            tokens.subList(lastMatchedTokenIdx + 1, tokens.size) to true
        } else {
            tokens to false
        }
    }

    private fun wordSimilarity(spoken: String, expected: String, expectedSkeleton: String): Float {
        if (spoken == expected) return 1.0f
        if (spoken.isEmpty() || expected.isEmpty()) return 0f

        val spokenSkel = ArabicNormalizer.rasmSkeleton(spoken)
        if (spokenSkel == expectedSkeleton && spokenSkel.isNotEmpty()) return 0.96f

        val minLen = minOf(spoken.length, expected.length)
        if (minLen <= 2) {
            return if (spoken == expected) 1.0f else 0f
        }

        val rawSim = levenshteinSimilarity(spoken, expected)
        val skelSim = 0.96f * levenshteinSimilarity(spokenSkel, expectedSkeleton)
        return maxOf(rawSim, skelSim)
    }

    private fun levenshteinSimilarity(a: String, b: String): Float {
        val maxLen = maxOf(a.length, b.length)
        if (maxLen == 0) return 1.0f
        val dist = levenshteinDistance(a, b)
        return 1f - (dist.toFloat() / maxLen.toFloat())
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n

        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)
        for (i in 1..n) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..m) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[m]
    }

    companion object {
        private const val MAX_LOOKAHEAD = 5
        private const val DIRECT_THRESHOLD = 0.68f
        private const val SKIP_ONE_THRESHOLD = 0.74f
        private const val SKIP_MULTI_THRESHOLD = 0.90f
        private const val MERGE_THRESHOLD = 0.74f

        private val TAAWUDZ_TOKENS = listOf("اعوذ", "بالله", "من", "الشيطان", "الرجيم")
        private val TAAWUDZ_ANCHORS = setOf("بالله", "الشيطان", "الرجيم")
        private val BASMALAH_TOKENS = listOf("بسم", "الله", "الرحمن", "الرحيم")
        private val BASMALAH_ANCHORS = setOf("بسم", "الرحمن", "الرحيم")
    }
}
