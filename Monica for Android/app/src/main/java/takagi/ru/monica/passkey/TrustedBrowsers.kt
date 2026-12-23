package takagi.ru.monica.passkey

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/** User consent pins an installed browser or app certificate; descriptive version text is not authority. */
object TrustedBrowsers {
    private const val PREFS = "trusted_browsers"
    private const val KEY_PACKAGES = "records"
    private const val KIND_BROWSER = "browser"
    private const val KIND_CUSTOM_APP = "app"

    enum class Scope {
        HARDWARE,
        SOFTWARE,
    }

    enum class AppKind {
        BROWSER,
        CUSTOM_APP,
    }

    data class Item(
        val packageName: String,
        val label: String,
        val installed: Boolean,
        val builtIn: Boolean,
        val trusted: Boolean,
        val signatureChanged: Boolean,
        val currentVersion: String?,
        val trustedVersion: String?,
        // Captured with the version displayed to the user. Null/ambiguous signing is never trusted.
        val certificateSha256: String? = null,
        val hasStoredTrust: Boolean = false,
        val browserCandidate: Boolean = true,
        val softwareTrusted: Boolean = builtIn,
        val customApp: Boolean = false,
        val storedHardware: Boolean = false,
        val storedSoftware: Boolean = false,
    )

    private data class Record(
        val version: String,
        val fingerprint: String,
        val hardware: Boolean = true,
        val software: Boolean = false,
        val kind: AppKind = AppKind.BROWSER,
    )

    private data class Installed(val version: String, val fingerprint: String?)
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun browserPackages(context: Context): Map<String, String> {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        return context.packageManager.queryIntentActivities(probe, PackageManager.MATCH_ALL or PackageManager.GET_RESOLVED_FILTER)
            .filter { it.filter?.let { filter -> filter.hasDataScheme("https") && filter.countDataAuthorities() == 0 && filter.countDataPaths() == 0 } == true &&
                it.activityInfo?.enabled == true && it.activityInfo?.exported == true }
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName?.takeUnless { it == context.packageName } ?: return@mapNotNull null
                pkg to info.loadLabel(context.packageManager).toString()
            }.toMap()
    }

    private fun launcherPackages(context: Context): Map<String, String> {
        val probe = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return context.packageManager.queryIntentActivities(probe, PackageManager.MATCH_ALL)
            .filter { it.activityInfo?.enabled == true && it.activityInfo?.exported == true }
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName?.takeUnless { it == context.packageName } ?: return@mapNotNull null
                val label = info.loadLabel(context.packageManager)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                pkg to label
            }.toMap()
    }

    /** Re-read installed signatures and records for every authorization, including after revocation. */
    fun trustedPackages(context: Context): Set<String> = trustedPackages(context, Scope.HARDWARE)

    fun trustedPackages(context: Context, scope: Scope): Set<String> = validRecords(context, scope).keys

    private fun validRecords(context: Context, scope: Scope = Scope.HARDWARE): Map<String, Record> {
        val browserCandidates = browserPackages(context)
        return loadRecords(context).filter { (pkg, record) ->
            if (pkg == context.packageName) return@filter false
            val scopeAllowed = when (scope) {
                Scope.HARDWARE -> record.hardware
                Scope.SOFTWARE -> record.software
            }
            if (!scopeAllowed) return@filter false
            val kindAllowed = when (record.kind) {
                AppKind.BROWSER -> pkg in browserCandidates
                AppKind.CUSTOM_APP -> true
            }
            kindAllowed && installed(context, pkg)?.fingerprint == record.fingerprint
        }
    }

    /** The consent applies to the displayed snapshot, not an app replaced since the row was shown. */
    @Synchronized
    fun setTrusted(context: Context, item: Item, trusted: Boolean): Boolean {
        val existing = loadRecords(context)[item.packageName]
        val keepSoftware = if (trusted) {
            existing != null && existing.software && existing.fingerprint == item.certificateSha256
        } else {
            item.installed && existing != null && existing.software && existing.fingerprint == item.certificateSha256
        }
        return setTrustScopes(context, item, hardware = trusted, software = keepSoftware)
    }

    /** Updates hardware and software delegated-origin scopes while pinning the displayed snapshot. */
    @Synchronized
    fun setTrustScopes(
        context: Context,
        item: Item,
        hardware: Boolean,
        software: Boolean,
    ): Boolean {
        val records = loadRecords(context).toMutableMap()
        if (hardware || software) {
            if (item.packageName == context.packageName) return false
            val current = installed(context, item.packageName) ?: return false
            val browserAllowed = item.customApp || item.packageName in browserPackages(context)
            if (!item.installed || !browserAllowed ||
                item.certificateSha256 == null || current.fingerprint != item.certificateSha256 ||
                current.version != item.currentVersion) return false
            if (records.size >= 128 && item.packageName !in records) return false
            val kind = if (item.customApp) AppKind.CUSTOM_APP else AppKind.BROWSER
            records[item.packageName] = Record(
                version = current.version,
                fingerprint = item.certificateSha256,
                hardware = hardware,
                software = software,
                kind = kind,
            )
        } else {
            records.remove(item.packageName)
        }
        return persistRecords(context, records)
    }

    private fun persistRecords(context: Context, records: Map<String, Record>): Boolean {
        val root = JSONObject()
        records.forEach { (pkg, record) ->
            root.put(
                pkg,
                JSONObject()
                    .put("v", record.version)
                    .put("f", record.fingerprint)
                    .put("h", record.hardware)
                    .put("s", record.software)
                    .put("k", if (record.kind == AppKind.CUSTOM_APP) KIND_CUSTOM_APP else KIND_BROWSER),
            )
        }
        // Completion means the local consent change was actually persisted.
        return prefs(context).edit().putString(KEY_PACKAGES, root.toString()).commit()
    }

    fun installedBrowsers(context: Context): List<Item> {
        val records = loadRecords(context)
        val builtIn = builtInFingerprints(context)
        return browserPackages(context).mapNotNull { (pkg, label) ->
            val current = installed(context, pkg) ?: return@mapNotNull null
            item(pkg, label, records[pkg], builtIn[pkg], current, candidate = true, customApp = false)
        }.sortedBy { it.label.lowercase() }
    }

    /** Installed non-browser apps that the user has previously trusted (including signature-changed ones). */
    fun customTrustedApps(context: Context): List<Item> {
        val browsers = browserPackages(context).keys
        val builtIn = builtInFingerprints(context)
        val launchers = launcherPackages(context)
        return loadRecords(context)
            .filter { (pkg, record) -> record.kind == AppKind.CUSTOM_APP && pkg !in browsers && pkg != context.packageName }
            .mapNotNull { (pkg, record) ->
                val current = installed(context, pkg) ?: return@mapNotNull null
                val label = launchers[pkg] ?: appLabel(context, pkg) ?: pkg
                item(pkg, label, record, builtIn[pkg], current, candidate = true, customApp = true)
            }.sortedBy { it.label.lowercase() }
    }

    /** Installed non-browser launcher apps available to add as custom privileged apps. */
    fun installedCustomAppCandidates(context: Context): List<Item> {
        val browsers = browserPackages(context).keys
        val records = loadRecords(context)
        val builtIn = builtInFingerprints(context)
        return launcherPackages(context)
            .filterKeys { pkg -> pkg !in browsers && pkg != context.packageName }
            .mapNotNull { (pkg, label) ->
                val current = installed(context, pkg) ?: return@mapNotNull null
                item(pkg, label, records[pkg], builtIn[pkg], current, candidate = true, customApp = true)
            }.sortedBy { it.label.lowercase() }
    }

    fun orphanTrusted(context: Context): List<Item> {
        val presentBrowsers = browserPackages(context).keys
        val builtIn = builtInFingerprints(context)
        return loadRecords(context).filter { (pkg, record) ->
            when (record.kind) {
                AppKind.BROWSER -> pkg !in presentBrowsers
                AppKind.CUSTOM_APP -> pkg !in presentBrowsers && installed(context, pkg) == null
            }
        }.map { (pkg, record) ->
            item(pkg, pkg, record, builtIn[pkg], installed(context, pkg), candidate = false, customApp = record.kind == AppKind.CUSTOM_APP)
        }.sortedBy { it.packageName }
    }

    private fun item(
        pkg: String,
        label: String,
        record: Record?,
        builtIn: Set<String>?,
        current: Installed?,
        candidate: Boolean,
        customApp: Boolean,
    ): Item {
        val fingerprint = current?.fingerprint
        val certMatches = fingerprint != null && record?.fingerprint == fingerprint
        val shipped = candidate && fingerprint != null && builtIn?.contains(fingerprint) == true
        val matched = candidate && certMatches
        val hardwareTrusted = shipped || (matched && record?.hardware == true)
        val softwareTrusted = shipped || (matched && record?.software == true)
        return Item(
            packageName = pkg,
            label = label,
            installed = current != null,
            builtIn = shipped,
            trusted = hardwareTrusted,
            signatureChanged = !shipped && record != null && current != null && !certMatches,
            currentVersion = current?.version,
            trustedVersion = record?.version?.takeIf { it.isNotEmpty() },
            certificateSha256 = fingerprint,
            hasStoredTrust = record != null,
            browserCandidate = candidate && !customApp,
            softwareTrusted = softwareTrusted,
            customApp = customApp,
            storedHardware = record?.hardware == true,
            storedSoftware = record?.software == true,
        )
    }

    /** Never cache the effective list: certificates and consent can change in this process lifetime. */
    fun allowlistJson(context: Context): String = allowlistJson(context, Scope.HARDWARE)

    fun allowlistJson(context: Context, scope: Scope): String {
        val root = JSONObject(PasskeyBrowserOrigin.builtInAllowlistJson(context))
        val apps = root.getJSONArray("apps")
        for ((pkg, record) in validRecords(context, scope)) {
            // Append the recorded certificate, not a second PackageManager snapshot/all current signers.
            // Duplicate package entries are coalesced so alternative explicitly trusted builds work.
            val existing = (0 until apps.length()).map { apps.getJSONObject(it).getJSONObject("info") }
                .firstOrNull { it.optString("package_name") == pkg }
            val info = existing ?: JSONObject().put("package_name", pkg).put("signatures", JSONArray()).also {
                apps.put(JSONObject().put("type", "android").put("info", it))
            }
            val signatures = info.getJSONArray("signatures")
            if ((0 until signatures.length()).none {
                signatures.getJSONObject(it).optString("cert_fingerprint_sha256") == record.fingerprint
            }) signatures.put(JSONObject().put("build", "release").put("cert_fingerprint_sha256", record.fingerprint))
        }
        return root.toString()
    }

    private fun appLabel(context: Context, pkg: String): String? = runCatching {
        val info = context.packageManager.getApplicationInfo(pkg, 0)
        context.packageManager.getApplicationLabel(info).toString().trim().takeIf { it.isNotEmpty() }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun installed(context: Context, pkg: String): Installed? = try {
        val info = context.packageManager.getPackageInfo(pkg,
            if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        val signers = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        // AndroidX's allowlist expresses individual certificates, not a conjunctive signer set.
        // Decline ambiguous multi-signer user trust instead of accidentally authorizing a subset.
        val fingerprint = signers?.singleOrNull()?.let { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString(":") { "%02X".format(it) }
        }
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        Installed("${info.versionName ?: "?"} ($code)", fingerprint)
    } catch (_: PackageManager.NameNotFoundException) { null }

    private fun loadRecords(context: Context): Map<String, Record> = runCatching {
        val raw = prefs(context).getString(KEY_PACKAGES, null) ?: return@runCatching emptyMap()
        require(raw.length <= 262144)
        val root = JSONObject(raw)
        require(root.length() <= 128)
        buildMap {
            for (pkg in root.keys()) {
                val entry = root.optJSONObject(pkg) ?: continue
                val fingerprint = entry.optString("f")
                if (!fingerprint.matches(Regex("[0-9A-F]{2}(:[0-9A-F]{2}){31}"))) continue
                // Legacy records only carried {v, f} and explicitly granted hardware-key origin access.
                val hardware = if (entry.has("h")) entry.optBoolean("h", false) else true
                val software = entry.optBoolean("s", false)
                if (!hardware && !software) continue
                val kind = when (entry.optString("k", KIND_BROWSER)) {
                    KIND_CUSTOM_APP -> AppKind.CUSTOM_APP
                    KIND_BROWSER, "" -> AppKind.BROWSER
                    else -> continue
                }
                put(pkg, Record(entry.optString("v"), fingerprint, hardware, software, kind))
            }
        }
    }.getOrDefault(emptyMap())

    private fun builtInFingerprints(context: Context): Map<String, Set<String>> {
        val root = JSONObject(PasskeyBrowserOrigin.builtInAllowlistJson(context))
        val apps = root.getJSONArray("apps")
        return buildMap {
            for (i in 0 until apps.length()) {
                val info = apps.getJSONObject(i).getJSONObject("info")
                val signatures = info.getJSONArray("signatures")
                put(info.getString("package_name"), (0 until signatures.length()).map {
                    signatures.getJSONObject(it).getString("cert_fingerprint_sha256")
                }.toSet())
            }
        }
    }
}
