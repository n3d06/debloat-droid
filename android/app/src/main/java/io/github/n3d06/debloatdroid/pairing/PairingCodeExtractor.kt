package io.github.n3d06.debloatdroid.pairing

import java.text.Normalizer

/** One recognised line of text and its height in pixels. */
data class TextLine(val text: String, val height: Int)

object PairingCodeExtractor {
    // Six digits, or 3+3, that are not part of a longer number, date, IP address or word.
    private val code = Regex(
        """(?<![\p{L}\d#+_]|[\d)][\s.:/,\-])(\d{3}) ?(\d{3})(?![\p{L}\d_]|[\s.:/,\-]\d)""",
    )
    private val ipAndPort = Regex("""\d{1,3}(?:\s?\.\s?\d{1,3}){3}\s?:\s?\d{2,5}""")

    /**
     * Returns the pairing code shown on screen, or null.
     *
     * With the dialog's IP:port visible, the tallest candidate wins. Without it, a candidate must
     * also stand out from all other text.
     *
     * @param ignored codes adbd already rejected
     * @param ownTexts texts of this app's notification; a screen showing one is skipped, because
     *   it may contain a half-typed reply
     */
    fun extract(
        lines: List<TextLine>,
        ignored: Set<String> = emptySet(),
        ownTexts: List<String> = emptyList(),
    ): String? {
        val own = ownTexts.map(::normalize).filter { it.isNotEmpty() }
        if (lines.any { line -> normalize(line.text).let { text -> own.any { it in text } } }) return null

        val candidates = lines
            .filterNot { ipAndPort.containsMatchIn(it.text) }
            .flatMap { line ->
                code.findAll(line.text.replace('\u00A0', ' '))
                    .map { TextLine(it.groupValues[1] + it.groupValues[2], line.height) to line }
            }
            .filterNot { (found, _) -> found.text in ignored }
        val (best, source) = candidates.maxByOrNull { (found, _) -> found.height } ?: return null

        if (lines.any { ipAndPort.containsMatchIn(it.text) }) return best.text
        val tallestOther = lines.filter { it !== source }.maxOfOrNull { it.height } ?: 0
        return best.text.takeIf { best.height >= tallestOther * 1.2 }
    }

    /** Letters and digits only, lower case, no diacritics: OCR often gets the rest wrong. */
    private fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase().replace('đ', 'd'), Normalizer.Form.NFD)
            .filter { it.isLetterOrDigit() }
}

/** Accepts a code only when two consecutive reads agree. */
class CodeConfirmer {
    private var last: String? = null

    fun confirm(code: String?): String? {
        val confirmed = code?.takeIf { it == last }
        last = code
        return confirmed
    }

    fun reset() {
        last = null
    }
}
