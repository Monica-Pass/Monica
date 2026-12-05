package takagi.ru.monica.passkey

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicReference

/**
 * Extends the built-in delegated-origin allowlist (assets/passkey_privileged_apps.json)
 * with browsers the user explicitly trusts.
 *
 * The user can only pick apps that are installed on this device. The SHA-256 certificate
 * fingerprints are read from PackageManager, so the trust covers that exact build and a
 * hand-typed string can never widen the list.
 */
object TrustedBrowsers {

    private const val PREFS = "trusted_browsers"
    private const val KEY_PACKAGES = "records"
    private val allowlistCache = AtomicReference<String?>(null)
    private val builtInCache = AtomicReference<Map<String, Set<String>>?>(null)

    /**
     * One row of the trusted-browser page.
     *
     * [builtIn] means the package is part of Monica's shipped allowlist and its current
     * signature matches that entry, so the switch is fixed on. [signatureChanged] means the
     * installed build no longer matches the signature that was trusted, so the record is kept
     * only to explain why the browser is not trusted any more.
     */
    data class Item(
        val packageName: String,
        val label: String,
        val installed: Boolean,
        val builtIn: Boolean,
        val trusted: Boolean,
        val signatureChanged: Boolean,
        val currentVersion: String?,
        val trustedVersion: String?,
    )

    private data class Record(val version: String, val fingerprint: String)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Packages whose recorded signature still matches the installed build. */
    fun trustedPackages(context: Context): Set<String> = loadRecords(context).mapNotNull { (pkg, record) ->
        if (fingerprints(context, pkg)?.firstOrNull() == record.fingerprint) pkg else null
    }.toSet()

    /** Trusting records the installed signature and version; a later signature change revokes it. */
    fun setTrusted(context: Context, packageName: String, trusted: Boolean) {
        val records = loadRecords(context).toMutableMap()
        if (trusted) {
            val fingerprint = fingerprints(context, packageName)?.firstOrNull() ?: return
            records[packageName] = Record(version(context, packageName).orEmpty(), fingerprint)
        } else {
            records.remove(packageName)
        }
        saveRecords(context, records)
    }

    /** Installed apps that can open https links, i.e. real browser candidates. */
    fun installedBrowsers(context: Context): List<Item> {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        val resolved = runCatching { pm.queryIntentActivities(probe, PackageManager.MATCH_ALL) }
            .getOrDefault(emptyList())
        val records = loadRecords(context)
        val builtIn = builtInFingerprints(context)
        val seen = mutableSetOf<String>()
        return resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName || !seen.add(pkg)) return@mapNotNull null
            item(context, pkg, info.loadLabel(pm).toString(), records[pkg], builtIn[pkg], true)
        }.sortedBy { it.label.lowercase() }
    }

    /** Browser records that no longer appear in the browser list (for example after uninstalling). */
    fun orphanTrusted(context: Context): List<Item> {
        val present = installedBrowsers(context).map { it.packageName }.toSet()
        val records = loadRecords(context)
        val builtIn = builtInFingerprints(context)
        return records.keys.filter { it !in present }.sorted().map { pkg ->
            item(context, pkg, pkg, records[pkg], builtIn[pkg], false)
        }
    }

    private fun item(
        context: Context,
        pkg: String,
        label: String,
        record: Record?,
        builtInFingerprints: Set<String>?,
        installed: Boolean,
    ): Item {
        val fingerprint = fingerprints(context, pkg)?.firstOrNull()
        val builtIn = fingerprint != null && builtInFingerprints?.contains(fingerprint) == true
        val matched = fingerprint != null && record?.fingerprint == fingerprint
        return Item(
            packageName = pkg,
            label = label,
            installed = installed,
            builtIn = builtIn,
            trusted = builtIn || matched,
            signatureChanged = !builtIn && record != null && fingerprint != null && !matched,
            currentVersion = if (installed) version(context, pkg) else null,
            trustedVersion = record?.version?.takeIf { it.isNotEmpty() },
        )
    }

    /** Built-in allowlist merged with user picks, in the JSON shape CallingAppInfo.getOrigin expects. */
    fun allowlistJson(context: Context): String {
        allowlistCache.get()?.let { return it }
        val base = context.assets.open("passkey_privileged_apps.json").bufferedReader().use { it.readText() }
        val extra = trustedPackages(context)
        val merged = if (extra.isEmpty()) base else merge(context, base, extra)
        allowlistCache.set(merged)
        return merged
    }

    private fun merge(context: Context, base: String, packages: Set<String>): String = runCatching {
        val root = JSONObject(base)
        val apps = root.optJSONArray("apps") ?: JSONArray()
        val present = (0 until apps.length()).mapNotNull { index ->
            apps.optJSONObject(index)?.optJSONObject("info")?.optString("package_name")
                ?.takeIf(String::isNotEmpty)
        }.toSet()
        for (pkg in packages) {
            if (pkg in present) continue
            val fingerprints = fingerprints(context, pkg).orEmpty()
            if (fingerprints.isEmpty()) continue
            val signatures = JSONArray()
            fingerprints.forEach {
                signatures.put(JSONObject().put("build", "release").put("cert_fingerprint_sha256", it))
            }
            apps.put(JSONObject().put("type", "android").put("info",
                JSONObject().put("package_name", pkg).put("signatures", signatures)))
        }
        JSONObject().put("apps", apps).toString()
    }.getOrDefault(base)

    @Suppress("DEPRECATION")
    private fun fingerprints(context: Context, pkg: String): List<String>? = runCatching {
        val pm = context.packageManager
        val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
        } else {
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
        }
        signers.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString(":") { "%02X".format(it) }
        }
    }.getOrNull()

    private fun loadRecords(context: Context): MutableMap<String, Record> = runCatching {
        val raw = prefs(context).getString(KEY_PACKAGES, null) ?: return@runCatching mutableMapOf()
        val root = JSONObject(raw)
        val records = mutableMapOf<String, Record>()
        for (pkg in root.keys()) {
            val entry = root.optJSONObject(pkg) ?: continue
            records[pkg] = Record(entry.optString("v"), entry.optString("f"))
        }
        records
    }.getOrDefault(mutableMapOf())

    private fun saveRecords(context: Context, records: Map<String, Record>) {
        val root = JSONObject()
        records.forEach { (pkg, record) ->
            root.put(pkg, JSONObject().put("v", record.version).put("f", record.fingerprint))
        }
        prefs(context).edit().putString(KEY_PACKAGES, root.toString()).apply()
        allowlistCache.set(null)
    }

    /** package -> fingerprints from the shipped allowlist, used to show fixed built-in trust. */
    private fun builtInFingerprints(context: Context): Map<String, Set<String>> {
        builtInCache.get()?.let { return it }
        val map = runCatching {
            val json = context.assets.open("passkey_privileged_apps.json").bufferedReader().use { it.readText() }
            val apps = JSONObject(json).optJSONArray("apps") ?: JSONArray()
            val result = mutableMapOf<String, MutableSet<String>>()
            for (i in 0 until apps.length()) {
                val info = apps.optJSONObject(i)?.optJSONObject("info") ?: continue
                val pkg = info.optString("package_name").takeIf { it.isNotEmpty() } ?: continue
                val signatures = info.optJSONArray("signatures") ?: continue
                val set = result.getOrPut(pkg) { mutableSetOf() }
                for (j in 0 until signatures.length()) {
                    signatures.optJSONObject(j)?.optString("cert_fingerprint_sha256")
                        ?.takeIf { it.isNotEmpty() }?.let(set::add)
                }
            }
            result.mapValues { it.value.toSet() }
        }.getOrDefault(emptyMap())
        builtInCache.set(map)
        return map
    }

    @Suppress("DEPRECATION")
    private fun version(context: Context, pkg: String): String? = runCatching {
        val info = context.packageManager.getPackageInfo(pkg, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        "${info.versionName ?: "?"} ($code)"
    }.getOrNull()
}
