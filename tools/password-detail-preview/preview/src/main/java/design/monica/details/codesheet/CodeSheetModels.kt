package design.monica.details.codesheet

import android.animation.ValueAnimator
import androidx.compose.runtime.Immutable

/**
 * Supported display formats matching production `FieldBarcodeFormat`.
 */
enum class CodeFormat(
    val key: String,
    val labelZh: String,
    val saveActionZh: String,
) {
    QR_CODE(
        key = "qr",
        labelZh = "二维码",
        saveActionZh = "保存二维码",
    ),
    CODE_128(
        key = "barcode",
        labelZh = "条形码",
        saveActionZh = "保存条形码",
    ),
    ;

    companion object {
        fun fromKey(raw: String?): CodeFormat = when (raw?.trim()?.lowercase()) {
            "barcode", "code128", "code_128", "linear" -> CODE_128
            else -> QR_CODE
        }
    }
}

/**
 * Preview scenarios covering normal ASCII, long wrapping title, Unicode (unsupported by Code 128),
 * and <=80-char wide ASCII (exceeds narrow-screen Code 128 horizontal pixel budget).
 */
enum class CodeSheetScenario(
    val key: String,
    val chipLabelZh: String,
) {
    NORMAL("normal", "常规 ASCII"),
    LONG_TITLE("long-title", "长标题"),
    UNICODE("unicode", "中文内容"),
    WIDE("wide", "超宽条码"),
    ;

    companion object {
        fun fromKey(raw: String?): CodeSheetScenario = when (raw?.trim()?.lowercase()) {
            "long-title", "long_title", "longtitle", "long" -> LONG_TITLE
            "unicode", "cjk", "zh" -> UNICODE
            "wide", "wide-ascii", "wide_ascii" -> WIDE
            else -> NORMAL
        }
    }
}

@Immutable
data class CodeSheetFixture(
    val scenario: CodeSheetScenario,
    val title: String,
    val fieldLabel: String,
    val value: String,
)

/**
 * Synthetic, secret-free preview fixtures.
 */
object CodeSheetFixtures {
    fun forScenario(scenario: CodeSheetScenario): CodeSheetFixture = when (scenario) {
        CodeSheetScenario.NORMAL -> CodeSheetFixture(
            scenario = scenario,
            title = "门禁与会员码",
            fieldLabel = "内容",
            value = "MONICA-DEMO-2026",
        )

        CodeSheetScenario.LONG_TITLE -> CodeSheetFixture(
            scenario = scenario,
            title = "研发中心园区门禁通行证与跨楼层访客核验备用二维码凭证示例标题",
            fieldLabel = "链接",
            value = "https://monica.demo/pass/2026",
        )

        CodeSheetScenario.UNICODE -> CodeSheetFixture(
            scenario = scenario,
            title = "访客通行凭证",
            fieldLabel = "内容",
            value = "莫妮卡合成演示码-2026-访客通道",
        )

        CodeSheetScenario.WIDE -> CodeSheetFixture(
            scenario = scenario,
            title = "长编号条码校验",
            fieldLabel = "内容",
            // Exactly 80 printable ASCII characters (0x20..0x7E) without consecutive digit pairs,
            // producing 935 Code 128 modules (including quiet zone) so narrow screens cleanly report
            // horizontal pixel insufficiency without faking or truncating the barcode.
            value = "MONICA-BARCODE-WIDTH-CHECK-ALPHA-BRAVO-CHARLIE-DELTA-ECHO-FOXTROT-GOLF-HOTEL-XYZ",
        )
    }
}

@Immutable
data class CodeSheetPreviewOptions(
    val initialFormat: CodeFormat = CodeFormat.QR_CODE,
    val scenario: CodeSheetScenario = CodeSheetScenario.NORMAL,
    val autoOpen: Boolean = true,
    val reduceMotion: Boolean = false,
) {
    fun isMotionEnabled(): Boolean = !reduceMotion && ValueAnimator.areAnimatorsEnabled()
}

enum class CodeSheetDismissReason(val labelZh: String) {
    CLOSE_BUTTON("关闭按钮"),
    BACK_OR_OUTSIDE("返回或点击外部"),
    SWIPE_DOWN("下滑关闭"),
    HOST_DISPOSED("宿主卸载"),
}

object CodeSheetTestTags {
    const val SHEET = "code_sheet"
    const val SCROLL = "code_sheet_scroll"
    const val QR = "code_sheet_qr"
    const val BARCODE = "code_sheet_barcode"
    const val IMAGE = "code_sheet_image"
    const val SAVE = "code_sheet_save"
    const val VALUE = "code_sheet_value"
    const val REOPEN = "code_sheet_reopen"
    const val RESULT = "code_sheet_result"

    const val CLOSE = "code_sheet_close"
    const val MENU = "code_sheet_menu"
    const val REVEAL = "code_sheet_reveal"
    const val COPY = "code_sheet_copy"
    const val ERROR = "code_sheet_error"
    const val LOADING = "code_sheet_loading"
    const val HOST = "code_sheet_host"

    fun scenarioChip(key: String): String = "code_sheet_scenario_$key"
}
