package dev.buildgate.app.shared.media

data class PickedAppIcon(
    val bytes: ByteArray,
    val fileName: String,
    val mimeType: String,
    val width: Int,
    val height: Int
)

sealed interface AppIconValidationResult {
    data class Valid(val icon: PickedAppIcon) : AppIconValidationResult
    data class Invalid(val reason: String) : AppIconValidationResult
}

/**
 * Validates app icons against Google Play Store specs:
 * - Format: PNG, WebP, or JPEG
 * - File size: <= 1,024 KB (1 MB)
 * - Resolution: Square (1:1), 64x64 px to 512x512 px
 */
object AppIconValidator {
    const val MAX_ICON_BYTES = 1_048_576 // 1 MB (Google Play Store limit)
    const val MIN_ICON_DIMENSION = 64
    const val MAX_ICON_DIMENSION = 512   // 512x512 px (Google Play Store limit)
    const val MAX_SCREENSHOT_DIMENSION = 2560

    fun validate(
        bytes: ByteArray,
        rawFileName: String,
        requireSquare: Boolean = true,
        maxDimension: Int = MAX_ICON_DIMENSION
    ): AppIconValidationResult {
        if (bytes.isEmpty()) {
            return AppIconValidationResult.Invalid("Selected image file is empty.")
        }
        if (bytes.size > MAX_ICON_BYTES) {
            val kb = bytes.size / 1024
            return AppIconValidationResult.Invalid(
                "Image is ${kb} KB — max allowed is 1,024 KB (1 MB)."
            )
        }

        val parsed = parseImageHeader(bytes)
            ?: return AppIconValidationResult.Invalid("Unsupported format. Please choose a PNG, WebP, or JPEG image.")

        val (mimeType, width, height) = parsed
        if (width < MIN_ICON_DIMENSION || height < MIN_ICON_DIMENSION) {
            return AppIconValidationResult.Invalid(
                "Image is ${width}×${height} px — minimum is ${MIN_ICON_DIMENSION}×${MIN_ICON_DIMENSION} px."
            )
        }
        if (width > maxDimension || height > maxDimension) {
            return AppIconValidationResult.Invalid(
                "Image is ${width}×${height} px — max allowed is ${maxDimension}×${maxDimension} px."
            )
        }
        if (requireSquare && width != height) {
            return AppIconValidationResult.Invalid(
                "Icon must be square (1:1), e.g. 512×512 px. Selected image is ${width}×${height} px."
            )
        }

        val ext = when (mimeType) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val cleanName = rawFileName.trim().ifBlank { "app_icon.$ext" }
        val finalName = if (cleanName.contains('.')) cleanName else "$cleanName.$ext"
        return AppIconValidationResult.Valid(
            PickedAppIcon(
                bytes = bytes,
                fileName = finalName,
                mimeType = mimeType,
                width = width,
                height = height
            )
        )
    }

    private fun u8(bytes: ByteArray, offset: Int): Int = bytes[offset].toInt() and 0xFF
    private fun u16BE(bytes: ByteArray, offset: Int): Int = (u8(bytes, offset) shl 8) or u8(bytes, offset + 1)
    private fun u16LE(bytes: ByteArray, offset: Int): Int = u8(bytes, offset) or (u8(bytes, offset + 1) shl 8)
    private fun u24LE(bytes: ByteArray, offset: Int): Int =
        u8(bytes, offset) or (u8(bytes, offset + 1) shl 8) or (u8(bytes, offset + 2) shl 16)
    private fun u32BE(bytes: ByteArray, offset: Int): Int =
        (u8(bytes, offset) shl 24) or (u8(bytes, offset + 1) shl 16) or (u8(bytes, offset + 2) shl 8) or u8(bytes, offset + 3)

    private fun parseImageHeader(bytes: ByteArray): Triple<String, Int, Int>? {
        // PNG: 89 50 4E 47 0D 0A 1A 0A, IHDR width@16, height@20
        if (bytes.size >= 24 &&
            u8(bytes, 0) == 0x89 && u8(bytes, 1) == 0x50 && u8(bytes, 2) == 0x4E && u8(bytes, 3) == 0x47
        ) {
            val w = u32BE(bytes, 16)
            val h = u32BE(bytes, 20)
            return if (w > 0 && h > 0) Triple("image/png", w, h) else null
        }

        // WebP: RIFF....WEBP
        if (bytes.size >= 30 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            val chunk = "${bytes[12].toInt().toChar()}${bytes[13].toInt().toChar()}${bytes[14].toInt().toChar()}${bytes[15].toInt().toChar()}"
            return when (chunk) {
                "VP8X" -> {
                    val w = u24LE(bytes, 24) + 1
                    val h = u24LE(bytes, 27) + 1
                    Triple("image/webp", w, h)
                }
                "VP8 " -> {
                    val w = u16LE(bytes, 26) and 0x3FFF
                    val h = u16LE(bytes, 28) and 0x3FFF
                    Triple("image/webp", w, h)
                }
                "VP8L" -> {
                    val b0 = u8(bytes, 21)
                    val b1 = u8(bytes, 22)
                    val b2 = u8(bytes, 23)
                    val b3 = u8(bytes, 24)
                    val w = (b0 or ((b1 and 0x3F) shl 8)) + 1
                    val h = (((b1 and 0xC0) shr 6) or (b2 shl 2) or ((b3 and 0x0F) shl 10)) + 1
                    Triple("image/webp", w, h)
                }
                else -> null
            }
        }

        // JPEG: FF D8 ... SOF0/SOF1/SOF2
        if (bytes.size >= 4 && u8(bytes, 0) == 0xFF && u8(bytes, 1) == 0xD8) {
            var pos = 2
            while (pos + 9 < bytes.size) {
                if (u8(bytes, pos) != 0xFF) {
                    pos++
                    continue
                }
                while (pos < bytes.size && u8(bytes, pos) == 0xFF) pos++
                if (pos >= bytes.size) break
                val marker = u8(bytes, pos)
                pos++
                if (marker == 0xD9 || marker == 0xDA) break
                if (pos + 2 > bytes.size) break
                val segLen = u16BE(bytes, pos)
                if (marker in listOf(0xC0, 0xC1, 0xC2, 0xC3) && pos + 7 < bytes.size) {
                    val h = u16BE(bytes, pos + 3)
                    val w = u16BE(bytes, pos + 5)
                    return if (w > 0 && h > 0) Triple("image/jpeg", w, h) else null
                }
                if (segLen < 2) break
                pos += segLen
            }
        }
        return null
    }
}
