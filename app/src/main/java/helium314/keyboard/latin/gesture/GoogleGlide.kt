package helium314.keyboard.latin.gesture

import android.content.Context
import com.google.android.keyboard.client.delight5.Decoder
import com.google.android.keyboard.client.delight5.JniUtil
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.latin.NgramContext
import helium314.keyboard.latin.common.InputPointers
import helium314.keyboard.latin.gesture.GlideWire.message
import helium314.keyboard.latin.gesture.GlideWire.nested
import helium314.keyboard.latin.utils.Log
import java.io.File

// The legacy dispatcher in this version of Delight5 is process-global.
internal object GoogleGlide {
    @Volatile private var loadedPack: InstalledGlide? = null
    private var initialized = false
    private var unavailable = false
    private var configuration: Pair<List<String>, Boolean>? = null
    private var layout: Keyboard? = null
    private var lastPath: IntArray? = null
    private var contextVersion = 0L
    private var sequence = 0L

    @Synchronized
    fun suggest(ctx: Context, languages: List<String>, keyboard: Keyboard, input: InputPointers,
                preceding: NgramContext, blockOffensive: Boolean, final: Boolean): List<GlideCandidate>? {
        if (unavailable || languages.isEmpty() ||
            languages.any { it != "en" && it != "fr" }) return null
        val count = input.pointerSize
        if (count < 2 || (1 until count).any { input.pointerIds[it] != input.pointerIds[0] }) return null
        try {
            val pack = loadedPack ?: GlidePack.current(ctx) ?: return null
            if (!initialized) {
                val crashDir = File(ctx.cacheDir, "glide-crashes")
                check(crashDir.isDirectory || crashDir.mkdirs())
                loadedPack = pack
                System.load(File(pack.root, GlidePack.library).absolutePath)
                check(JniUtil.init(crashDir.absolutePath.toByteArray(), false, false) == 0x10004)
                initialized = true
            }
            val config = languages to blockOffensive
            if (configuration != config) {
                configure(ctx, pack, languages, keyboard, blockOffensive)
                configuration = config
                layout = keyboard
                lastPath = null
            } else if (layout !== keyboard) {
                setLayout(keyboard)
                layout = keyboard
                lastPath = null
            }
            val path = IntArray(count * 3)
            for (i in 0 until count) {
                path[i * 3] = input.xCoordinates[i]
                path[i * 3 + 1] = input.yCoordinates[i]
                path[i * 3 + 2] = input.times[i]
            }
            val previous = lastPath
            if (previous == null || previous.size > path.size || previous.indices.any { previous[it] != path[it] }) {
                val words = (preceding.prevWordCount downTo 1).mapNotNull { preceding.getNthPrevWord(it)?.toString() }
                    .filter { it.isNotBlank() }
                val text = if (words.isEmpty()) "" else words.joinToString(" ", postfix = " ")
                val response = Decoder.parseInputContextNative(message {
                    writeString(1, text); writeString(2, ""); writeString(3, "")
                    writeInt32(4, 0); writeInt32(5, 0); writeInt32(6, 0); nested(7) {}
                })
                contextVersion = checkNotNull(GlideWire.number(response, 5))
            }
            val response = Decoder.decodeNative(message {
                writeInt32(1, 10)
                nested(2) {
                    for (i in 0 until count) nested(1) {
                        val action = when {
                            i == 0 -> 0
                            final && i == count - 1 -> 1
                            else -> 2
                        }
                        writeInt32(1, action)
                        writeInt32(2, input.pointerIds[i])
                        writeFloat(3, input.xCoordinates[i].toFloat())
                        writeFloat(4, input.yCoordinates[i].toFloat())
                        val elapsed = (input.times[i] - input.times[0]).coerceAtLeast(0)
                        writeInt32(5, elapsed)
                        writeInt32(25, elapsed)
                    }
                    writeInt32(2, 1)
                }
                nested(7) { writeInt32(1, 0); writeInt64(2, contextVersion); writeInt32(3, 1) }
                writeInt64(8, ++sequence)
            })
            lastPath = if (final) null else path
            val update = GlideWire.messages(response, 2).lastOrNull() ?: return emptyList()
            GlideWire.number(update, 1)?.let { contextVersion = it }
            return GlideWire.candidates(update, languages)
        } catch (e: LinkageError) {
            unavailable = true
            Log.w("GoogleGlide", "Could not load the decoder on this device", e)
        } catch (e: Exception) {
            configuration = null
            lastPath = null
            Log.w("GoogleGlide", "Could not complete the gesture", e)
        }
        return null
    }

    private fun configure(ctx: Context, pack: InstalledGlide, languages: List<String>, keyboard: Keyboard,
                          blockOffensive: Boolean) {
        val work = File(ctx.cacheDir, "glide-session")
        check(work.isDirectory || work.mkdirs())
        Decoder.createOrResetDecoderNative(message {
            nested(1) {
                for (language in languages) nested(1) {
                    writeString(1, language)
                    if (language == "en") writeString(2, "US")
                }
                writeString(3, work.absolutePath)
                writeBool(9, blockOffensive)
                nested(11) { writeInt32(1, 1); writeInt32(2, 5) }
            }
        })
        setLayout(keyboard)
        loadModels(pack, languages)
        check(Decoder.tryInitializeNative(0))
        Decoder.beginSessionNative(message { writeInt64(1, ++sequence); writeInt64(2, 0) })
    }

    private fun setLayout(keyboard: Keyboard) {
        Decoder.setKeyboardLayoutNative(message {
            nested(1) {
                writeFloat(1, keyboard.mMostCommonKeyWidth.toFloat())
                writeFloat(2, keyboard.mMostCommonKeyHeight.toFloat())
                writeFloat(3, keyboard.mOccupiedWidth.toFloat())
                writeFloat(4, keyboard.mOccupiedHeight.toFloat())
                for (key in keyboard.sortedKeys) {
                    val code = Character.toLowerCase(key.code)
                    if (code <= 0 || !Character.isValidCodePoint(code) || key.width <= 0 || key.height <= 0) continue
                    nested(5) {
                        writeInt32(1, code)
                        writeFloat(2, key.x + key.width / 2f)
                        writeFloat(3, key.y + key.height / 2f)
                        writeFloat(4, key.width.toFloat())
                        writeFloat(5, key.height.toFloat())
                        writeString(9, String(Character.toChars(code)))
                    }
                }
            }
        })
    }

    private fun loadModels(pack: InstalledGlide, languages: List<String>) {
        for (language in languages) {
            val model = File(pack.root, "$language.dict")
            check(Decoder.loadLanguageModelNative(message {
                nested(1) {
                    writeInt32(1, 1)
                    writeString(4, model.absolutePath)
                    writeInt32(5, 0)
                    writeInt32(6, model.length().toInt())
                    writeString(7, language)
                    writeString(8, if (language == "en") "US" else "FR")
                    writeInt64(9, pack.modelVersion)
                }
            }))
        }
    }
}
