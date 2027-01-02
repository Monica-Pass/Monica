package takagi.ru.monica.passkey.hardware

import takagi.ru.monica.ui.base.enableMonicaEdgeToEdge
import android.app.PendingIntent
import android.content.*
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.credentials.*
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.provider.CallingAppInfo
import androidx.credentials.provider.PendingIntentHandler
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import kotlinx.coroutines.*
import org.json.JSONObject
import takagi.ru.monica.R
import takagi.ru.monica.data.AppSettings
import takagi.ru.monica.utils.SettingsManager
import takagi.ru.monica.data.ThemeMode
import takagi.ru.monica.passkey.PasskeyBrowserOrigin
import takagi.ru.monica.ui.theme.MonicaTheme
import takagi.ru.monica.ui.scale.ProvideMonicaInterfaceScale
import takagi.ru.monica.ui.components.LocalExpansionAnimationsEnabled
import takagi.ru.monica.utils.LocaleHelper
import takagi.ru.monica.utils.StartupLanguageCache
import takagi.ru.monica.utils.ScreenshotProtection
import takagi.ru.monica.utils.ScreenshotProtectionUtil

class HardwareSecurityKeyActivity : FragmentActivity() {
    private var state by mutableStateOf(HardwareKeyUiState())
    private var providerCaller: CallingAppInfo? = null
    private var transport: FidoTransport? = null
    private var job: Job? = null
    private var awaitingDevice: Int? = null
    private var epoch = 0
    private val permissionAction by lazy { "$packageName.hardware.USB_PERMISSION.${java.util.UUID.randomUUID()}" }
    private val usb by lazy { getSystemService(UsbManager::class.java) }
    private val nfc by lazy { NfcAdapter.getDefaultAdapter(this) }
    private val providerMode get() = intent.action == ACTION_CREATE || intent.action == ACTION_GET
    private var initialNfcTag: android.nfc.Tag? = null
    private var hardwareResumed = false
    private var initialConnectionPending = true
    private fun canUseHardware() = HardwarePasskeyPreferences.isEnabled(this) &&
        hardwareResumed && !isFinishing && !isDestroyed && (!providerMode || state.request != null)
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, data: Intent?) {
            if (data?.action == UsbManager.ACTION_USB_DEVICE_DETACHED) {
                val device = data.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                if (device?.deviceId == (transport as? UsbTransport)?.deviceId) disconnect()
                return
            }
            if (data?.action != permissionAction) return
            val device = data.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE) ?: return
            if (device.deviceId != awaitingDevice) return
            if (!HardwarePasskeyPreferences.isEnabled(this@HardwareSecurityKeyActivity)) { awaitingDevice = null; return }
            if (usb.hasPermission(device)) connectAwaitingUsb()
            else { awaitingDevice = null; state = state.copy(error = R.string.hardware_key_permission_denied) }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.setLocale(newBase, StartupLanguageCache.read(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableMonicaEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Protect the initial frame until the persisted preference is available.
        ScreenshotProtectionUtil.enableScreenshotProtection(this)
        state = HardwareKeyUiState(providerMode = providerMode, featureEnabled = HardwarePasskeyPreferences.isEnabled(this))
        lifecycleScope.launch {
            HardwarePasskeyPreferences.observe(this@HardwareSecurityKeyActivity).collect { enabled ->
                state = state.copy(featureEnabled = enabled)
                if (!enabled) {
                    nfc?.let { runCatching { it.disableReaderMode(this@HardwareSecurityKeyActivity) } }
                    disconnect()
                    if (providerMode) cancelAndFinish()
                } else if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) enableNfcReader()
            }
        }
        initialNfcTag = intent.getParcelableExtra(EXTRA_NFC_TAG)
        ContextCompat.registerReceiver(this, receiver, IntentFilter().apply {
            addAction(permissionAction); addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        if (providerMode) {
            if (!state.featureEnabled) { cancelAndFinish(); return }
            if (Build.VERSION.SDK_INT >= 34) loadProviderRequest()
            else { state = state.copy(requestError = R.string.hardware_key_android14) }
        }
        setContent {
            val settingsManager = remember { SettingsManager(this@HardwareSecurityKeyActivity) }
            val settings by settingsManager.settingsFlow.collectAsState(initial = AppSettings(screenshotProtectionEnabled = true))
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            ProvideMonicaInterfaceScale(
                scalePercent = settings.interfaceScalePercent,
                displayPercent = settings.interfaceScaleDisplayPercent,
                animationsEnabled = !settings.reduceAnimations,
            ) {
                CompositionLocalProvider(LocalExpansionAnimationsEnabled provides !settings.reduceAnimations) {
                    MonicaTheme(darkTheme = darkTheme, animateThemeChanges = !settings.reduceAnimations, oledPureBlackEnabled = settings.oledPureBlackEnabled,
                        colorScheme = settings.colorScheme,
                        customPrimaryColor = settings.customPrimaryColor, customSecondaryColor = settings.customSecondaryColor,
                        customTertiaryColor = settings.customTertiaryColor, customNeutralColor = settings.customNeutralColor,
                        customNeutralVariantColor = settings.customNeutralVariantColor) {
                        ScreenshotProtection(settings.screenshotProtectionEnabled)
                        BackHandler { cancelAndFinish() }
                        HardwareKeyScreen(state, ::cancelAndFinish, ::findUsb, ::disconnect,
                            onPin = { state = state.copy(pin = it.take(128)) },
                            onPinDialog = { show -> state = state.copy(pinDialog = show, currentPin = "", newPin = "", confirmPin = "", error = null) },
                            onPinFields = { current, new, confirm -> state = state.copy(currentPin = current.take(128), newPin = new.take(128), confirmPin = confirm.take(128)) },
                            onSavePin = ::savePin, onReadCredentials = ::readCredentials, onPerform = ::perform,
                            onChooseAssertion = { assertion -> if (Build.VERSION.SDK_INT >= 34) returnCredential(state.request!!.assertionResponse(assertion), false) })
                    }
                }
            }
        }
    }

    @RequiresApi(34)
    private fun loadProviderRequest() {
        state = state.copy(busy = true, requestError = null, unsupportedOption = null)
        job = lifecycleScope.launch {
            try {
                val create = intent.action == ACTION_CREATE
                val (raw, caller, hash) = if (create) {
                    val provider = PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent)
                        ?: throw HardwareRequestException(HardwareRequestFailure.MISSING_REQUEST)
                    val request = provider.callingRequest as? CreatePublicKeyCredentialRequest
                        ?: throw HardwareRequestException(HardwareRequestFailure.INVALID_REQUEST)
                    Triple(request.requestJson, provider.callingAppInfo, request.clientDataHash)
                } else {
                    val provider = PendingIntentHandler.retrieveProviderGetCredentialRequest(intent)
                        ?: throw HardwareRequestException(HardwareRequestFailure.MISSING_REQUEST)
                    val options = provider.credentialOptions.filterIsInstance<GetPublicKeyCredentialOption>()
                    val request = options.singleOrNull()
                        ?: throw HardwareRequestException(HardwareRequestFailure.AMBIGUOUS_REQUEST)
                    Triple(request.requestJson, provider.callingAppInfo, request.clientDataHash)
                }
                val request = withContext(Dispatchers.IO) {
                    require(raw.length <= 65535)
                    val json = JSONObject(raw)
                    val rp = if (create) json.getJSONObject("rp").optString("id") else json.optString("rpId")
                    val effectiveRp = rp.ifEmpty {
                        java.net.URI(PasskeyBrowserOrigin.read(this@HardwareSecurityKeyActivity, caller, allowUserTrusted = true) ?: error("Missing RP ID")).host
                    }
                    val canonicalRp = HardwareRequestOrigin.canonicalHost(effectiveRp)
                    val origin = HardwareRequestOrigin.resolve(this@HardwareSecurityKeyActivity, caller, canonicalRp, hash)
                    HardwareWebAuthn(json, canonicalRp, origin, hash, create)
                }
                if (!HardwarePasskeyPreferences.isEnabled(this@HardwareSecurityKeyActivity)) {
                    cancelAndFinish()
                    return@launch
                }
                providerCaller = caller
                state = state.copy(request = request, requestError = null, error = null, busy = false)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                Log.w(TAG, "provider request rejected: ${(e as? HardwareRequestException)?.failure ?: HardwareRequestFailure.INVALID_REQUEST}")
                state = state.copy(
                    requestError = requestError(e),
                    unsupportedOption = (e as? HardwareRequestException)?.unsupportedOption,
                    busy = false,
                )
                return@launch
            }
            // Start discovery only after validation, including when it finishes after onResume.
            job = null
            try {
                enableNfcReader()
                connectInitialProviderKey()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state = state.copy(error = errorString(e))
            }
        }
    }

    /** Every rejected request gets the message that matches the check that failed. */
    private fun requestError(e: Exception): Int = when ((e as? HardwareRequestException)?.failure) {
        HardwareRequestFailure.BROWSER_NOT_TRUSTED -> R.string.hardware_key_error_not_trusted
        HardwareRequestFailure.ORIGIN_MISMATCH -> R.string.hardware_key_error_origin
        HardwareRequestFailure.APP_NOT_ASSOCIATED -> R.string.hardware_key_error_app_link
        HardwareRequestFailure.UNSUPPORTED_OPTION -> R.string.hardware_key_error_unsupported
        else -> R.string.hardware_key_invalid_request
    }

    private fun findUsb() {
        if (!canUseHardware()) return
        if (state.busy) return
        val devices = UsbTransport.candidates(usb)
        if (devices.isEmpty()) { state = state.copy(error = R.string.hardware_key_no_usb); return }
        if (devices.size > 1) {
            // Do not choose a key silently when several are attached.
            state = state.copy(error = R.string.hardware_key_multiple_usb); return
        }
        val device = devices.single()
        if (usb.hasPermission(device)) connect { UsbTransport.connect(usb, device) }
        else {
            awaitingDevice = device.deviceId
            usb.requestPermission(device, PendingIntent.getBroadcast(this, device.deviceId,
                Intent(permissionAction).setPackage(packageName), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
    }

    private fun connect(open: suspend () -> FidoTransport) {
        if (!canUseHardware()) return
        if (state.busy) return
        disconnect()
        val startedEpoch = epoch
        state = state.copy(busy = true, status = null)
        job = lifecycleScope.launch {
            var opened: FidoTransport? = null
            try {
                val active = withContext(Dispatchers.IO) { open().also { opened = it } }
                if (epoch != startedEpoch || !canUseHardware()) { active.close(); return@launch }
                transport = active
                val info = withContext(Dispatchers.IO) { readInfo(active) }
                if (epoch == startedEpoch && transport === active) {
                    if (!canUseHardware()) { disconnect(); return@launch }
                    state = state.copy(info = info, transport = active.transportType.value, busy = false)
                }
            } catch (e: CancellationException) { opened?.close(); throw e }
            catch (e: Exception) {
                opened?.close()
                if (epoch == startedEpoch) { disconnect(); state = state.copy(error = errorString(e)) }
            } finally {
                if (epoch == startedEpoch && transport == null) state = state.copy(busy = false)
            }
        }
    }

    private suspend fun readInfo(active: FidoTransport): DeviceInfo = CTAP.parseGetInfoStructured(active.sendCtapCommand(byteArrayOf(4))).getOrThrow()

    private fun operation(run: suspend (FidoTransport, DeviceInfo, String) -> Unit) {
        if (!canUseHardware()) return
        if (state.busy) return
        val active = transport ?: return
        val info = state.info ?: return
        val pin = state.pin
        val startedEpoch = epoch
        state = state.copy(busy = true, error = null, status = null, pin = "", assertions = emptyList())
        job = lifecycleScope.launch {
            try { withContext(Dispatchers.IO) { run(active, info, pin) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (epoch == startedEpoch) {
                    state = state.copy(error = errorString(e))
                    if (!active.isConnected) { transport = null; state = state.copy(info = null, credentials = null) }
                }
            } finally { if (epoch == startedEpoch) state = state.copy(busy = false) }
        }
    }

    private fun savePin() {
        val new = state.newPin
        val current = if (state.info?.clientPinSet == true) state.currentPin else null
        if (new != state.confirmPin) return
        try { HardwarePin.validatePin(new, state.info?.minPinLength ?: 4) }
        catch (_: Exception) { state = state.copy(error = R.string.hardware_key_pin_invalid); return }
        state = state.copy(currentPin = "", newPin = "", confirmPin = "")
        operation { active, info, _ ->
            HardwarePin(active, HardwarePin.select(info)).agreement().use { it.setOrChange(new, current, info.minPinLength ?: 4) }
            val updated = readInfo(active)
            withContext(Dispatchers.Main) { if (transport === active && canUseHardware()) state = state.copy(info = updated, pinDialog = false, status = R.string.hardware_key_pin_saved, credentials = null) }
        }
    }

    private fun readCredentials() = operation { active, info, pin ->
        val snapshot = HardwareCredentials.read(active, info, pin)
        withContext(Dispatchers.Main) { if (transport === active && canUseHardware()) state = state.copy(credentials = snapshot) }
    }

    // Native callers already passed app association. Delegated grants can change while a key is connected.
    private fun stillAuthorized(request: HardwareWebAuthn): Boolean {
        val caller = providerCaller ?: return false
        if (!caller.isOriginPopulated()) return request.origin.startsWith("android:apk-key-hash:")
        val current = PasskeyBrowserOrigin.read(this, caller, PasskeyBrowserOrigin.Scope.HARDWARE) ?: return false
        return PasskeyBrowserOrigin.validateDelegatedOrigin(this, current, request.rpId) == request.origin
    }

    private fun perform() {
        if (!state.canPerform) return
        val request = state.request ?: return
        operation { active, info, pin ->
            if (!stillAuthorized(request)) {
                withContext(Dispatchers.Main) { if (transport === active) cancelAndFinish() }
                return@operation
            }
            if (request.create) {
                val response = request.register(active, info, pin.ifEmpty { null })
                withContext(Dispatchers.Main) { if (transport === active && Build.VERSION.SDK_INT >= 34) returnCredential(response, true) }
            } else {
                val assertions = request.assertions(active, info, pin.ifEmpty { null })
                withContext(Dispatchers.Main) {
                    if (transport !== active || !canUseHardware()) return@withContext
                    if (assertions.size == 1 && Build.VERSION.SDK_INT >= 34) returnCredential(request.assertionResponse(assertions.single()), false)
                    else state = state.copy(assertions = assertions)
                }
            }
        }
    }

    @RequiresApi(34)
    private fun returnCredential(json: String, create: Boolean) {
        val request = state.request
        if (!canUseHardware() || request == null || request.create != create) {
            cancelAndFinish()
            return
        }
        val responseEpoch = epoch
        lifecycleScope.launch {
            val authorized = withContext(Dispatchers.IO) { stillAuthorized(request) }
            if (responseEpoch != epoch || state.request !== request || isFinishing) return@launch
            if (!authorized || !canUseHardware()) {
                cancelAndFinish()
                return@launch
            }
            sendCredential(json, create)
        }
    }

    @RequiresApi(34)
    private fun sendCredential(json: String, create: Boolean) {
        val data = Intent()
        if (create) PendingIntentHandler.setCreateCredentialResponse(data, CreatePublicKeyCredentialResponse(json))
        else PendingIntentHandler.setGetCredentialResponse(data, GetCredentialResponse(PublicKeyCredential(json)))
        setResult(RESULT_OK, data)
        finish()
    }

    private fun cancelAndFinish() {
        if (providerMode && Build.VERSION.SDK_INT >= 34) {
            val data = Intent()
            if (intent.action == ACTION_CREATE) PendingIntentHandler.setCreateCredentialException(data, CreateCredentialCancellationException())
            else PendingIntentHandler.setGetCredentialException(data, GetCredentialCancellationException())
            setResult(RESULT_CANCELED, data)
        }
        disconnect(); finish()
    }

    private fun disconnect() {
        epoch++
        awaitingDevice = null
        job?.cancel(); job = null
        transport?.close(); transport = null
        state = state.copy(info = null, transport = "", busy = false, pin = "", currentPin = "", newPin = "", confirmPin = "",
            pinDialog = false, credentials = null, assertions = emptyList())
    }

    override fun onResume() {
        super.onResume()
        // FragmentActivity advances its Lifecycle registry after this callback.
        hardwareResumed = true
        if (!HardwarePasskeyPreferences.isEnabled(this)) {
            if (providerMode) cancelAndFinish()
            return
        }
        connectAwaitingUsb()
        if (providerMode && Build.VERSION.SDK_INT >= 34 && state.request == null && state.requestError == null && job?.isActive != true) loadProviderRequest()
        else if (providerMode && state.request != null && transport == null) connectInitialProviderKey()
        enableNfcReader()
    }
    private fun connectAwaitingUsb() {
        val id = awaitingDevice ?: return
        if (!canUseHardware() || state.busy) return
        val device = UsbTransport.candidates(usb).firstOrNull { it.deviceId == id } ?: run { awaitingDevice = null; return }
        if (!usb.hasPermission(device)) return
        awaitingDevice = null
        connect { UsbTransport.connect(usb, device) }
    }
    private fun connectInitialProviderKey() {
        if (!initialConnectionPending || !canUseHardware() || state.busy || state.request == null) return
        initialConnectionPending = false
        val tag = initialNfcTag
        initialNfcTag = null
        if (tag != null) connect { NfcTransport.connect(tag) }
        else if (UsbTransport.candidates(usb).isNotEmpty()) findUsb()
    }
    private fun enableNfcReader() {
        if (canUseHardware() && nfc?.isEnabled == true) nfc?.enableReaderMode(this, { tag ->
            lifecycleScope.launch(Dispatchers.Main) { if (canUseHardware() && !state.busy) connect { NfcTransport.connect(tag) } }
        }, NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK, null)
    }
    override fun onPause() {
        hardwareResumed = false
        nfc?.disableReaderMode(this)
        state = state.copy(pin = "", currentPin = "", newPin = "", confirmPin = "")
        super.onPause()
    }
    override fun onStop() {
        disconnect()
        // Returning from browser-trust settings must revalidate the caller before any key operation.
        providerCaller = null
        if (providerMode && Build.VERSION.SDK_INT >= 34) {
            state = state.copy(request = null, requestError = null, unsupportedOption = null)
        }
        super.onStop()
    }
    override fun onDestroy() { runCatching { unregisterReceiver(receiver) }; disconnect(); super.onDestroy() }

    companion object {
        private const val TAG = "HardwareKey"
        const val ACTION_CREATE = "takagi.ru.monica.hardware.CREATE"
        const val ACTION_GET = "takagi.ru.monica.hardware.GET"
        internal const val EXTRA_NFC_TAG = "takagi.ru.monica.hardware.NFC_TAG"
        private fun errorString(e: Exception): Int = when ((e as? CTAP.Exception)?.error) {
            CTAP.Error.PIN_INVALID -> R.string.hardware_key_pin_wrong
            CTAP.Error.PIN_BLOCKED, CTAP.Error.PIN_AUTH_BLOCKED -> R.string.hardware_key_pin_blocked
            CTAP.Error.CREDENTIAL_EXCLUDED -> R.string.hardware_key_exists
            CTAP.Error.NO_CREDENTIALS -> R.string.hardware_key_no_credentials
            CTAP.Error.KEY_STORE_FULL -> R.string.hardware_key_full
            CTAP.Error.PIN_POLICY_VIOLATION -> R.string.hardware_key_pin_invalid
            CTAP.Error.OPERATION_DENIED, CTAP.Error.KEEPALIVE_CANCEL, CTAP.Error.ACTION_TIMEOUT, CTAP.Error.USER_ACTION_TIMEOUT -> R.string.hardware_key_cancelled
            else -> R.string.hardware_key_failed
        }
    }
}
