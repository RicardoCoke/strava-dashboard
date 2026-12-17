package app.stravadashboard.persistence

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

private const val BYTE_ORDER_MARK_CODE = 0xFEFF
private val BYTE_ORDER_MARK: String = Char(BYTE_ORDER_MARK_CODE).toString()

/** Strict UTF-8 (BOM stripped), falling back to Windows-1252: what spreadsheet exports come as (004, 036). */
internal fun decodeText(bytes: ByteArray): String {
    val text =
        try {
            Charsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }
    return text.removePrefix(BYTE_ORDER_MARK)
}
