package takagi.ru.monica.lansync

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = android.app.Application::class)
class DevicePasskeyCounterValidationTest {
    private fun payload(counter: String): JSONObject = ExactJson.objectValue("""{
        "credential_id":"synthetic", "rp_id":"example.test", "user_id":"dXNlcg",
        "public_key":"synthetic", "private_key_alias":"", "key_status":"reference",
        "public_key_algorithm":-7, "sign_count":$counter,
        "future":9007199254740993
    }""")

    @Test fun exactWireIntegersSurviveValidationAndNormalization() {
        for (counter in listOf("0", "1", "2147483648", "9007199254740993", "9223372036854775807")) {
            val original = payload(counter)
            val before = original.toString()
            DevicePasskeyShape.validateMetadata(original)
            val normalized = DeviceVaultShape.normalize(original, "Synthetic", "", "passkey")
            DevicePasskeyShape.verify(normalized)
            assertEquals(before, original.toString())
            assertEquals(counter, normalized.getJSONObject("payload").get("sign_count").toString())
            assertEquals("9007199254740993", normalized.getJSONObject("payload").get("future").toString())
        }
    }

    @Test fun malformedCountersFailWithoutChangingPayload() {
        for (counter in listOf("-1", "0.5", "1.0", "1e0", "9223372036854775808", "\"0\"", "true", "null", "{}", "[]")) {
            val original = payload(counter)
            val before = original.toString()
            val failure = assertThrows(LanSyncException::class.java) { DevicePasskeyShape.validateMetadata(original) }
            assertEquals("invalid_passkey_material", failure.code)
            assertEquals("passkey_sign_count_invalid", failure.operation)
            assertEquals(before, original.toString())
        }
    }

    @Test fun nativeIntegersAndAbsentCounterRemainSupported() {
        val value = payload("0")
        value.put("sign_count", 0)
        DevicePasskeyShape.validateMetadata(value)
        value.put("sign_count", Long.MAX_VALUE)
        DevicePasskeyShape.validateMetadata(value)
        value.remove("sign_count")
        DevicePasskeyShape.validateMetadata(value)
    }
}
