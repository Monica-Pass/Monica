package takagi.ru.monica.ime;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

/** Standalone test process uses only framework Java APIs; it has no target APK classloader. */
public class ImeClipboardFixtureActivity extends Activity {
    private ClipboardManager clipboard;
    private LinearLayout layout;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        windowSetup();
        clipboard = getSystemService(ClipboardManager.class);
        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        button("copy-one", () -> copy("Recent clipboard example", false));
        button("copy-two", () -> copy("Second example", false));
        button("copy-sensitive", () -> copy("synthetic-private-example", true));
        button("clear-clipboard", () -> clipboard.setPrimaryClip(ClipData.newPlainText("", "")));
        button("copy-multiple", () -> {
            ClipData clip = ClipData.newPlainText("Synthetic", "first");
            clip.addItem(new ClipData.Item("second"));
            clipboard.setPrimaryClip(clip);
        });
        String[] fields = {"first-field", "second-field", "password-field"};
        for (int index = 0; index < fields.length; index++) {
            EditText editor = new EditText(this);
            editor.setId(900 + index);
            editor.setContentDescription(fields[index]);
            editor.setHint(fields[index]);
            editor.setSingleLine();
            editor.setInputType(InputType.TYPE_CLASS_TEXT | (index == 2 ? InputType.TYPE_TEXT_VARIATION_PASSWORD : 0));
            layout.addView(editor);
        }
        setContentView(layout);
    }

    private void windowSetup() {
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    private void button(String name, Runnable action) {
        Button button = new Button(this);
        button.setText(name);
        button.setContentDescription(name);
        button.setOnClickListener(view -> action.run());
        layout.addView(button);
    }

    private void copy(String text, boolean sensitive) {
        ClipData clip = ClipData.newPlainText("Synthetic IME fixture", text);
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean("android.content.extra.IS_SENSITIVE", sensitive);
        clip.getDescription().setExtras(extras);
        clipboard.setPrimaryClip(clip);
    }
}
