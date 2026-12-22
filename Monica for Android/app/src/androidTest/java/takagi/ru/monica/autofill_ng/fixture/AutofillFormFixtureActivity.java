package takagi.ru.monica.autofill_ng.fixture;

import android.app.Activity;
import android.app.Dialog;
import android.os.Bundle;
import android.os.ResultReceiver;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewStructure;
import android.view.WindowManager;
import android.view.autofill.AutofillManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A separate app process, using only Android APIs. The instrumentation APK does
 * not package the target app's Kotlin runtime. No production data or network is used.
 */
public class AutofillFormFixtureActivity extends Activity {
    public static final String USERNAME = "employee-1042";
    public static final String PASSWORD = "Audit-password-42!";
    public static final String ORIGIN = "https://autofill.example.test";
    public static final String EXTRA_FORM_DISAPPEARED = "fixture.formDisappeared";
    private static final int PASSWORD_TYPE = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
    private final Map<String, EditText> fields = new LinkedHashMap<>();
    private LinearLayout layout;
    private TextView status;
    private WebView webView;
    private boolean webVisualReady;
    private boolean initialEditorShown;
    private boolean identityRegionCorrect;

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && !initialEditorShown && getIntent().getBooleanExtra("focusLoginEditor", false)) {
            EditText editor = fields.get("user");
            if (editor != null && editor.requestFocus()) {
                initialEditorShown = true;
                editor.post(() -> getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .showSoftInput(editor, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));
            }
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (getIntent().getBooleanExtra("retainedRecoveryFixture", false) && getActionBar() != null) {
            getActionBar().hide();
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        String scenario = getIntent().getStringExtra("scenario");
        // Every scenario owns its geometry; the landscape return case must not
        // leave later WebView/keyboard fixtures in a shorter inherited viewport.
        setRequestedOrientation("landscape_return".equals(scenario)
                ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        render(scenario == null ? "standard" : scenario);
    }

    private void render(String scenario) {
        fields.clear();
        layout = new LinearLayout(this) {
            @Override public void onProvideAutofillStructure(ViewStructure structure, int flags) {
                super.onProvideAutofillStructure(structure, flags);
                if (scenario.equals("computed") || scenario.equals("incomplete_html")) structure.setWebDomain(ORIGIN);
            }
        };
        // Preserve this domain-bearing parent in the structure Android sends to the service.
        if (scenario.equals("computed") || scenario.equals("incomplete_html")) layout.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24,36,24,24);
        layout.setFocusableInTouchMode(true);
        status = new TextView(this);
        status.setContentDescription("fixture-status");
        TextView title = new TextView(this);
        title.setContentDescription("fixture-instance-" + getIntent().getStringExtra("fixtureInstance"));
        title.setText("Autofill fixture: " + scenario);
        title.setTextSize(20);
        layout.addView(title);
        layout.addView(status);
        setContentView(layout);
        switch (scenario) {
            case "blocked_email": {
                int emailType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
                field("user", "Email", emailType, View.AUTOFILL_HINT_EMAIL_ADDRESS);
                EditText original = fields.get("user");
                button("Leave field", () -> layout.requestFocus());
                button("Change form", () -> {
                    layout.requestFocus();
                    if (!fields.containsKey("prefix")) {
                        field("prefix", "Username", InputType.TYPE_CLASS_TEXT, View.AUTOFILL_HINT_USERNAME);
                        EditText prefix = fields.get("prefix");
                        layout.removeView(prefix);
                        layout.addView(prefix, layout.indexOfChild(original));
                        field("other", "Email", emailType, View.AUTOFILL_HINT_EMAIL_ADDRESS);
                    }
                });
                button("Request original", () -> {
                    original.requestFocus();
                    getSystemService(AutofillManager.class).requestAutofill(original);
                });
                break;
            }
            case "identity_name":
                field("identityName", "", InputType.TYPE_CLASS_TEXT, View.AUTOFILL_HINT_NAME); break;
            case "identity_zip":
                field("identityZip", "", InputType.TYPE_CLASS_TEXT, View.AUTOFILL_HINT_POSTAL_CODE); break;
            case "identity_dynamic":
                field("identityCountry", "", InputType.TYPE_CLASS_TEXT, "addressCountry");
                button("Next identity step", () -> {
                    if (fields.containsKey("identityCity")) return;
                    android.widget.Spinner region = new android.widget.Spinner(this) {
                        @Override public int getAutofillType() { return View.AUTOFILL_TYPE_LIST; }
                        @Override public void onProvideAutofillStructure(ViewStructure structure, int flags) {
                            super.onProvideAutofillStructure(structure, flags);
                            structure.setAutofillOptions(new String[]{"Choose region", "440000", "450000"});
                        }
                        @Override public android.view.autofill.AutofillValue getAutofillValue() {
                            return android.view.autofill.AutofillValue.forList(getSelectedItemPosition());
                        }
                        @Override public void autofill(android.view.autofill.AutofillValue value) {
                            if (value.isList()) setSelection(value.getListValue());
                        }
                    };
                    region.setAutofillHints("addressRegion");
                    region.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);
                    region.setAdapter(new android.widget.ArrayAdapter<String>(this, android.R.layout.simple_spinner_item,
                        new String[]{"Choose region", "440000", "450000"}));
                    region.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                        public void onItemSelected(android.widget.AdapterView<?> p, View v, int position, long id) {
                            identityRegionCorrect = position == 1; updateStatus();
                        }
                        public void onNothingSelected(android.widget.AdapterView<?> p) {}
                    });
                    layout.addView(region);
                    field("identityCity", "", InputType.TYPE_CLASS_TEXT, "addressLocality");
                    updateStatus();
                }); break;
            case "identity_web": addWebForm(scenario); break;
            case "signup": case "change":
                field("user", "Username", InputType.TYPE_CLASS_TEXT, View.AUTOFILL_HINT_USERNAME);
                if (scenario.equals("change")) field("password", "Current password", PASSWORD_TYPE, View.AUTOFILL_HINT_PASSWORD);
                field("new", "New password", PASSWORD_TYPE, "newPassword");
                field("confirmation", "Confirm password", PASSWORD_TYPE, "newPassword");
                button("Submit fixture", () -> { getSystemService(AutofillManager.class).commit(); finish(); });
                break;
            case "incomplete_html":
            case "computed":
                field("user", "", InputType.TYPE_CLASS_TEXT, null, "username");
                field("password", "", InputType.TYPE_CLASS_TEXT, null, "current-password");
                if (scenario.equals("incomplete_html")) field("other", "", InputType.TYPE_CLASS_TEXT, null, "search");
                break;
            case "wallet_address":
                field("street","Street Address",InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS,View.AUTOFILL_HINT_POSTAL_ADDRESS);
                field("city","City",InputType.TYPE_CLASS_TEXT,"addressLocality");
                field("region","Region",InputType.TYPE_CLASS_TEXT,"addressRegion");
                field("country","Country",InputType.TYPE_CLASS_TEXT,"addressCountry");
                field("zip","Postal Code",InputType.TYPE_CLASS_TEXT,View.AUTOFILL_HINT_POSTAL_CODE);
                break;
            case "wallet_card":
                field("card","Card number",InputType.TYPE_CLASS_NUMBER,View.AUTOFILL_HINT_CREDIT_CARD_NUMBER);
                field("cvv","CVV",InputType.TYPE_CLASS_NUMBER,View.AUTOFILL_HINT_CREDIT_CARD_SECURITY_CODE);
                break;
            case "wallet_document":
                field("document","Passport number",InputType.TYPE_CLASS_TEXT,"identityNumber");
                field("person","Full Name",InputType.TYPE_CLASS_TEXT,View.AUTOFILL_HINT_NAME);
                break;
            case "web_save_login": case "web_save_signup":
                addWebForm(scenario);
                button("Submit web fixture", () -> webView.evaluateJavascript("document.getElementById('credentials').requestSubmit()", null));
                break;
            case "web_save_signup_hidden":
                addWebForm(scenario);
                button("Submit web fixture", () -> {
                    // Embedded browser screens can replace their WebView without
                    // a DOM submit, Activity finish, or AutofillManager.commit().
                    webView.setVisibility(View.GONE);
                    status.setText("web=HIDDEN");
                    reportFormDisappeared();
                });
                break;
            case "web": case "web_dynamic": case "web_forms": case "web_paired": case "web_paired_inline":
                addWebForm(scenario); break;
            case "unlabelled":
                field("user","",InputType.TYPE_CLASS_TEXT,null);
                button("Request autofill", () -> {
                    EditText input = fields.get("user");
                    input.requestFocus();
                    getSystemService(AutofillManager.class).requestAutofill(input);
                });
                break;
            case "username": case "step":
                field("user","学号",InputType.TYPE_CLASS_TEXT,null);
                if (scenario.equals("step")) button("Next step", () -> render("password"));
                break;
            case "password":
                field("password","密码",PASSWORD_TYPE,null);
                button("Submit fixture", () -> { getSystemService(AutofillManager.class).commit(); finish(); });
                break;
            case "otp":
                field("user","工号",InputType.TYPE_CLASS_TEXT,null);
                field("otp","手机验证码",InputType.TYPE_CLASS_NUMBER,null);
                break;
            case "search": field("other","搜索工号",InputType.TYPE_CLASS_TEXT,null); break;
            default:
                boolean standard = scenario.equals("standard") || scenario.equals("requested_login") || scenario.equals("inline") || scenario.equals("long");
                field("user",standard ? "Username" : "工号",InputType.TYPE_CLASS_TEXT,
                        standard ? View.AUTOFILL_HINT_USERNAME : null);
                field("password",standard ? "Password" : "密码",
                        scenario.equals("plain_chinese") ? InputType.TYPE_CLASS_TEXT : PASSWORD_TYPE,
                        standard ? View.AUTOFILL_HINT_PASSWORD : null);
                if (scenario.equals("long")) {
                    for (int index = 0; index < 300; index++) {
                        TextView unrelated = new TextView(this);
                        unrelated.setText("Synthetic static field " + index);
                        unrelated.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);
                        layout.addView(unrelated, new LinearLayout.LayoutParams(-1, 1));
                    }
                }
                if (scenario.equals("requested_login")) button("Request login suggestions", () -> {
                    EditText input = fields.get("user");
                    input.requestFocus();
                    getSystemService(AutofillManager.class).requestAutofill(input);
                });
                if (scenario.equals("mixed")) {
                    webView = new WebView(this);
                    webView.loadDataWithBaseURL("https://help.example.test","<p>Help only</p>","text/html","UTF-8",null);
                    layout.addView(webView,new LinearLayout.LayoutParams(-1,160));
                }
                if (scenario.equals("dialog")) button("Open login dialog", () -> {
                    Dialog dialog = new Dialog(this);
                    EditText input = new EditText(this);
                    input.setHint("Password");
                    input.setInputType(PASSWORD_TYPE);
                    input.setAutofillHints(View.AUTOFILL_HINT_PASSWORD);
                    input.setShowSoftInputOnFocus(false);
                    input.addTextChangedListener(watcher(() -> status.setText("dialog=" + state(input.getText().toString(),PASSWORD))));
                    dialog.setContentView(input);
                    dialog.show();
                    input.requestFocus();
                });
        }
        updateStatus();
        layout.requestFocus();
    }

    private void button(String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(view -> action.run());
        layout.addView(button);
    }

    private void field(String key, String label, int type, String autofillHint) {
        field(key, label, type, autofillHint, null);
    }

    private void field(String key, String label, int type, String autofillHint, String computedHint) {
        EditText field = new EditText(this) {
            @Override public void onProvideAutofillStructure(ViewStructure structure, int flags) {
                super.onProvideAutofillStructure(structure, flags);
                if (computedHint != null) {
                    ViewStructure.HtmlInfo.Builder html = structure.newHtmlInfoBuilder("input");
                    if ("incomplete_html".equals(getIntent().getStringExtra("scenario"))) {
                        html.addAttribute(null, "ignored").addAttribute("autocomplete", null);
                        structure.setAutofillHints(new String[] { null, "" });
                    }
                    if ("search".equals(computedHint)) html.addAttribute("type", "search");
                    structure.setHtmlInfo(html.addAttribute("computed-autofill-hints", computedHint).build());
                }
            }
        };
        field.setId(View.generateViewId());
        // Neutral marker: it cannot help the production role classifier.
        field.setContentDescription("fixture-field-" + fields.size());
        field.setHint(label);
        field.setInputType(type);
        field.setSingleLine();
        field.setMinHeight(120);
        field.setShowSoftInputOnFocus(true);
        if (autofillHint != null) field.setAutofillHints(autofillHint);
        if (getIntent().getBooleanExtra("accessibilityOnly",false)) field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        fields.put(key,field);
        field.addTextChangedListener(watcher(this::updateStatus));
        layout.addView(field,new LinearLayout.LayoutParams(-1,-2));
    }

    private TextWatcher watcher(Runnable action) {
        return new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable value) { action.run(); }
        };
    }

    private static String state(String value, String expected) {
        if (value == null) return "ABSENT";
        if (value.isEmpty()) return "EMPTY";
        return value.equals(expected) ? "OK" : "BAD";
    }

    private String value(String key) { return fields.containsKey(key) ? fields.get(key).getText().toString() : null; }

    private void updateStatus() {
        if (fields.containsKey("identityName")) { status.setText("identity-name=" + state(value("identityName"), "Test Person")); return; }
        if (fields.containsKey("identityZip")) { status.setText("identity-zip=" + state(value("identityZip"), "518000")); return; }
        if (fields.containsKey("identityCountry")) {
            status.setText("identity-country=" + state(value("identityCountry"), "CN") + " region=" + identityRegionCorrect
                + " city=" + state(value("identityCity"), "深圳")); return;
        }
        if (fields.containsKey("street")) {
            status.setText("street=" + state(value("street"), "123 Main Street, Shanghai, Shanghai, 200000, CN")
                + " city=" + state(value("city"), "Shanghai") + " region=" + state(value("region"), "Shanghai")
                + " country=" + state(value("country"), "CN") + " zip=" + state(value("zip"), "200000")); return;
        }
        if (fields.containsKey("card")) {
            status.setText("card=" + state(value("card"), "4242424242424242") + " cvv=" + state(value("cvv"), "123")); return;
        }
        if (fields.containsKey("document")) {
            status.setText("document=" + state(value("document"), "P-12345") + " person=" + state(value("person"), "Test Person")); return;
        }
        status.setText("user=" + state(value("user"),getIntent().getStringExtra("expectedUsername") == null ? USERNAME : getIntent().getStringExtra("expectedUsername")) + " password=" + state(value("password"),getIntent().getStringExtra("expectedPassword") == null ? PASSWORD : getIntent().getStringExtra("expectedPassword"))
                + " otp=" + state(value("otp"),"unused") + " other=" + state(value("other"),"unused")
                + (fields.containsKey("new") ? " new=" + (value("new").isEmpty() ? "EMPTY" :
                    value("new").length() >= 12 && value("new").equals(value("confirmation")) && !value("new").equals(PASSWORD) ? "MATCH" : "BAD")
                    + " confirmation=" + (value("confirmation").isEmpty() ? "EMPTY" : "SET") : ""));
    }

    private void reportFormDisappeared() {
        ResultReceiver observer = getIntent().getParcelableExtra(EXTRA_FORM_DISAPPEARED);
        if (observer != null) observer.send(RESULT_OK, null);
    }

    public class WebReporter {
        @JavascriptInterface public void reportIdentity(String name, String region, String city) {
            runOnUiThread(() -> status.setText("identity-name=" + state(name,"Test Person")
                + " region=" + state(region,"440000") + " city=" + state(city,"深圳")
                + (webVisualReady ? " web=READY" : " web=LOADING")));
        }
        @JavascriptInterface public void reportSave(boolean ready, boolean submitted) {
            runOnUiThread(() -> status.setText("saveReady=" + ready + " submitted=" + submitted + (webVisualReady ? " web=READY" : " web=LOADING")));
            if (ready && submitted) reportFormDisappeared();
        }
        @JavascriptInterface public void report(String user,String password) {
            runOnUiThread(() -> status.setText("user=" + state(user,USERNAME) + " password=" + state(password,PASSWORD) + (webVisualReady ? " web=READY" : " web=LOADING")));
        }
        @JavascriptInterface public void reportForms(String user,String password,String newsletter) {
            runOnUiThread(() -> status.setText("user=" + state(user,USERNAME) + " password=" + state(password,PASSWORD)
                    + " newsletter=" + state(newsletter,"unused") + (webVisualReady ? " web=READY" : " web=LOADING")));
        }
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    private void addWebForm(String scenario) {
        webView = new WebView(this);
        webVisualReady = false;
        webView.getSettings().setJavaScriptEnabled(true);
        if (getIntent().getBooleanExtra("accessibilityOnly",false)) webView.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        webView.addJavascriptInterface(new WebReporter(),"Fixture");
        String asset = scenario.equals("identity_web") ? "identity-autofill-fixture.html" : scenario.startsWith("web_save_") ? "autofill-save-fixture.html" :
                scenario.startsWith("web_paired") ? "autofill-paired-fixture.html" :
                scenario.equals("web_forms") ? "autofill-forms-fixture.html" : "autofill-fixture.html";
        try (InputStream input = getAssets().open(asset); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer,0,count);
            String html = new String(output.toByteArray(),StandardCharsets.UTF_8).replace("__DYNAMIC__",Boolean.toString(scenario.equals("web_dynamic")));
            if (scenario.startsWith("web_save_")) {
                boolean signup = scenario.startsWith("web_save_signup");
                html = html.replace("__TITLE__", signup ? "Create account" : "Sign in")
                        .replace("__PASSWORD_HINT__", signup ? "new-password" : "current-password")
                        .replace("__PASSWORD_LABEL__", signup ? "New password" : "Password")
                        .replace("__CONFIRMATION__", signup ? "<input id='confirmation' type='password' autocomplete='new-password' placeholder='Confirm password' aria-label='Confirm password'>" : "");
            }
            String origin = getIntent().getStringExtra("webOrigin");
            // Older WebViews omit the autofill origin for loadDataWithBaseURL. Navigate the
            // ordinary login fixture to its HTTPS address and serve it entirely from this APK.
            boolean localNavigation = origin == null;
            String pageUrl = ORIGIN + "/login";
            byte[] page = html.getBytes(StandardCharsets.UTF_8);
            webView.setWebViewClient(new android.webkit.WebViewClient() {
                @Override public android.webkit.WebResourceResponse shouldInterceptRequest(
                        WebView view, android.webkit.WebResourceRequest request) {
                    if (!localNavigation) return super.shouldInterceptRequest(view, request);
                    boolean isPage = request.isForMainFrame() && pageUrl.equals(request.getUrl().toString());
                    return new android.webkit.WebResourceResponse("text/html", "UTF-8",
                            new java.io.ByteArrayInputStream(isPage ? page : new byte[0]));
                }
                @Override public void onPageFinished(WebView view, String url) {
                    view.postVisualStateCallback(0, new WebView.VisualStateCallback() {
                        @Override public void onComplete(long requestId) {
                            webVisualReady = true;
                            view.evaluateJavascript("report()", null);
                        }
                    });
                }
            });
            if (localNavigation) webView.loadUrl(pageUrl);
            else webView.loadDataWithBaseURL(origin == null ? ORIGIN : origin,html,"text/html","UTF-8",null);
        } catch (Exception error) { throw new IllegalStateException("Cannot load test form",error); }
        layout.addView(webView,new LinearLayout.LayoutParams(-1,750));
    }

    @Override public void onDestroy() {
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
