package takagi.ru.monica.autofill_ng.fixture;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Test APK only. Loads the two requested public playgrounds; no real profile or submission. */
public class AutofillWebsiteFixtureActivity extends Activity {
    private WebView web;
    private TextView status;
    private String selector;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String url = getIntent().getStringExtra("url");
        if (url == null || !(url.startsWith("https://luke-chang.github.io/autofill-demo/") ||
                url.equals("https://www.ai-autofill.com/form-test") || (url.equals("https://autofill-audit.example.test/readonly") || url.equals("https://autofill-audit.example.test/mixed-card")))) { finish(); return; }
        selector = getIntent().getStringExtra("selector");
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        status = new TextView(this); status.setText("Loading audit page"); status.setContentDescription("audit-status");
        root.addView(status);
        Button focus = new Button(this); focus.setText("Focus audit target");
        focus.setOnClickListener(v -> focusTarget()); root.addView(focus);
        Button inspect = new Button(this); inspect.setText("Inspect audit fields");
        inspect.setOnClickListener(v -> inspect()); root.addView(inspect);
        web = new WebView(this); web.getSettings().setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView view, android.webkit.WebResourceRequest request) {
                if (!url.startsWith("https://autofill-audit.example.test/")) return super.shouldInterceptRequest(view,request);
                String html="<meta name='viewport' content='width=device-width,initial-scale=1'><form>"
                    +"<label>Card number<input id='number' autocomplete='cc-number'></label>"
                    +"<label>Name<input id='disabled' autocomplete='cc-name' disabled></label>"
                    +"<label>CVV<input id='readonly' autocomplete='cc-csc' readonly></label>"
                    +"<label>Year<input id='year' autocomplete='cc-exp-year'></label>"
                    +"<label>Month<input id='aria' autocomplete='cc-exp-month' aria-readonly='true'></label>"
                    +"<input type='hidden' autocomplete='cc-number' id='hidden'></form>";
                if (url.endsWith("/mixed-card")) html = "<meta name='viewport' content='width=device-width,initial-scale=1'><form>"
                    +"<label>Card number<input id='number' autocomplete='cc-number'></label>"
                    +"<label>Address<input id='address' autocomplete='address-line1'></label>"
                    +"<label>Name on card<input name='cardholder'></label>"
                    +"<label>Expiration month<input name='expiry_month'></label>"
                    +"<label>Expiration year<input name='expiry_year'></label>"
                    +"<label>CVV<input name='cvv'></label>"
                    +"<input id='disabled' autocomplete='cc-name' disabled>"
                    +"<input id='password' type='password' autocomplete='new-password'>"
                    +"<input id='hidden' type='hidden' autocomplete='cc-number'></form>";
                return new android.webkit.WebResourceResponse("text/html","UTF-8",new java.io.ByteArrayInputStream(html.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            }
            @Override public void onPageFinished(WebView view, String loaded) {
                status.setText("Audit page ready: " + loaded);
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1)); setContentView(root);
        web.loadUrl(url);
    }
    private void focusTarget() {
        status.setContentDescription("audit-status");
        web.requestFocus();
        String quoted=JSONObject.quote(selector);
        web.evaluateJavascript("(function(){var e=document.querySelector("+quoted+");if(!e)return null;var r=e.getBoundingClientRect();return r.y+r.height/2+window.scrollY})()", absoluteY -> {
            try { web.scrollTo(0,Math.max(0,(int)(Double.parseDouble(absoluteY)*web.getScale()-web.getHeight()/2.0))); }
            catch(Exception e) {status.setText("Audit target missing");return;}
            web.postVisualStateCallback(1,new WebView.VisualStateCallback() {
                @Override public void onComplete(long requestId) {
                    web.evaluateJavascript("(function(){var e=document.querySelector("+quoted+");if(!e)return null;var r=e.getBoundingClientRect();return [r.x+r.width/2,r.y+r.height/2,window.scrollY]})()", value -> {
                        try {
                            JSONArray point=new JSONArray(value);float scale=web.getScale();
                            float x=(float)point.getDouble(0)*scale,y=(float)(point.getDouble(1)+point.getDouble(2))*scale-web.getScrollY();
                            long now=SystemClock.uptimeMillis();
                            MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,x,y,0);
                            down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                            web.dispatchTouchEvent(down);down.recycle();
                            web.postDelayed(() -> {
                                MotionEvent up=MotionEvent.obtain(now,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x,y,0);
                                up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);web.dispatchTouchEvent(up);up.recycle();
                                web.evaluateJavascript("JSON.stringify({active:document.activeElement.id,tag:document.activeElement.tagName,scrollY:window.scrollY})", info ->
                                    {status.setText("Audit target focused");status.setContentDescription("audit-focus: "+info+" point="+value+" nativeY="+web.getScrollY()+" scale="+scale);});
                            },60);
                        } catch(Exception e) {status.setText("Audit target missing: "+value);}
                    });
                }
            });
        });
    }
    private void inspect() {
        web.evaluateJavascript("JSON.stringify(Array.from(document.querySelectorAll('input,select,textarea')).map(e=>({id:e.id,name:e.name,type:e.type,autocomplete:e.autocomplete,value:e.value,checked:e.checked,readOnly:e.readOnly,disabled:e.disabled,ariaReadonly:e.getAttribute('aria-readonly'),options:e.options?Array.from(e.options).map(o=>({value:o.value,text:o.text})):null})))",
            value -> { try {
                String decoded=new JSONArray("["+value+"]").getString(0);
                status.setText("Audit fields inspected"); status.setContentDescription("audit-result:"+decoded);
            } catch(Exception e) { status.setText("Audit inspect failed"); } });
    }
    @Override public void onDestroy() { if(web!=null) web.destroy(); super.onDestroy(); }
}
