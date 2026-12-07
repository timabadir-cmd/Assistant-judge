package com.example

import com.example.ai.GeminiJudicialService
import com.example.ai.JudicialTemplates
import com.example.ai.StyleLearningEngine
import com.example.model.CaseType
import com.example.model.GeminiModelOption
import com.example.model.JudicialCase
import com.example.model.QualityGrade
import com.example.model.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `model option maps legacy 2_5 ids cleanly to 3_x and 4_x`() {
        assertEquals(GeminiModelOption.HYDROGEN_4, GeminiModelOption.fromModelId(null))
        assertEquals(GeminiModelOption.HYDROGEN_4, GeminiModelOption.fromModelId("gemini-4-hydrogen"))
        assertEquals(GeminiModelOption.FLASH_3_8, GeminiModelOption.fromModelId("gemini-2.5-flash"))
        assertEquals(GeminiModelOption.PRO_4_ARGON, GeminiModelOption.fromModelId("gemini-2.5-pro"))
        assertEquals(GeminiModelOption.FLASH_3_8, GeminiModelOption.fromModelId("gemini-3.8-flash"))
        assertEquals(GeminiModelOption.PRO_4_ARGON, GeminiModelOption.fromModelId("gemini-4-argon"))
    }

    @Test
    fun `semantic style learning prioritizes matching case type and excellent quality`() {
        val appealRef = JudicialCase(
            id = "1",
            userId = "u1",
            caseNumber = "31626",
            ethiopianDate = "10/02/2019",
            caseType = CaseType.APPEAL_JUDGMENT,
            judges = "ኑህ መሀመድ፣ አብራሂም ረሺድ",
            plaintiffSummary = "ይግባኝ",
            defendantSummary = "መልስ",
            draftContent = "መዝገቡ የተቀጠረው ለውሳኔ ሲሆን ተመርምሮ የሚከተለው ተወስኗል። በፍ/ሥ/ሥ ሕግ አንቀጽ 348(2)",
            qualityGrade = QualityGrade.EXCELLENT,
            sourceKind = SourceKind.IMPORTED_STYLE_REF
        )
        val directRef = appealRef.copy(
            id = "2",
            caseNumber = "29509",
            caseType = CaseType.DIRECT_JUDGMENT
        )

        val ctx = StyleLearningEngine.buildSemanticStyleContext(
            allCases = listOf(directRef, appealRef),
            targetCaseType = CaseType.APPEAL_JUDGMENT,
            currentCaseNumber = "31553",
            currentJudges = "ኑህ መሀመድ",
            currentQueryText = "ይግባኝ 348(2)"
        )

        assertEquals(2, ctx.totalLearnedCount)
        assertEquals("31626", ctx.matchedPrecedents.first().sourceCase.caseNumber)
        assertTrue(ctx.promptInjectionText.contains("31626"))
    }

    @Test
    fun `judicial templates include all three strict formats`() {
        assertTrue(JudicialTemplates.buildSystemInstruction(CaseType.APPEAL_JUDGMENT).contains("TEMPLATE A"))
        assertTrue(JudicialTemplates.buildSystemInstruction(CaseType.DIRECT_JUDGMENT).contains("TEMPLATE B"))
        assertTrue(JudicialTemplates.buildSystemInstruction(CaseType.DECREE).contains("TEMPLATE C"))
    }

    @Test
    fun `summarized arguments parser extracts case number, parties, and issues`() {
        val raw = """
            [[CASE_NUMBER]]
            31742

            [[PLAINTIFF_ARGUMENT]]
            ከሳሽ የብድር ውል መሰረት 50,000 ብር እንዲከፈል ጠይቀዋል።

            [[DEFENDANT_ARGUMENT]]
            ተከሳሽ ዕዳው መከፈሉን በመግለጽ የመጀመሪያ ደረጃ መቃወሚያ አቅርበዋል።

            [[PROPOSED_ISSUES]]
            1. በግራ ቀኙ መካከል የብድር ውል መኖሩና ገንዘቡ አለመከፈሉ።
        """.trimIndent()

        val service = GeminiJudicialService()
        val parsed = service.parseSummarizedArguments(raw, fallbackNotes = "" to "")

        assertEquals("31742", parsed.detectedCaseNumber)
        assertTrue(parsed.plaintiffSummary.contains("50,000 ብር"))
        assertTrue(parsed.defendantSummary.contains("መቃወሚያ"))
        assertTrue(parsed.proposedIssues.contains("1."))
    }

    @Test
    fun `error mapper surfaces diagnostic detail for 429 and app check errors`() {
        val service = GeminiJudicialService()
        val quotaMsg = service.toAmharicError(IllegalStateException("HTTP 429 RESOURCE_EXHAUSTED"), hasUserKey = true)
        assertTrue(quotaMsg.contains("429"))
        assertTrue(quotaMsg.contains("RESOURCE_EXHAUSTED"))

        val appCheckMsg = service.toAmharicError(IllegalStateException("App Check attestation failed"), hasUserKey = false)
        assertTrue(appCheckMsg.contains("App Check"))

        val combined403 = service.toAmharicError(
            IllegalStateException("Firebase AI: HTTP 403 Forbidden | Personal Key: HTTP 429 Quota"),
            hasUserKey = true
        )
        assertTrue(combined403.contains("App Check"))

        val timeoutMsg = service.toAmharicError(java.net.SocketTimeoutException("Read timed out"), hasUserKey = true)
        assertTrue(timeoutMsg.contains("ጊዜው አልፏል"))

        val offlineMsg = service.toAmharicError(java.net.UnknownHostException("Unable to resolve host"), hasUserKey = false)
        assertTrue(offlineMsg.contains("ኢንተርኔት"))
    }

    @Test
    fun `sanitizeApiKey strips env prefixes quotes and whitespace`() {
        assertEquals("AIzaTest1234", GeminiJudicialService.sanitizeApiKey("GEMINI_API_KEY=\"AIzaTest1234\"\n"))
        assertEquals("AIzaBearer99", GeminiJudicialService.sanitizeApiKey("  Bearer 'AIzaBearer99'  "))
        assertEquals("AIzaClean", GeminiJudicialService.sanitizeApiKey(" AIza Clean "))
    }
}
