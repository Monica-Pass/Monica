package takagi.ru.monica.autofill_ng

data class BrowserNotificationOptions(val enabled: Boolean = false, val excluded: Set<String> = emptySet()) {
    fun allows(pkg: String) = enabled && pkg in packages && pkg !in excluded

    companion object {
        val packages = setOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary",
            "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix", "org.mozilla.fenix.nightly")
    }
}
