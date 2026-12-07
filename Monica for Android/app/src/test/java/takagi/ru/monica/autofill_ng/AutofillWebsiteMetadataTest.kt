package takagi.ru.monica.autofill_ng

import android.app.Application
import android.app.assist.AssistStructure
import android.content.ComponentName
import android.text.InputType
import android.util.Pair
import android.view.View
import android.view.ViewStructure
import android.widget.EditText
import org.junit.Assert.*
import org.junit.Test
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import takagi.ru.monica.autofill_ng.EnhancedAutofillStructureParserV2.FieldHint

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = Application::class)
class AutofillWebsiteMetadataTest {
    private val parser = EnhancedAutofillStructureParserV2()

    @Before fun installSignaturePermission() {
        val app = RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(app.packageName + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
    }

    private fun node(hint: String? = null, inputType: Int = InputType.TYPE_CLASS_TEXT,
                     focused: Boolean = false, hints: Array<String>? = null,
                     html: Map<String, String>? = null, children: Array<AssistStructure.ViewNode>? = null,
                     domain: String? = null, htmlTag: String = "input"): AssistStructure.ViewNode {
        val node = ReflectionHelpers.newInstance(AssistStructure.ViewNode::class.java)
        fun set(name: String, value: Any?) = ReflectionHelpers.setField(node, name, value)
        set("mAutofillId", EditText(RuntimeEnvironment.getApplication()).autofillId)
        set("mAutofillType", View.AUTOFILL_TYPE_TEXT)
        set("mInputType", if (children != null) 0 else inputType)
        set("mClassName", if (domain != null) "android.webkit.WebView" else if (children != null) "android.widget.LinearLayout" else "android.widget.EditText")
        if (hint != null) {
            val text = Class.forName("android.app.assist.AssistStructure\$ViewNodeText").getDeclaredConstructor()
                .apply { isAccessible = true }.newInstance()
            ReflectionHelpers.setField(text,"mHint",hint)
            set("mText", text)
        }
        if (focused) set("mFlags", ReflectionHelpers.getStaticField<Int>(AssistStructure.ViewNode::class.java,"FLAGS_FOCUSED"))
        if (hints != null) set("mAutofillHints",hints)
        if (children != null) set("mChildren",children)
        if (domain != null) { set("mWebDomain",domain); set("mWebScheme","https") }
        if (html != null) set("mHtmlInfo",object: ViewStructure.HtmlInfo() {
            override fun getTag() = htmlTag
            override fun getAttributes(): MutableList<Pair<String,String>> = html.map { Pair(it.key,it.value) }.toMutableList()
        })
        return node
    }

    private fun structure(vararg roots: AssistStructure.ViewNode): AssistStructure {
        val structure = AssistStructure()
        ReflectionHelpers.setField(structure,"mActivityComponent",ComponentName("audit.enterprise","audit.enterprise.Login"))
        val windows = roots.map { root ->
            ReflectionHelpers.newInstance(AssistStructure.WindowNode::class.java).also {
                ReflectionHelpers.setField(it,"mRoot",root)
                ReflectionHelpers.setField(it,"mTitle","audit.enterprise/Login")
            }
        }
        ReflectionHelpers.setField(structure,"mWindowNodes",ArrayList(windows))
        return structure
    }

    private fun parse(vararg roots: AssistStructure.ViewNode) = parser.parse(structure(*roots))

    /** Public field metadata from the requested sites, captured 2026-12-06. */
    @Test fun explicitWebsiteFieldsKeepTheirRoleWhenAlone() {
        val pages = org.json.JSONArray(javaClass.getResource("/autofill-audit-334/website-fields.json")!!.readText())
        val expected = mapOf("given-name" to FieldHint.PERSON_FIRST_NAME, "family-name" to FieldHint.PERSON_LAST_NAME,
            "name" to FieldHint.PERSON_NAME, "email" to FieldHint.EMAIL_ADDRESS, "tel" to FieldHint.PHONE_NUMBER,
            "username" to FieldHint.USERNAME, "new-password" to FieldHint.NEW_PASSWORD,
            "address-line1" to FieldHint.POSTAL_ADDRESS, "address-line2" to FieldHint.POSTAL_ADDRESS,
            "street-address" to FieldHint.POSTAL_ADDRESS, "address-level1" to FieldHint.ADDRESS_REGION,
            "address-level2" to FieldHint.ADDRESS_CITY, "country" to FieldHint.ADDRESS_COUNTRY,
            "country-name" to FieldHint.ADDRESS_COUNTRY, "postal-code" to FieldHint.POSTAL_CODE,
            "organization" to FieldHint.COMPANY_NAME, "cc-number" to FieldHint.CREDIT_CARD_NUMBER,
            "cc-name" to FieldHint.CREDIT_CARD_HOLDER_NAME, "cc-exp" to FieldHint.CREDIT_CARD_EXPIRATION_DATE,
            "cc-exp-month" to FieldHint.CREDIT_CARD_EXPIRATION_MONTH, "cc-exp-year" to FieldHint.CREDIT_CARD_EXPIRATION_YEAR,
            "cc-csc" to FieldHint.CREDIT_CARD_SECURITY_CODE)
        val failures = mutableListOf<String>(); var checked = 0
        for (i in 0 until pages.length()) {
            val page=pages.getJSONObject(i); val fields=page.getJSONArray("fields")
            for (j in 0 until fields.length()) {
                val field=fields.getJSONObject(j)
                val autocomplete=field.optString("autocomplete", "")
                val role=expected[autocomplete.split(" ").last()] ?: continue
                val attrs=mutableMapOf<String,String>()
                for (key in listOf("id","name","type","autocomplete","placeholder")) {
                    if (!field.isNull(key)) attrs[key]=field.getString(key)
                }
                if (!field.isNull("aria")) attrs["aria-label"]=field.getString("aria")
                val input=node(html=attrs, htmlTag=field.getString("tag").lowercase(), focused=true)
                val actual=parse(node(domain=java.net.URI(page.getString("url")).host,children=arrayOf(input))).items
                    .firstOrNull { it.id == input.autofillId }?.hint
                checked++
                if(actual!=role) failures += "${page.getString("url")} #${field.optString("id")} $autocomplete expected=$role actual=$actual"
            }
        }
        println("Website metadata single-field cases=$checked")
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun unrelatedSingleFieldsMustNotBecomeCredentialsOrPayment() {
        val labels=listOf("Search", "Coupon code", "Order number", "Tracking number", "Security answer", "Annual income", "Age", "Notes", "Website", "Birthday", "Appointment date")
        val failures=labels.mapNotNull { label ->
            val input=node(hint=label,focused=true,html=mapOf("name" to label.lowercase().replace(' ','_'),"type" to "text"))
            val actual=parse(node(domain="example.test",children=arrayOf(input))).items
            if(actual.isEmpty()) null else "$label -> ${actual.map { it.hint }}"
        }
        assertTrue(failures.joinToString("\n"),failures.isEmpty())
    }
    @Test fun disabledAndReadonlyFieldsAreNeverWritableTargets() {
        val failures=mutableListOf<String>()
        for(token in listOf("username","current-password","cc-number","postal-code")) {
            for(attribute in listOf("disabled","readonly")) {
                val input=node(html=mapOf("autocomplete" to token, attribute to ""),focused=true)
                if(parse(node(domain="example.test",children=arrayOf(input))).items.any { it.id==input.autofillId })
                    failures += "$token $attribute was admitted"
                assertNull("Final value must also reject $attribute", AutofillTypedValues.resolve(input, token, "synthetic"))
            }
        }
        assertTrue(failures.joinToString("\n"),failures.isEmpty())
    }

    @Test fun htmlBooleanAndAriaDisabledSemanticsDoNotOverblockEnabledControls() {
        for(attribute in listOf("disabled","readonly")) {
            val input=node(html=mapOf(attribute to "false", "autocomplete" to "cc-number"),focused=true)
            assertTrue(parse(node(domain="example.test",children=arrayOf(input))).items.isEmpty())
        }
        for(attribute in listOf("aria-disabled","aria-readonly")) {
            val enabled=node(html=mapOf(attribute to "false", "autocomplete" to "cc-number"),focused=true)
            assertEquals(FieldHint.CREDIT_CARD_NUMBER,parse(node(domain="example.test",children=arrayOf(enabled))).items.single().hint)
            assertNotNull(AutofillTypedValues.resolve(enabled,"cc-number","4242424242424242"))
            val disabled=node(html=mapOf(attribute to "true", "autocomplete" to "cc-number"),focused=true)
            assertTrue(parse(node(domain="example.test",children=arrayOf(disabled))).items.isEmpty())
        }
    }

    @Test fun focusedCardInMixedCheckoutExcludesAddressAndRegistrationFields() {
        for(focused in listOf("cc-number", "cc-csc")) {
            val tokens=listOf("name", "address-line1", "username", "new-password",
                "cc-name", "cc-number", "cc-exp-month", "cc-exp-year", "cc-csc", "billing postal-code")
            val inputs=tokens.map { node(html=mapOf("autocomplete" to it),focused=it==focused) }
            val form=node(html=mapOf("id" to "mixed-checkout"),htmlTag="form",children=inputs.toTypedArray())
            val result=parse(node(domain="www.ai-autofill.com",children=arrayOf(form)))
            val expected=tokens.zip(inputs).filter { it.first.startsWith("cc-") }.map { it.second.autofillId }.toSet()
            assertEquals("Focused $focused must only request the card section",expected,result.items.map{it.id}.toSet())
        }
    }


    @Test fun partiallyAnnotatedCardKeepsRecognizedCompanionFields() {
        val number = node(html = mapOf("autocomplete" to "cc-number"), focused = true)
        val companions = listOf("cardholder", "expiry_month", "expiry_year", "cvv")
            .map { node(html = mapOf("name" to it)) }
        val address = node(html = mapOf("autocomplete" to "address-line1"))
        val form = node(html = mapOf("id" to "checkout"), htmlTag = "form",
            children = (listOf(number, address) + companions).toTypedArray())
        val result = parse(node(domain = "checkout.example.test", children = arrayOf(form)))
        assertEquals((listOf(number) + companions).map { it.autofillId }.toSet(), result.items.map { it.id }.toSet())
    }

    @Test fun identityUnderHiddenAncestorIsNotAnAutomaticTarget() {
        val name = node(hints = arrayOf("personName"), focused = true)
        val parent = node(children = arrayOf(name))
        ReflectionHelpers.setField(parent, "mFlags", View.GONE)
        val result = parse(parent)
        assertFalse(result.items.any { it.id == name.autofillId && it.isVisible })
        assertFalse(IdentityAutofillPolicy.acceptsSingle(true, result.items))
    }

    @Test fun explicitExclusionOfDescendantsIsRespected() {
        val name = node(hints = arrayOf("personName"), focused = true)
        val parent = node(children = arrayOf(name))
        ReflectionHelpers.setField(parent, "mImportantForAutofill", View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS)
        val result = parser.parse(structure(parent), respectAutofillOff = true)
        assertTrue(result.items.isEmpty())
        assertTrue(parser.parse(structure(parent), respectAutofillOff = false).items.any { it.id == name.autofillId })
        ReflectionHelpers.setField(parent, "mImportantForAutofill", View.IMPORTANT_FOR_AUTOFILL_YES_EXCLUDE_DESCENDANTS)
        assertTrue(parser.parse(structure(parent), respectAutofillOff = true).items.isEmpty())
    }


    @Test fun heuristicPhoneAliasDoesNotSplitAnExplicitIdentityForm() {
        val first = node(html = mapOf("autocomplete" to "given-name"))
        val phone = node(html = mapOf("autocomplete" to "tel"))
        val phoneAlias = node(html = mapOf("name" to "work_phone"))
        val address = node(html = mapOf("autocomplete" to "address-line1"), focused = true)
        val form = node(html = mapOf("id" to "mixed-profile"), htmlTag = "form",
            children = arrayOf(first, phone, phoneAlias, address))
        val result = parse(node(domain = "www.ai-autofill.com", children = arrayOf(form)))
        assertTrue(result.items.any { it.id == first.autofillId && it.hint == FieldHint.PERSON_FIRST_NAME })
        assertTrue(result.items.any { it.id == address.autofillId && it.hint == FieldHint.POSTAL_ADDRESS })
    }
}
