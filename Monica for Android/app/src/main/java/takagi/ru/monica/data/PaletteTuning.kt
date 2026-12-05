package takagi.ru.monica.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
enum class PaletteStyle { ORIGINAL, SOFT, VIVID, MONO }

@Serializable
data class PaletteTuning(
    val style: PaletteStyle = PaletteStyle.ORIGINAL,
    val contrast: Int = 0,
    val invert: Boolean = false,
    val primary: Int? = null,
) {
    fun encode(): String = codec.encodeToString(this)

    companion object {
        val Default = PaletteTuning()
        private val codec = Json { ignoreUnknownKeys = true }

        fun decode(raw: String?): PaletteTuning {
            if (raw == null || raw.length > 256) return Default
            return runCatching { codec.decodeFromString<PaletteTuning>(raw) }
                .getOrDefault(Default).let { it.copy(contrast = it.contrast.coerceIn(-100, 100),
                    primary = it.primary?.or(0xFF000000.toInt())) }
        }
    }
}
