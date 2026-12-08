package takagi.ru.monica.autofill_ng

import android.app.Application
import android.app.assist.AssistStructure
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewStructure
import android.view.autofill.AutofillManager
import android.widget.EditText
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.util.ReflectionHelpers
import takagi.ru.monica.data.ItemType
import takagi.ru.monica.data.SecureItem
import takagi.ru.monica.security.SecurityManager
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = Application::class)
class IdentityAutofillEnhancementTest {
    private val app = RuntimeEnvironment.getApplication()
    @Before fun prepare() { shadowOf(app).grantPermissions(app.packageName + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") }
    @After fun cleanup() { IdentityAutofillContinuation.clear() }

    private fun node(hint: String? = null, focused: Boolean = false, html: Map<String,String>? = null,
        tag: String = "input", children: Array<AssistStructure.ViewNode>? = null): AssistStructure.ViewNode {
        val node = ReflectionHelpers.newInstance(AssistStructure.ViewNode::class.java)
        fun set(name: String, value: Any?) = ReflectionHelpers.setField(node, name, value)
        set("mAutofillId", EditText(app).autofillId)
        set("mAutofillType", if (children == null) View.AUTOFILL_TYPE_TEXT else View.AUTOFILL_TYPE_NONE)
        set("mInputType", if (children == null) android.text.InputType.TYPE_CLASS_TEXT else 0)
        set("mClassName", if (children == null) "android.widget.EditText" else "android.widget.LinearLayout")
        if (hint != null) set("mAutofillHints", arrayOf(hint))
        if (focused) set("mFlags", ReflectionHelpers.getStaticField<Int>(AssistStructure.ViewNode::class.java,"FLAGS_FOCUSED"))
        if (children != null) set("mChildren",children)
        if (html != null) set("mHtmlInfo",object: ViewStructure.HtmlInfo() {
            override fun getTag() = tag
            override fun getAttributes() = html.map { android.util.Pair(it.key,it.value) }.toMutableList()
        })
        return node
    }
    private fun structure(root: AssistStructure.ViewNode): AssistStructure = AssistStructure().also {
        ReflectionHelpers.setField(it,"mActivityComponent",ComponentName("identity.test","identity.test.Form"))
        val window = ReflectionHelpers.newInstance(AssistStructure.WindowNode::class.java)
        ReflectionHelpers.setField(window,"mRoot",root)
        ReflectionHelpers.setField(window,"mTitle","identity.test/Form")
        ReflectionHelpers.setField(it,"mWindowNodes", arrayListOf(window))
    }
    private fun admitted(root: AssistStructure.ViewNode, enabled: Boolean): Boolean {
        val scopedRoot = if (root.htmlInfo != null) node(children=arrayOf(root)).also {
            ReflectionHelpers.setField(it,"mClassName","android.webkit.WebView")
            ReflectionHelpers.setField(it,"mWebDomain","identity.example.test")
            ReflectionHelpers.setField(it,"mWebScheme","https")
        } else root
        val parsed = EnhancedAutofillStructureParserV2().parse(structure(scopedRoot))
        val service = MonicaAutofillServiceNg()
        val result = service.javaClass.getDeclaredMethod("evaluateStructuredConfidence", List::class.java, Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(service, parsed.items, enabled)
        return ReflectionHelpers.getField(result,"highConfidence")
    }

    @Test fun explicitNativeAndHtmlSingleIdentityFieldsRequireOptIn() {
        for (hint in listOf("personName", "postalCode", "postalAddress")) {
            val field = node(hint = hint, focused = true)
            assertFalse(hint, admitted(field,false))
            assertTrue(hint, admitted(field,true))
        }
        for (hint in listOf("name", "given-name", "postal-code", "address-level1", "country")) {
            val field = node(focused=true,html=mapOf("autocomplete" to hint))
            assertFalse(hint,admitted(field,false))
            assertTrue(hint,admitted(field,true))
        }
    }
    @Test fun unfocusedUnknownAndHeuristicFieldsDoNotGainTheException() {
        assertFalse(admitted(node(hint="personName"),true))
        assertFalse(admitted(node(focused=true,html=mapOf("name" to "full_name")),true))
        assertFalse(admitted(node(focused=true,html=mapOf("autocomplete" to "unknown")),true))
        assertFalse(admitted(node(focused=true,html=mapOf("autocomplete" to "off")),true))
    }
    @Test fun cardExceptionStillWorksWithEnhancementOff() {
        assertTrue(admitted(node(focused=true,html=mapOf("autocomplete" to "cc-number")),false))
    }
    @Test fun chineseNamesCodesAndAmbiguousOptionsUseRealTypedValues() {
        val field = node()
        ReflectionHelpers.setField(field,"mAutofillType",View.AUTOFILL_TYPE_LIST)
        ReflectionHelpers.setField(field,"mAutofillOptions",arrayOf<CharSequence>("请选择","440000","450000"))
        assertNull(AutofillTypedValues.resolve(field,"address-level1","广东",false,"CN"))
        assertEquals(1,AutofillTypedValues.resolve(field,"address-level1","广东",true,"CN")!!.listValue)
        assertNull(AutofillTypedValues.resolve(field,"address-level1","广东",true,"US"))
        assertEquals(0,AutofillTypedValues.optionIndex("address-level1","CN-45",listOf("广西壮族自治区"),true,"CN"))
        assertEquals(0,AutofillTypedValues.optionIndex("address-level2","深圳",listOf("440300"),true,"CN"))
        assertEquals(0,AutofillTypedValues.optionIndex("address-level2","北京市",listOf("北京"),true,"CN"))
        assertNull(AutofillTypedValues.optionIndex("address-level1","广东",listOf("广东省","440000"),true,"CN"))
        assertNull(AutofillTypedValues.optionIndex("address-level2","新城市",listOf("未知市"),true,"CN"))
        assertNull(AutofillTypedValues.optionIndex("address-level1","44",listOf("440000"),true))
        assertNull(AutofillTypedValues.optionIndex("address-level3","深圳",listOf("440300"),true,"CN"))
    }

    private fun args(vararg nodes: AssistStructure.ViewNode) = AutofillPickerActivityV2.Args(
        applicationId="identity.test",webDomain="identity.example.test",webScheme="https",isWebView=true,
        autofillIds=ArrayList(nodes.map { it.autofillId!! }),autofillHints=ArrayList(nodes.map { "country" }))
    private fun intent(root: AssistStructure.ViewNode) = Intent().putExtra(AutofillManager.EXTRA_ASSIST_STRUCTURE,structure(root))
    private fun item() = SecureItem(id=8,itemType=ItemType.BILLING_ADDRESS,title="Synthetic",itemData="{}")

    @Test fun dynamicFormRetainsFilledAnchorButDoesNotReuseItsTargetIds() {
        val country=node(focused=true,html=mapOf("autocomplete" to "shipping country"))
        val province=node(focused=true,html=mapOf("autocomplete" to "shipping address-level1"))
        val first=node(html=mapOf("id" to "delivery"),tag="form",children=arrayOf(country))
        val next=node(html=mapOf("id" to "delivery"),tag="form",children=arrayOf(country,province))
        val a=IdentityAutofillContinuation.scope(intent(first),args(country))!!
        // Android excludes the already populated country from the new fill targets.
        val b=IdentityAutofillContinuation.scope(intent(next),args(province))!!
        val selected=item();val state=IdentityAutofillContinuation.remember(a,selected)!!
        assertTrue(IdentityAutofillContinuation.matches(state,b,selected))
        assertFalse(IdentityAutofillContinuation.matches(state,a,selected))
        assertFalse(IdentityAutofillContinuation.matches(Bundle(),b,selected))
        assertFalse(IdentityAutofillContinuation.matches(state,b.copy(target="other-origin"),selected))
        assertFalse(IdentityAutofillContinuation.matches(state,b.copy(form="billing"),selected))
        assertFalse(IdentityAutofillContinuation.matches(state,b.copy(fields=setOf(province.autofillId!!)),selected))
        assertFalse(IdentityAutofillContinuation.matches(state,b,selected.copy(bitwardenVaultId=1)))
        assertTrue(IdentityAutofillContinuation.matches(state,b,selected.copy(updatedAt=java.util.Date(1))))
        assertFalse(IdentityAutofillContinuation.matches(state,b,selected.copy(itemData="{\"changed\":true}")))
        assertFalse(IdentityAutofillContinuation.matches(state,b,selected.copy(isDeleted=true)))
    }
    @Test fun unknownFormsAndMixedSectionsDoNotOfferContinuation() {
        val field=node(html=mapOf("autocomplete" to "shipping country"))
        assertNull(IdentityAutofillContinuation.scope(intent(field),args(field)))
        val other=node(html=mapOf("autocomplete" to "billing country"))
        val root=node(html=mapOf("id" to "delivery"),tag="form",children=arrayOf(field,other))
        assertNull(IdentityAutofillContinuation.scope(intent(root),args(field,other)))
    }
    @Test fun timeoutRevocationAndClearDiscardMetadata() {
        val a=IdentityAutofillContinuation.Scope("origin","form",setOf(EditText(app).autofillId))
        val b=a.copy(fields=a.fields+EditText(app).autofillId)
        val selected=item()
        var state=IdentityAutofillContinuation.remember(a,selected)!!
        ShadowSystemClock.advanceBy(Duration.ofSeconds(91))
        assertFalse(IdentityAutofillContinuation.matches(state,b,selected))
        assertNull(IdentityAutofillContinuation.clientState(state))
        state=IdentityAutofillContinuation.remember(a,selected)!!
        SecurityManager.clearRuntimeUnlockCache()
        assertFalse(IdentityAutofillContinuation.matches(state,b,selected))
        state=IdentityAutofillContinuation.remember(a,selected)!!
        IdentityAutofillContinuation.clear()
        assertFalse(IdentityAutofillContinuation.matches(state,b,selected))
    }
}
