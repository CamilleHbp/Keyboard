package helium314.keyboard.latin.gesture

import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import java.io.ByteArrayOutputStream

internal data class GlideCandidate(val word: String, val language: String?)

internal object GlideWire {
    fun message(build: CodedOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        val out = CodedOutputStream.newInstance(bytes)
        out.build()
        out.flush()
        return bytes.toByteArray()
    }

    fun CodedOutputStream.nested(field: Int, build: CodedOutputStream.() -> Unit) =
        writeByteArray(field, message(build))

    private fun scan(bytes: ByteArray, read: CodedInputStream.(Int) -> Boolean) {
        val input = CodedInputStream.newInstance(bytes)
        while (!input.isAtEnd) {
            val tag = input.readTag()
            if (!input.read(tag)) check(input.skipField(tag))
        }
    }

    fun messages(bytes: ByteArray, field: Int): List<ByteArray> = buildList {
        scan(bytes) { tag ->
            if (tag != (field * 8 + 2)) false else {
                add(readByteArray())
                true
            }
        }
    }

    fun candidates(update: ByteArray, languages: List<String>): List<GlideCandidate> =
        messages(update, 3).flatMap { span ->
            // A committed candidate may move from the alternatives list into field 9.
            (messages(span, 9) + messages(span, 1)).mapNotNull { wire ->
                val word = messages(wire, 2).lastOrNull()?.toString(Charsets.UTF_8)
                if (word.isNullOrBlank()) null else {
                    val slot = number(wire, 9)?.toInt() ?: 0
                    GlideCandidate(word, languages.getOrNull(slot - 1))
                }
            }
        }.distinctBy { it.word }

    fun number(bytes: ByteArray, field: Int): Long? {
        var result: Long? = null
        scan(bytes) { tag ->
            if (tag != field * 8) false else {
                result = readInt64()
                true
            }
        }
        return result
    }
}
