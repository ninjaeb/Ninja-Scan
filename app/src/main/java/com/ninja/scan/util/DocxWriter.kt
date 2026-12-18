package com.ninja.scan.util

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a minimal but valid .docx (a zip of WordprocessingML parts): an
 * optional bold title followed by one paragraph per line of text. No
 * document library needed — same approach as [XlsxWriter].
 *
 * Pure JVM, so the output is unit-testable.
 */
object DocxWriter {

    /** [text] is split on line breaks; runs of blank lines collapse to one empty paragraph. */
    fun write(output: OutputStream, title: String?, text: String) {
        ZipOutputStream(output).use { zip ->
            fun part(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            part("[Content_Types].xml", CONTENT_TYPES)
            part("_rels/.rels", ROOT_RELS)
            part("word/document.xml", documentXml(title, text))
        }
    }

    internal fun documentXml(title: String?, text: String): String = buildString {
        append(XML_HEADER)
        append("<w:document xmlns:w=\"$W_NS\"><w:body>")
        if (!title.isNullOrBlank()) {
            append("<w:p><w:r><w:rPr><w:b/><w:sz w:val=\"32\"/></w:rPr>")
            append(textElement(title))
            append("</w:r></w:p>")
        }
        var previousBlank = false
        for (raw in text.lines()) {
            val line = raw.trimEnd()
            val blank = line.isBlank()
            if (blank && previousBlank) continue
            previousBlank = blank
            if (blank) {
                append("<w:p/>")
            } else {
                append("<w:p><w:r>")
                append(textElement(line))
                append("</w:r></w:p>")
            }
        }
        append("</w:body></w:document>")
    }

    private fun textElement(value: String): String =
        "<w:t xml:space=\"preserve\">${escape(value)}</w:t>"

    /** Escapes XML specials and drops characters that are illegal in XML 1.0. */
    internal fun escape(value: String): String = buildString {
        var i = 0
        while (i < value.length) {
            val cp = value.codePointAt(i)
            i += Character.charCount(cp)
            when {
                cp == '&'.code -> append("&amp;")
                cp == '<'.code -> append("&lt;")
                cp == '>'.code -> append("&gt;")
                cp == '"'.code -> append("&quot;")
                cp == 0x9 || cp == 0xA || cp == 0xD -> append(' ')
                // Valid XML 1.0 ranges; this also drops control characters
                // and unpaired surrogates.
                cp in 0x20..0xD7FF || cp in 0xE000..0xFFFD || cp in 0x10000..0x10FFFF ->
                    appendCodePoint(cp)
            }
        }
    }

    private const val XML_HEADER =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    private const val W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

    private const val CONTENT_TYPES = XML_HEADER +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" " +
        "ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd." +
        "openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
        "</Types>"

    private const val ROOT_RELS = XML_HEADER +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/" +
        "2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
        "</Relationships>"
}
