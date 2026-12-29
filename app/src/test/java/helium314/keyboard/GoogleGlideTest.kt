package helium314.keyboard

import helium314.keyboard.latin.gesture.GlideCandidate
import helium314.keyboard.latin.gesture.GlideWire
import helium314.keyboard.latin.gesture.GlideWire.message
import helium314.keyboard.latin.gesture.GlideWire.nested
import org.junit.Assert.assertEquals
import org.junit.Test

class GoogleGlideTest {
    @Test fun committedWordAndAlternativesKeepTheirNativeLanguageAndOrder() {
        val update = message {
            writeInt64(1, 17)
            nested(3) {
                nested(1) { writeString(2, "Hello"); writeInt32(9, 2) }
                nested(1) { writeString(2, "bonjour"); writeInt32(9, 1) }
                nested(9) { writeString(2, "bonjour"); writeInt32(9, 1) }
            }
        }
        assertEquals(17L, GlideWire.number(update, 1))
        assertEquals(listOf(GlideCandidate("bonjour", "fr"), GlideCandidate("Hello", "en")),
            GlideWire.candidates(update, listOf("fr", "en")))
    }

    @Test fun previewReadsRepeatedAlternativesAndPreservesAccents() {
        val update = message {
            nested(3) {
                nested(1) { writeString(2, "été"); writeInt32(9, 2) }
                nested(1) { writeString(2, "être"); writeInt32(9, 2) }
                nested(1) { writeString(2, ""); writeInt32(9, 1) }
            }
        }
        assertEquals(listOf(GlideCandidate("été", "fr"), GlideCandidate("être", "fr")),
            GlideWire.candidates(update, listOf("en", "fr")))
    }
}
