package takagi.ru.monica.passkey

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PasskeyClientDataBuilderTest {

    @Test fun delegatedOriginWithoutClientDataHashBuildsIdenticalStructureForAuthAndCreate() {
        val challenge = "dGVzdC1jaGFsbGVuZ2UtMTIzNDU2"
        val origin = "https://example.com"
        val pkg = "com.example.client"

        val auth = PasskeyClientDataBuilder.build(
            type = "webauthn.get",
            challenge = challenge,
            origin = origin,
            callingPackageName = pkg,
            hasDelegatedOrigin = true,
            suppliedClientDataHash = null,
        )
        val create = PasskeyClientDataBuilder.build(
            type = "webauthn.create",
            challenge = challenge,
            origin = origin,
            callingPackageName = pkg,
            hasDelegatedOrigin = true,
            suppliedClientDataHash = null,
        )

        assertFalse(auth.hasAndroidPackageName)
        assertFalse(create.hasAndroidPackageName)
        assertFalse("Slashes must not be escaped in serialized origin", auth.clientDataJson.contains("\\/"))
        assertFalse("Slashes must not be escaped in serialized origin", create.clientDataJson.contains("\\/"))

        val authJson = JSONObject(auth.clientDataJson)
        val createJson = JSONObject(create.clientDataJson)

        assertEquals("webauthn.get", authJson.getString("type"))
        assertEquals("webauthn.create", createJson.getString("type"))
        assertEquals(challenge, authJson.getString("challenge"))
        assertEquals(challenge, createJson.getString("challenge"))
        assertEquals(origin, authJson.getString("origin"))
        assertEquals(origin, createJson.getString("origin"))
        assertFalse(authJson.has("androidPackageName"))
        assertFalse(createJson.has("androidPackageName"))
        assertEquals(false, authJson.getBoolean("crossOrigin"))
        assertEquals(false, createJson.getBoolean("crossOrigin"))
        assertEquals(authJson.keys().asSequence().toSet(), createJson.keys().asSequence().toSet())

        val sha256 = MessageDigest.getInstance("SHA-256")
        assertArrayEquals(sha256.digest(auth.clientDataJsonBytes), auth.clientDataHash)
        assertArrayEquals(sha256.digest(create.clientDataJsonBytes), create.clientDataHash)
    }

    @Test fun delegatedOriginWithSuppliedClientDataHashOmitsAndroidPackageNameAndUsesSuppliedHash() {
        val supplied = ByteArray(32) { (it + 7).toByte() }
        val auth = PasskeyClientDataBuilder.build(
            type = "webauthn.get",
            challenge = "AQIDBAUGBwgJCgsMDQ4PEA",
            origin = "https://example.com",
            callingPackageName = "com.example.client",
            hasDelegatedOrigin = true,
            suppliedClientDataHash = supplied,
        )
        val create = PasskeyClientDataBuilder.build(
            type = "webauthn.create",
            challenge = "AQIDBAUGBwgJCgsMDQ4PEA",
            origin = "https://example.com",
            callingPackageName = "com.example.client",
            hasDelegatedOrigin = true,
            suppliedClientDataHash = supplied,
        )

        assertFalse(auth.hasAndroidPackageName)
        assertFalse(create.hasAndroidPackageName)
        assertFalse(JSONObject(auth.clientDataJson).has("androidPackageName"))
        assertFalse(JSONObject(create.clientDataJson).has("androidPackageName"))
        assertFalse(JSONObject(auth.clientDataJson).has("crossOrigin"))
        assertFalse(JSONObject(create.clientDataJson).has("crossOrigin"))
        assertArrayEquals(supplied, auth.clientDataHash)
        assertArrayEquals(supplied, create.clientDataHash)
    }

    @Test fun nativeAppOriginWithoutSuppliedHashIncludesAndroidPackageNameAndCrossOrigin() {
        val origin = "android:apk-key-hash:abc123"
        val pkg = "com.example.nativeapp"
        val auth = PasskeyClientDataBuilder.build(
            type = "webauthn.get",
            challenge = "AQIDBAUGBwgJCgsMDQ4PEA",
            origin = origin,
            callingPackageName = pkg,
            hasDelegatedOrigin = false,
            suppliedClientDataHash = null,
        )
        val create = PasskeyClientDataBuilder.build(
            type = "webauthn.create",
            challenge = "AQIDBAUGBwgJCgsMDQ4PEA",
            origin = origin,
            callingPackageName = pkg,
            hasDelegatedOrigin = false,
            suppliedClientDataHash = null,
        )

        assertTrue(auth.hasAndroidPackageName)
        assertTrue(create.hasAndroidPackageName)
        assertEquals(pkg, JSONObject(auth.clientDataJson).getString("androidPackageName"))
        assertEquals(pkg, JSONObject(create.clientDataJson).getString("androidPackageName"))
        assertEquals(false, JSONObject(auth.clientDataJson).getBoolean("crossOrigin"))
        assertEquals(false, JSONObject(create.clientDataJson).getBoolean("crossOrigin"))
    }

    @Test fun nativeAppOriginWithSuppliedHashOmitsAndroidPackageNameAndPreservesSuppliedHash() {
        val supplied = ByteArray(32) { (0xA0 + it).toByte() }
        val auth = PasskeyClientDataBuilder.build(
            type = "webauthn.get",
            challenge = "AQIDBAUGBwgJCgsMDQ4PEA",
            origin = "android:apk-key-hash:abc123",
            callingPackageName = "com.example.nativeapp",
            hasDelegatedOrigin = false,
            suppliedClientDataHash = supplied,
        )
        val create = PasskeyClientDataBuilder.build(
            type = "webauthn.create",
            challenge = "AQIDBAUGBwgJCgsMDQ4PEA",
            origin = "android:apk-key-hash:abc123",
            callingPackageName = "com.example.nativeapp",
            hasDelegatedOrigin = false,
            suppliedClientDataHash = supplied,
        )
        assertFalse(auth.hasAndroidPackageName)
        assertFalse(create.hasAndroidPackageName)
        assertFalse(JSONObject(auth.clientDataJson).has("androidPackageName"))
        assertFalse(JSONObject(create.clientDataJson).has("androidPackageName"))
        assertFalse(JSONObject(auth.clientDataJson).has("crossOrigin"))
        assertFalse(JSONObject(create.clientDataJson).has("crossOrigin"))
        assertArrayEquals(supplied, auth.clientDataHash)
        assertArrayEquals(supplied, create.clientDataHash)
    }

    @Test fun delegatedOriginWithCallerSuppliedWebAuthnClientDataHashMatchesThirdPartyClientContract() {
        val challenge = "dGVzdC1jaGFsbGVuZ2UtMTIzNDU2Nzg5MA"
        val callerClientData = """{"type":"webauthn.get","challenge":"$challenge","origin":"https://example.com","crossOrigin":false}"""
        val suppliedHash = MessageDigest.getInstance("SHA-256").digest(callerClientData.toByteArray(Charsets.UTF_8))

        val auth = PasskeyClientDataBuilder.build(
            type = "webauthn.get",
            challenge = challenge,
            origin = "https://example.com",
            callingPackageName = "com.example.client",
            hasDelegatedOrigin = true,
            suppliedClientDataHash = suppliedHash,
        )
        val parsed = JSONObject(auth.clientDataJson)
        assertEquals("webauthn.get", parsed.getString("type"))
        assertEquals(challenge, parsed.getString("challenge"))
        assertEquals("https://example.com", parsed.getString("origin"))
        assertTrue(parsed.keys().asSequence().all { it in setOf("type", "challenge", "origin", "crossOrigin", "androidPackageName") })
        assertArrayEquals(suppliedHash, auth.clientDataHash)
    }
}
