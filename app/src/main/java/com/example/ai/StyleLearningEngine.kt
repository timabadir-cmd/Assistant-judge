package com.example.ai

import com.example.model.CaseType
import com.example.model.JudicialCase
import com.example.model.QualityGrade
import com.example.model.SourceKind

data class StyleLearningMatch(
    val sourceCase: JudicialCase,
    val score: Double,
    val matchedPhrases: List<String>
)

data class SemanticStyleContext(
    val totalLearnedCount: Int,
    val matchedPrecedents: List<StyleLearningMatch>,
    val extractedKeyPhrases: List<String>,
    val promptInjectionText: String
)

object StyleLearningEngine {

    private val canonicalLegalPhrases = listOf(
        "መዝገቡ የተቀጠረው ለውሳኔ ሲሆን",
        "መዝገቡ የተቀጠረው ለብይን ሲሆን",
        "ተመርምሮ የሚከተለው ተወስኗል",
        "ተመርምሮ የሚከተለው ተበይኗል",
        "ለዚህ ውሳኔ ምክንያት የሆነው",
        "ለዚህ ብይን ምክንያት የሆነው",
        "የግራ ቀኙ መከራከሪያዎች",
        "ጭብጥ በመያዝ እንደሚከተለው መርምረናል",
        "ወደ ያዝነው ጭብጥ ስንመለስ",
        "ወደ ሌላኛው ጭብጥ ስንመጣ",
        "የፌዴራል ሰበር ሰሚ ችሎት",
        "አስገዳጅ የሕግ ትርጓሜ",
        "በፍ/ሥ/ሥ ሕግ አንቀፅ",
        "በፍትሐብሔር ሕግ አንቀጽ",
        "በፍ/ሥ/ሥ ሕግ አንቀጽ 348(2)",
        "በፍ/ሥ/ሥ ሕግ አንቀጽ 244",
        "የማስረዳት ሸክም",
        "የዳኝነት ሥልጣን",
        "የመጀመሪያ ደረጃ መቃወሚያ",
        "ግራ ቀኙ በዚህ ፍ/ቤት ላወጡት ወጪ",
        "በውሳኔው ቅር የተሰኘ ይግባኝ መብት ነው",
        "መዝገቡ ተዘግቷል መዝገብ ቤት ይመለስ",
        "የማይነበብ የዳኛው ፊርማ አለበት",
        "የማይነበብ የሶስቱም ዳኞች ፊርማ አለበት"
    )

    private val stopWords = setOf(
        "እና", "ወይም", "ነው", "ናቸው", "ሲሆን", "ስለሆነም", "በዚህ", "ከዚህ", "ላይ", "ውስጥ",
        "ጋር", "እንደ", "በቀን", "ወደ", "የሆነ", "ያለ", "ግን", "ነገር", "ብቻ", "the", "and"
    )

    fun extractLegalKeywords(text: String, maxKeywords: Int = 18): List<String> {
        val foundPhrases = canonicalLegalPhrases.filter { text.contains(it) }.take(8)
        val tokens = text
            .replace(Regex("[፣፤።፡?!()\\[\\]\"'\\n\\r]"), " ")
            .split(Regex("\\s+"))
            .asSequence()
            .map { it.trim() }
            .filter { it.length >= 3 && it !in stopWords }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(maxKeywords - foundPhrases.size)
            .toList()
        return (foundPhrases + tokens).distinct().take(maxKeywords)
    }

    fun buildSemanticStyleContext(
        allCases: List<JudicialCase>,
        targetCaseType: CaseType,
        currentCaseNumber: String,
        currentJudges: String,
        currentQueryText: String
    ): SemanticStyleContext {
        val eligibleReferences = allCases.filter {
            it.sourceKind == SourceKind.IMPORTED_STYLE_REF ||
                it.qualityGrade == QualityGrade.EXCELLENT ||
                it.qualityGrade == QualityGrade.GOOD
        }

        val queryTokens = (currentCaseNumber + " " + currentJudges + " " + currentQueryText)
            .replace(Regex("[፣፤።፡?!()\\[\\]\"'\\n\\r]"), " ")
            .split(Regex("\\s+"))
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 && it !in stopWords }
            .toSet()

        val scored = eligibleReferences.map { candidate ->
            var score = 0.0
            if (candidate.caseType == targetCaseType) score += 5.0
            if (candidate.sourceKind == SourceKind.IMPORTED_STYLE_REF) score += 3.5
            when (candidate.qualityGrade) {
                QualityGrade.EXCELLENT -> score += 4.0
                QualityGrade.GOOD -> score += 1.5
                else -> Unit
            }

            val candidateTextLower = (candidate.draftContent + " " + candidate.plaintiffSummary + " " + candidate.defendantSummary).lowercase()
            val candidateTokens = candidate.keywords.map { it.lowercase() }.toSet()

            var overlapCount = 0
            for (qt in queryTokens) {
                if (qt in candidateTokens || candidateTextLower.contains(qt)) {
                    overlapCount++
                }
            }
            score += overlapCount * 0.8

            val matchedPhrases = canonicalLegalPhrases.filter { candidate.draftContent.contains(it) }
            score += matchedPhrases.size * 0.3

            StyleLearningMatch(
                sourceCase = candidate,
                score = score,
                matchedPhrases = matchedPhrases
            )
        }
            .sortedByDescending { it.score }
            .take(3)

        val topKeyPhrases = scored
            .flatMap { it.matchedPhrases + it.sourceCase.keywords }
            .distinct()
            .take(15)

        val injection = buildString {
            if (scored.isEmpty()) {
                append("ከማህደር የተጫነ ተጨማሪ ናሙና ስላልተገኘ ከላይ የተሰጠውን መደበኛ የዳኛ ኑህ አብነት (Template) በጥብቅ ተከተል።")
            } else {
                append("=== ከማህደር የተማሩ የዳኛ ኑህ የአጻጻፍ ስልት ናሙናዎች (Style-Matched Precedents) ===\n")
                if (topKeyPhrases.isNotEmpty()) {
                    append("ቁልፍ የዳኝነት ሐረጎችና የሕግ ቃላት፦ ${topKeyPhrases.joinToString("፣ ")}\n\n")
                }
                scored.forEachIndexed { idx, match ->
                    val c = match.sourceCase
                    val excerpt = c.draftContent.take(1600)
                    append("--- ናሙና ${idx + 1} (የመ/ቁ ${c.caseNumber} | ${c.caseType.amharicLabel} | ${c.qualityGrade.amharicLabel}) ---\n")
                    append(excerpt)
                    append("\n\n")
                }
            }
        }

        return SemanticStyleContext(
            totalLearnedCount = eligibleReferences.size,
            matchedPrecedents = scored,
            extractedKeyPhrases = topKeyPhrases,
            promptInjectionText = injection
        )
    }

    fun buildCompanionArchiveDigest(allCases: List<JudicialCase>): String {
        if (allCases.isEmpty()) return "በመተግበሪያው ማህደር ውስጥ የተቀመጠ መዝገብ ገና የለም።"
        val topCases = allCases.sortedByDescending { it.updatedAtMillis }.take(8)
        return buildString {
            append("በዳኛ ኑህ ማህደር ውስጥ ያሉ የቅርብ ጊዜ መዝገቦች (${allCases.size} ጠቅላላ)፦\n")
            topCases.forEach { c ->
                val summarySnippet = c.draftContent.replace("\n", " ").take(450)
                append("• የመ/ቁ ${c.caseNumber} (${c.ethiopianDate}) - ${c.caseType.amharicLabel} [${c.qualityGrade.amharicLabel}]: $summarySnippet...\n")
            }
        }
    }
}
