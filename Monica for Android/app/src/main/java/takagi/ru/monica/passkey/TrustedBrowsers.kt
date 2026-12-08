package takagi.ru.monica.passkey

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/** User consent pins an installed browser certificate; descriptive version text is not authority. */
object TrustedBrowsers {
    private const val PREFS = "trusted_browsers"
    private const val KEY_PACKAGES = "records"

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
    )
    private data class Record(val version: String, val fingerprint: String)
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

    /** Re-read installed signatures and records for every authorization, including after revocation. */
    fun trustedPackages(context: Context): Set<String> = validRecords(context).keys

    private fun validRecords(context: Context): Map<String, Record> {
        val candidates = browserPackages(context)
        return loadRecords(context).filter { (pkg, record) ->
            pkg in candidates && installed(context, pkg)?.fingerprint == record.fingerprint
        }
    }

    /** The consent applies to the displayed snapshot, not an app replaced since the row was shown. */
    @Synchronized
    fun setTrusted(context: Context, item: Item, trusted: Boolean): Boolean {
        val records = loadRecords(context).toMutableMap()
        if (trusted) {
            val current = installed(context, item.packageName) ?: return false
            if (!item.installed || item.packageName !in browserPackages(context) ||
                item.certificateSha256 == null || current.fingerprint != item.certificateSha256 ||
                current.version != item.currentVersion) return false
            if (records.size >= 128 && item.packageName !in records) return false
            records[item.packageName] = Record(current.version, item.certificateSha256)
        } else records.remove(item.packageName)
        val root = JSONObject()
        records.forEach { (pkg, record) -> root.put(pkg, JSONObject().put("v", record.version).put("f", record.fingerprint)) }
        // Completion means the local consent change was actually persisted.
        return prefs(context).edit().putString(KEY_PACKAGES, root.toString()).commit()
    }

    fun installedBrowsers(context: Context): List<Item> {
        val records = loadRecords(context)
        val builtIn = builtInFingerprints(context)
        return browserPackages(context).mapNotNull { (pkg, label) ->
            val current = installed(context, pkg) ?: return@mapNotNull null
            item(pkg, label, records[pkg], builtIn[pkg], current, true)
        }.sortedBy { it.label.lowercase() }
    }

    fun orphanTrusted(context: Context): List<Item> {
        val present = browserPackages(context).keys
        val builtIn = builtInFingerprints(context)
        return loadRecords(context).filterKeys { it !in present }.map { (pkg, record) ->
            item(pkg, pkg, record, builtIn[pkg], installed(context, pkg), false)
        }.sortedBy { it.packageName }
    }

    private fun item(pkg: String, label: String, record: Record?, builtIn: Set<String>?, current: Installed?, candidate: Boolean): Item {
        val fingerprint = current?.fingerprint
        val shipped = candidate && fingerprint != null && builtIn?.contains(fingerprint) == true
        val matched = candidate && fingerprint != null && record?.fingerprint == fingerprint
        return Item(pkg, label, current != null, shipped, shipped || matched,
            !shipped && record != null && current != null && !matched,
            current?.version, record?.version?.takeIf { it.isNotEmpty() }, fingerprint, record != null, candidate)
    }

    /** Never cache the effective list: certificates and consent can change in this process lifetime. */
    fun allowlistJson(context: Context): String {
        val root = JSONObject(context.assets.open("passkey_privileged_apps.json").bufferedReader().use { it.readText() })
        val apps = root.getJSONArray("apps")
        for ((pkg, record) in validRecords(context)) {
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
                put(pkg, Record(entry.optString("v"), fingerprint))
            }
        }
    }.getOrDefault(emptyMap())

    private fun builtInFingerprints(context: Context): Map<String, Set<String>> {
        val root = JSONObject(context.assets.open("passkey_privileged_apps.json").bufferedReader().use { it.readText() })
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
