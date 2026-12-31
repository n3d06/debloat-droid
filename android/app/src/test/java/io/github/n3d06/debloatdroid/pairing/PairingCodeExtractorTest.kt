package io.github.n3d06.debloatdroid.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PairingCodeExtractorTest {
    private fun line(text: String, height: Int = 30) = TextLine(text, height)

    private fun extract(vararg lines: TextLine, ignored: Set<String> = emptySet()) =
        PairingCodeExtractor.extract(lines.toList(), ignored, listOf("Đang chờ mã ghép nối"))

    private val address = line("192.168.1.5:37123")

    @Test
    fun readsCodeFromDialogBelowATallerTitle() {
        assertEquals(
            "482913",
            extract(
                line("9:41"), line("Wireless debugging", 60), line("Pair with device", 40),
                line("Wi-Fi pairing code"), line("482913", 36), line("IP address & Port"), address,
            ),
        )
    }

    @Test
    fun acceptsSpacedAndLabelledForms() {
        assertEquals("123456", extract(line("123 456"), address))
        assertEquals("123456", extract(line("123\u00A0456"), address))
        assertEquals("012345", extract(line("Mã: 012345"), address))
    }

    @Test
    fun ignoresOtherNumbers() {
        listOf(
            "192.168.1.5:37123", "192.168.100.100", "12:34:56", "27/12/2026", "27.12.26", "2026-12-27",
            "0901234567", "090 123 456", "0901 234 567", "123 456 789", "+84 912 345 678", "(028) 123456",
            "20261227", "1234567", "12345", "123.456", "123,456", "#123456", "A123456", "123456B",
        ).forEach { assertNull(it, extract(line(it, 90), address)) }
    }

    @Test
    fun prefersTallestCandidateInDialog() {
        assertEquals("222222", extract(line("111111", 20), line("222222", 40), address))
    }

    @Test
    fun withoutAddressCodeMustStandOut() {
        assertEquals("482913", extract(line("Pairing code", 30), line("482913", 60)))
        assertNull(extract(line("Order", 30), line("482913", 30)))
    }

    @Test
    fun skipsRejectedCodes() {
        assertNull(extract(line("111111"), address, ignored = setOf("111111")))
        assertEquals("222222", extract(line("111111", 50), line("222222"), address, ignored = setOf("111111")))
    }

    @Test
    fun skipsScreensShowingOwnNotification() {
        assertNull(extract(line("Dang chờ mã ghép nối"), line("482913", 60), address))
    }

    @Test
    fun emptyScreenHasNoCode() = assertNull(extract())

    @Test
    fun confirmsOnlyTwoConsecutiveEqualReads() {
        val confirmer = CodeConfirmer()
        assertNull(confirmer.confirm("111111"))
        assertNull(confirmer.confirm(null))
        assertNull(confirmer.confirm("111111"))
        assertNull(confirmer.confirm("222222"))
        assertEquals("222222", confirmer.confirm("222222"))
        confirmer.reset()
        assertNull(confirmer.confirm("222222"))
    }
}
