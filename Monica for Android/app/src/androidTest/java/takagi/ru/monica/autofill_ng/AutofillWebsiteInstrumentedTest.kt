package takagi.ru.monica.autofill_ng

import android.app.UiAutomation
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import takagi.ru.monica.R
import takagi.ru.monica.data.*
import takagi.ru.monica.data.model.*
import takagi.ru.monica.security.SecurityManager
import java.io.File

/** Live public sites in a separate Android WebView process, filled only by the real system picker. */
class AutofillWebsiteInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val ui get() = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    private fun nodes(): List<AccessibilityNodeInfo> {
        if (Build.VERSION.SDK_INT >= 33) ui.clearCache()
        val result=mutableListOf<AccessibilityNodeInfo>()
        fun visit(n: AccessibilityNodeInfo?) { if(n==null)return; result+=n; repeat(n.childCount){visit(n.getChild(it))} }
        ui.windows.forEach { visit(it.root) }; if(result.isEmpty())visit(ui.rootInActiveWindow)
        return result
    }
    private fun waitNode(timeout: Long=12000, predicate: (AccessibilityNodeInfo)->Boolean): AccessibilityNodeInfo {
        val end=SystemClock.elapsedRealtime()+timeout
        while(SystemClock.elapsedRealtime()<end) { nodes().firstOrNull(predicate)?.let{return it};SystemClock.sleep(100) }
        error("Missing audit UI: "+nodes().map { it.text ?: it.contentDescription }.filterNotNull().take(30))
    }
    private fun click(n: AccessibilityNodeInfo) {
        val label=n.text?.toString(); val description=n.contentDescription?.toString();val owner=n.packageName?.toString()
        val end=SystemClock.elapsedRealtime()+3000
        while(SystemClock.elapsedRealtime()<end) {
            val fresh=nodes().firstOrNull { it.packageName?.toString()==owner &&
                (if(label!=null) it.text?.toString()==label else it.contentDescription?.toString()==description) }
            val target=generateSequence(fresh){it.parent}.firstOrNull{it.isClickable&&it.isEnabled}
            if(target?.performAction(AccessibilityNodeInfo.ACTION_CLICK)==true)return
            SystemClock.sleep(50)
        }
        error("Audit action not clickable: $label / $description")
    }
    @Test fun requestedPublicFormsUseRealSystemAutofill() = runBlocking {
        val base=AutofillFlowInstrumentedTest();base.setUp()
        val db=PasswordDatabase.getDatabase(context);val security=SecurityManager(context)
        val preferences=AutofillPreferences(context);val old=preferences.isIdentityEnhancementEnabled.first()
        val ids=mutableListOf<Long>();val results=JSONArray()
        try {
            preferences.setIdentityEnhancementEnabled(true)
            suspend fun add(role: String,item: SecureItem) {
                val id=db.passwordEntryDao().insertPasswordEntry(PasswordEntry(title="Website audit",username="",password="",website=""));ids+=id
                val snapshot=EmbeddedWalletContent.create(item.copy(title=role))
                db.customFieldDao().insert(CustomField(entryId=id,title=EmbeddedWalletContent.fieldName(snapshot.kind),
                    value=security.encryptData(snapshot.encode()),isProtected=true))
            }
            add("Address",SecureItem(itemType=ItemType.BILLING_ADDRESS,title="Address",itemData=Json.encodeToString(BillingAddressData(
                fullName="Jane Quinn Doe",firstName="Jane",middleName="Quinn",lastName="Doe",company="Example Test Labs",
                streetAddress="123 Test Street",apartment="Suite 45",city="Mountain View",stateProvince="CA",postalCode="94043",country="US",email="audit@example.test",phone="+12025550142"))))
            add("Card",SecureItem(itemType=ItemType.BANK_CARD,title="Card",itemData=Json.encodeToString(BankCardData(
                security.encryptData("4242424242424242"),"Jane Quinn Doe","08","2030",security.encryptData("123")))))
            val pages=listOf("basic.html","basic_cc.html","autocomplete-us-separate-fields.html","autocomplete-all.html",
                "textarea_select.html","basic_cc_2.html","layout.html","layout_cc.html","two_forms.html",
                "multiple_sections/section_autocomplete.html","multiple_sections/section_heuristics.html","billing_shipping.html","ai","ai-address","readonly","mixed-card")
            val selected=InstrumentationRegistry.getArguments().getString("auditPages")?.split(",") ?: pages
            for(page in selected) {
                val card=page.contains("cc") || page=="ai" || page in setOf("readonly", "mixed-card")
                val url=if(page.startsWith("ai")) "https://www.ai-autofill.com/form-test" else if(page in setOf("readonly", "mixed-card")) "https://autofill-audit.example.test/$page" else "https://luke-chang.github.io/autofill-demo/$page"
                val result=JSONObject().put("case",page).put("url",url).put("role",if(card)"Card" else "Address")
                try {
                    val intent=Intent().setClassName(instrumentation.context.packageName,
                        "takagi.ru.monica.autofill_ng.fixture.AutofillWebsiteFixtureActivity")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra("url",url).putExtra("selector",when(page) {
                            "ai" -> "#tf-card-number"
                            "ai-address" -> "#tf-address1"
                            "readonly", "mixed-card" -> "#number"
                            "multiple_sections/section_autocomplete.html" -> "#street-address-a"
                            else -> "input:not([type=submit])"
                        })
                    context.startActivity(intent)
                    result.put("stage","load")
                    waitNode(30000){it.text?.toString()=="Audit page ready: $url"}
                    click(waitNode{it.text?.toString().equals("Inspect audit fields", ignoreCase=true)})
                    val before=JSONArray(waitNode{it.contentDescription?.startsWith("audit-result:")==true}.contentDescription.toString().removePrefix("audit-result:"))
                    result.put("before",before)
                    click(waitNode{it.text?.toString().equals("Focus audit target", ignoreCase=true)})
                    result.put("stage","suggestion")
                    val label=context.getString(R.string.autofill_manual_entry_title)
                    click(waitNode{it.text?.toString()==label || it.contentDescription?.toString()==label})
                    result.put("stage","picker")
                    val first=waitNode { it.packageName?.toString()==context.packageName &&
                        (it.isPassword || it.text?.toString()=="Website audit · ${if(card)"Card" else "Address"}") }
                    if(first.isPassword) {
                        check(first.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply {
                            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                                InstrumentationRegistry.getArguments().getString("syntheticMasterPassword") ?: "Monica-Autofill-Test-2026!")
                        }))
                        click(waitNode{it.text?.toString()==context.getString(R.string.confirm)})
                    }
                    click(waitNode{it.text?.toString()=="Website audit · ${if(card)"Card" else "Address"}"})
                    result.put("stage","values")
                    click(waitNode{it.text?.toString().equals("Inspect audit fields", ignoreCase=true)})
                    val data=waitNode{it.contentDescription?.startsWith("audit-result:")==true}.contentDescription.toString().removePrefix("audit-result:")
                    val fields=JSONArray(data);result.put("fields",fields)
                    // ARIA alone is advisory. Some WebViews omit it from AssistStructure; record this
                    // separately instead of claiming that it behaves like the native readonly attribute.
                    if(page=="readonly") result.put("ariaReadonlyFilled",fields.getJSONObject(4).optString("value").isNotBlank())
                    val filled=(0 until fields.length()).map{fields.getJSONObject(it)}.filter {
                        it.optString("value").isNotBlank() && it.optString("type") !in setOf("submit","button","reset","checkbox","radio","color","range") }
                    assertTrue("Expected meaningful fields filled on $page",filled.size>=2)
                    if(card) assertTrue("Card number absent on $page",filled.any { it.optString("value").replace(" ","")=="4242424242424242" })
                    else assertTrue("Address absent on $page",filled.any{it.optString("value").contains("123 Test Street")})
                    for(i in 0 until fields.length()) {
                        val f=fields.getJSONObject(i)
                        if(f.optString("type") in setOf("checkbox","radio")) assertEquals("Must preserve consent/preferences",before.getJSONObject(i).optBoolean("checked"),f.optBoolean("checked"))
                        if(f.optString("type")=="password") assertEquals("Must not fill a password from a wallet", before.getJSONObject(i).optString("value"), f.optString("value"))
                        val outside = when(page) {
                            "readonly" -> f.optString("id") in setOf("disabled", "readonly", "hidden")
                            "mixed-card" -> f.optString("id") in setOf("address", "disabled", "password", "hidden")
                            "ai-address" -> f.optString("autocomplete").startsWith("billing ") || f.optString("autocomplete").startsWith("cc-") || f.optString("type") in setOf("password", "hidden")
                            "two_forms.html" -> i >= 4
                            "layout_cc.html" -> i >= 5
                            "multiple_sections/section_heuristics.html" -> i >= 7
                            "multiple_sections/section_autocomplete.html" -> i !in 2..6
                            "billing_shipping.html" -> i >= 8
                            "ai" -> !f.optString("autocomplete").startsWith("cc-")
                            else -> false
                        }
                        if(outside) assertEquals("Must not fill another section on $page index=$i",before.getJSONObject(i).optString("value"),f.optString("value"))
                        val token = f.optString("autocomplete").substringAfterLast(' ').ifEmpty {
                            if (page == "mixed-card") mapOf("cardholder" to "cc-name", "expiry_month" to "cc-exp-month",
                                "expiry_year" to "cc-exp-year", "cvv" to "cc-csc")[f.optString("name")].orEmpty() else ""
                        }
                        if (!outside && !f.optBoolean("disabled") && !f.optBoolean("readOnly") &&
                            f.optString("ariaReadonly") != "true" && f.optString("type") != "hidden" &&
                            (token.startsWith("cc-") == card)) {
                            val expected=mapOf("name" to listOf("Jane Quinn Doe"), "given-name" to listOf("Jane"),
                                "additional-name" to listOf("Quinn"), "family-name" to listOf("Doe"),
                                "organization" to listOf("Example Test Labs"), "address-line1" to listOf("123 Test Street"),
                                "address-line2" to listOf("Suite 45"), "street-address" to listOf("123 Test Street", "123 Test Street\nSuite 45", "123 Test Street, Suite 45"),
                                "address-level2" to listOf("Mountain View"), "address-level1" to listOf("CA", "California"),
                                "postal-code" to listOf("94043"), "country" to listOf("US", "United States"),
                                "country-name" to listOf("United States", "United States of America"), "email" to listOf("audit@example.test"),
                                "tel" to listOf("+12025550142"), "cc-name" to listOf("Jane Quinn Doe"),
                                "cc-number" to listOf("4242424242424242"), "cc-csc" to listOf("123"),
                                "cc-exp-month" to listOf("8", "08"), "cc-exp-year" to listOf("30", "2030"),
                                "cc-exp" to listOf("08/30", "08/2030", "2030-08"))[token]
                            if (expected != null) {
                                val options = f.optJSONArray("options")
                                val available = options == null || (0 until options.length()).any { option ->
                                    options.getJSONObject(option).optString("value") in expected
                                }
                                if (available) assertTrue("Missing or wrong value on $page $token: ${f.optString("value")}", f.optString("value") in expected)
                                else assertEquals("Unavailable option must stay unchanged", before.getJSONObject(i).optString("value"), f.optString("value"))
                            }
                        }
                    }
                    result.put("passed",true)
                    ui.takeScreenshot()?.let { bitmap ->
                        val dir=File(context.filesDir,"website-audit-screens").apply{mkdirs()}
                        File(dir,page.replace('/','_')+".png").outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
                        bitmap.recycle()
                    }
                } catch(e:Throwable) { result.put("passed",false).put("error",e.toString()) }
                results.put(result)
                File(context.filesDir,"website-audit.json").writeText(results.toString(2))
                instrumentation.sendStatus(2,Bundle().apply {putString("stream","Website $page passed=${result.optBoolean("passed")}\n")})
            }
            val failures=(0 until results.length()).map{results.getJSONObject(it)}.filter{!it.optBoolean("passed")}
            assertTrue(failures.joinToString("\n"),failures.isEmpty())
        } finally {
            ids.forEach{db.passwordEntryDao().deletePasswordEntryById(it)}
            preferences.setIdentityEnhancementEnabled(old);base.tearDown()
        }
    }
}
