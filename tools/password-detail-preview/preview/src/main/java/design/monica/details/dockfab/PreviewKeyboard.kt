package design.monica.details.dockfab

import android.inputmethodservice.InputMethodService
import android.graphics.Color
import android.view.View
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout

/** Local device-test fixture; activated temporarily and restored after verification. */
class PreviewKeyboard : InputMethodService() {
    override fun onEvaluateInputViewShown() = true
    override fun onEvaluateFullscreenMode() = false
    override fun onCreateInputView(): View {
        val density = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(45, 48, 53))
            setPadding(8, 12, 8, 12)
            minimumHeight = (260 * density).toInt()
            for (keys in listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")) {
                addView(LinearLayout(this@PreviewKeyboard).apply {
                    gravity = Gravity.CENTER
                    for (key in keys) addView(Button(this@PreviewKeyboard).apply {
                        text = key.toString()
                        setOnClickListener { currentInputConnection?.commitText(key.toString(), 1) }
                    }, LinearLayout.LayoutParams(0, (60 * density).toInt(), 1f))
                })
            }
            addView(Button(this@PreviewKeyboard).apply {
                text = getString(design.monica.details.R.string.df_search)
                setOnClickListener { requestHideSelf(0) }
            }, LinearLayout.LayoutParams(-1, (60 * density).toInt()))
        }
    }
}
