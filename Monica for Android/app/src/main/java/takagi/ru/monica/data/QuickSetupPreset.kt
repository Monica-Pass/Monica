package takagi.ru.monica.data

/** Page layouts only: applying a preset never connects accounts or changes security settings. */
enum class QuickSetupPreset(
    val tabs: List<BottomNavContentTab>,
    val vaultOverviewEnabled: Boolean? = null,
) {
    BITWARDEN_PREVIEW(
        listOf(BottomNavContentTab.VAULT_V2, BottomNavContentTab.SEND, BottomNavContentTab.GENERATOR),
        vaultOverviewEnabled = true,
    ),
    BITWARDEN_LIST(
        listOf(BottomNavContentTab.VAULT_V2, BottomNavContentTab.SEND, BottomNavContentTab.GENERATOR),
        vaultOverviewEnabled = false,
    ),
    AUTHENTICATOR(listOf(BottomNavContentTab.AUTHENTICATOR, BottomNavContentTab.STEAM)),
    PAGED(listOf(
        BottomNavContentTab.PASSWORDS, BottomNavContentTab.AUTHENTICATOR,
        BottomNavContentTab.CARD_WALLET, BottomNavContentTab.NOTES,
    )),
    EVERYDAY(listOf(
        BottomNavContentTab.PASSWORDS, BottomNavContentTab.AUTHENTICATOR, BottomNavContentTab.GENERATOR,
    )),
    MINIMAL(listOf(BottomNavContentTab.PASSWORDS, BottomNavContentTab.GENERATOR));

    fun applyTo(settings: AppSettings): AppSettings = settings.copy(
        bottomNavOrder = BottomNavContentTab.sanitizeOrder(tabs),
        bottomNavVisibility = quickSetupNavigationVisibility(tabs),
        // Keep Settings reachable, including when the user later keeps just one content tab.
        autoHideBottomNavWhenSingleTab = false,
        vaultOverviewEnabled = vaultOverviewEnabled ?: settings.vaultOverviewEnabled,
        vaultV2LayoutMode = if (vaultOverviewEnabled != null) VaultV2LayoutMode.CLASSIC else settings.vaultV2LayoutMode,
    )

    fun matches(settings: AppSettings): Boolean =
        settings.quickSetupVisibleTabs() == tabs &&
            !settings.autoHideBottomNavWhenSingleTab &&
            (vaultOverviewEnabled == null ||
                (settings.vaultOverviewEnabled == vaultOverviewEnabled && settings.vaultV2LayoutMode == VaultV2LayoutMode.CLASSIC))
}

fun AppSettings.quickSetupTabOrder(): List<BottomNavContentTab> =
    BottomNavContentTab.sanitizeOrder(bottomNavOrder)

fun AppSettings.quickSetupVisibleTabs(): List<BottomNavContentTab> =
    quickSetupTabOrder().filter(bottomNavVisibility::isVisible)

fun quickSetupNavigationVisibility(tabs: List<BottomNavContentTab>): BottomNavVisibility {
    require(tabs.isNotEmpty()) { "At least one content page must remain visible" }
    return BottomNavVisibility(
        vaultV2 = BottomNavContentTab.VAULT_V2 in tabs,
        passwords = BottomNavContentTab.PASSWORDS in tabs,
        authenticator = BottomNavContentTab.AUTHENTICATOR in tabs,
        cardWallet = BottomNavContentTab.CARD_WALLET in tabs,
        generator = BottomNavContentTab.GENERATOR in tabs,
        notes = BottomNavContentTab.NOTES in tabs,
        send = BottomNavContentTab.SEND in tabs,
        passkey = BottomNavContentTab.PASSKEY in tabs,
        steam = BottomNavContentTab.STEAM in tabs,
    )
}
