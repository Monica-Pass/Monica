package design.monica.details.codesheet

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Immutable
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

enum class CodeUnavailableReason {
    UNSUPPORTED_CHARACTERS,
    TOO_WIDE_FOR_SCREEN,
    ENCODE_FAILED,
}

@Immutable
sealed interface CodeRenderResult {
    val format: CodeFormat

    @Immutable
    data class Ready(
        override val format: CodeFormat,
        val bitmap: Bitmap,
        val moduleSizePx: Int,
    ) : CodeRenderResult

    @Immutable
    data class Unavailable(
        override val format: CodeFormat,
        val reason: CodeUnavailableReason,
    ) : CodeRenderResult
}

/**
 * Exact Code 128 eligibility rule from production `FieldBarcodeSupport.kt`:
 * 1..80 printable ASCII characters (0x20..0x7E).
 */
fun canEncodeAsCode128(value: String): Boolean =
    value.isNotEmpty() && value.length <= 80 && value.all { it.code in 0x20..0x7E }

/**
 * Encodes a real ZXing matrix into an exact integer-pixel monochrome [Bitmap].
 *
 * - QR: UTF-8, error correction M, margin 4 modules. Scaled by an exact integer pixel
 *   multiplier so modules never suffer fractional-pixel subsampling.
 * - Code 128: 1..80 printable ASCII, margin 20. Rejects with [CodeUnavailableReason.TOO_WIDE_FOR_SCREEN]
 *   whenever the minimal ZXing matrix exceeds [availableWidthPx], never truncating or squeezing bars.
 */
fun encodePreviewCode(
    value: String,
    format: CodeFormat,
    availableWidthPx: Int,
    qrTargetPx: Int,
    barcodeHeightPx: Int,
): CodeRenderResult {
    if (value.isEmpty() || availableWidthPx <= 0) {
        return CodeRenderResult.Unavailable(format, CodeUnavailableReason.ENCODE_FAILED)
    }
    return when (format) {
        CodeFormat.QR_CODE -> encodeQrCode(value = value, targetSquarePx = qrTargetPx.coerceAtMost(availableWidthPx))
        CodeFormat.CODE_128 -> encodeCode128(
            value = value,
            availableWidthPx = availableWidthPx,
            barcodeHeightPx = barcodeHeightPx,
        )
    }
}

private fun encodeQrCode(
    value: String,
    targetSquarePx: Int,
): CodeRenderResult {
    if (targetSquarePx <= 0) {
        return CodeRenderResult.Unavailable(CodeFormat.QR_CODE, CodeUnavailableReason.ENCODE_FAILED)
    }
    return runCatching {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 4,
        )
        // Request minimal 1x1 so ZXing returns the exact 1-px-per-module BitMatrix (including margin 4).
        val rawMatrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 1, 1, hints)
        if (rawMatrix.width > targetSquarePx || rawMatrix.height > targetSquarePx) {
            return CodeRenderResult.Unavailable(
                format = CodeFormat.QR_CODE,
                reason = CodeUnavailableReason.TOO_WIDE_FOR_SCREEN,
            )
        }
        val modulePx = (targetSquarePx / maxOf(rawMatrix.width, rawMatrix.height)).coerceAtLeast(1)
        val bitmap = rawMatrix.toIntegerScaledSquareBitmap(modulePx)
        CodeRenderResult.Ready(
            format = CodeFormat.QR_CODE,
            bitmap = bitmap,
            moduleSizePx = modulePx,
        )
    }.getOrElse {
        CodeRenderResult.Unavailable(CodeFormat.QR_CODE, CodeUnavailableReason.ENCODE_FAILED)
    }
}

private fun encodeCode128(
    value: String,
    availableWidthPx: Int,
    barcodeHeightPx: Int,
): CodeRenderResult {
    if (!canEncodeAsCode128(value)) {
        return CodeRenderResult.Unavailable(
            format = CodeFormat.CODE_128,
            reason = CodeUnavailableReason.UNSUPPORTED_CHARACTERS,
        )
    }
    if (barcodeHeightPx <= 0) {
        return CodeRenderResult.Unavailable(CodeFormat.CODE_128, CodeUnavailableReason.ENCODE_FAILED)
    }
    return runCatching {
        val hints = mapOf(EncodeHintType.MARGIN to 20)
        // Compute minimal module count first so we also know the exact integer bar multiple.
        val minimalMatrix = MultiFormatWriter().encode(value, BarcodeFormat.CODE_128, 1, 1, hints)
        val minimalWidth = minimalMatrix.width
        if (minimalWidth > availableWidthPx) {
            return CodeRenderResult.Unavailable(
                format = CodeFormat.CODE_128,
                reason = CodeUnavailableReason.TOO_WIDE_FOR_SCREEN,
            )
        }
        val matrix = MultiFormatWriter().encode(
            value,
            BarcodeFormat.CODE_128,
            availableWidthPx,
            barcodeHeightPx,
            hints,
        )
        if (matrix.width > availableWidthPx) {
            return CodeRenderResult.Unavailable(
                format = CodeFormat.CODE_128,
                reason = CodeUnavailableReason.TOO_WIDE_FOR_SCREEN,
            )
        }
        val modulePx = (availableWidthPx / minimalWidth).coerceAtLeast(1)
        val bitmap = matrix.toLinearBarcodeBitmap()
        CodeRenderResult.Ready(
            format = CodeFormat.CODE_128,
            bitmap = bitmap,
            moduleSizePx = modulePx,
        )
    }.getOrElse {
        CodeRenderResult.Unavailable(CodeFormat.CODE_128, CodeUnavailableReason.ENCODE_FAILED)
    }
}

private fun BitMatrix.toIntegerScaledSquareBitmap(modulePx: Int): Bitmap {
    val srcW = width
    val srcH = height
    val outW = srcW * modulePx
    val outH = srcH * modulePx
    val pixels = IntArray(outW * outH)
    val rowTemplate = IntArray(outW)

    for (my in 0 until srcH) {
        var xOut = 0
        for (mx in 0 until srcW) {
            val color = if (get(mx, my)) AndroidColor.BLACK else AndroidColor.WHITE
            rowTemplate.fill(color, xOut, xOut + modulePx)
            xOut += modulePx
        }
        val startRow = my * modulePx
        for (dy in 0 until modulePx) {
            System.arraycopy(rowTemplate, 0, pixels, (startRow + dy) * outW, outW)
        }
    }
    return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, outW, 0, 0, outW, outH)
    }
}

private fun BitMatrix.toLinearBarcodeBitmap(): Bitmap {
    val w = width
    val h = height
    val row = IntArray(w) { x -> if (get(x, 0)) AndroidColor.BLACK else AndroidColor.WHITE }
    val pixels = IntArray(w * h)
    for (y in 0 until h) {
        System.arraycopy(row, 0, pixels, y * w, w)
    }
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, w, 0, 0, w, h)
    }
}
