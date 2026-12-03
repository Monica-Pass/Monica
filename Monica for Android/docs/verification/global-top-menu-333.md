# Shared top-right menus — 1.0.333

Date: 2026-12-03. Ordinary Android and canonical F-Droid share this change.

## Behavior

- Keep one rounded Material 3 Expressive popup, including the caller's interface density,
  font scale, locale and direction. Width and scroll height are bounded by the window.
- The password menu puts Scan, Archive and Recycle Bin in its top icon strip. Display and
  grouping, provider operations and other actions retain full text labels. One or two
  compact actions use labeled rows instead. Opening Recycle Bin does not delete anything.
- Notes layout, authenticator layout, settings, Steam refresh/add and vault customization
  use labeled rows. Wallet's normal bottom-navigation view does not gain a Settings item;
  the existing standalone settings entry is still tested separately.
- Eight callers reuse the presentation: passwords, wallet, authenticator, notes, passkeys,
  Steam, vault overview and vault list. Preserve provider capability gates and confirmations.
- Manual nearby Wi-Fi sync is offered only in explicit Monica local views and local categories,
  and still needs a paired peer. Mixed views, KeePass, MDBX and Bitwarden do not offer it.
- Database version, storage/encryption/authentication and sync implementations are unchanged.

## Verification

Both editions: final Debug app/test packaging, 9 JVM tests, 21 English MuMu methods and
12 Chinese repetitions passed without skips. The Chinese repetitions are included in the
21 distinct methods, not additional unique cases. Exact times and APK hashes are in the
adjacent JSON. Tests use isolated synthetic data on API 35 / x86_64.

Coverage includes live 90/100/130 percent popup width, usable/nonoverlapping top buttons,
150 percent font, dark/light palettes, actual line bounds, scrolling, Back, one/two/three
action presentation and callback dispatch, provider busy/read-only states, cache-confirmation
dispatch, local-only nearby scope and existing sync state gates. Actual page tests exercise
authenticator scan and both layout directions, note layout persistence, wallet category
selection, standalone Settings, Steam section selection, passkey scan, vault customization,
password/vault-list Recycle Bin scope and real local KeePass merge routing.

Representative native menu images were inspected locally; no screenshots or Canvas files
are committed. A vault-list popup capture returned background pixels and is excluded from
visual acceptance even though its visible/click/scope assertions passed. This is not a full
physical-device, Android 16/17, real-cloud-account, all-language or new R8 validation.

An earlier successful 21+12 run per edition produced dimmed images. WindowManager showed
a visible com.mumu.store APPLICATION_OVERLAY with DIM_BEHIND in the task-owned synthetic
user, and a full-screen capture confirmed an advertising overlay also dimmed the launcher.
Only that synthetic user's store process was stopped. Both unchanged APK pairs were then
checked again through the full 21+12 suite; the final native images have normal brightness.
The dimmed images and earlier receipts are retained locally and excluded from final visual
acceptance. These repetitions do not add distinct device methods.

## Failures retained and corrected

The interrupted initial batch passed 14/19. Material3 TooltipBox applies its modifier to an
inner anchor, so Row weight did not constrain its outer node: later buttons were clipped.
An explicit weighted outer Box fixes the shared strip. The wallet fixture also requested a
retired filter mode normalized by SettingsManager; it now uses the actual category selector.
No provider gates or failing callback expectations were removed.

Chinese verification initially passed 3/4. A diagnostic run showed a fully visible short
label with a 181x38 pixel layout and a 279x38 paragraph. Compose shrinks short labels to
intrinsic width while retaining unused paragraph space, so didOverflowWidth reports a false
positive. Tests retain vertical overflow checks and assert actual line edges, no ellipsis
and nonempty lines. The source implementation and native image were checked before this
assertion correction. Earlier failures and diagnostics remain in local task evidence.

The first run after the final user correction was aborted by MuMu system_server SIGSEGV
in TaskUtils.shouldIgnoreDesktopHomeOcclusion; earlier in that run one Nearby test could
not find its Compose hierarchy. Neither is counted as a pass. Steam's newly labeled Add
account also matched its background empty-state button; tests now scope text lookup to
the popup. The system crash and aborted output are retained, not treated as an app fix.
A subsequent 18/21 run exposed rotation-induced fixture recreation: ActivityTaskManager
recorded portrait/landscape changes between test EmptyActivity and ComponentActivity.
The same APKs were rechecked with fixed portrait rotation; production code and assertions
were unchanged. Original rotation policy is restored at cleanup.

After the user's final layout correction, both editions were rebuilt and the full 21+12
suite rerun. The final source/test manifests match byte for byte across editions. F-Droid's
release metadata check and six metadata script tests passed. Whitespace checks passed.

## Ownership and cleanup

Claude Code default produced the representative shared visual design before continuation;
Codex reviewed/integrated it, fixed layout constraints, applied the user's final action
arrangement and performed behavioral verification. No release or APK delivery is included.

Only task-owned synthetic users/packages were removed. Original users, application data and
MuMu disks remain; display/rotation/font/locale settings were restored and MuMu stays running.
Four current app/test APKs reside in the D-drive task evidence directory, with hashes recorded;
earlier APKs were replaced in place. No redundant APK/mapping copies remain in this task.
Protected recent sources, build directories and failure logs are retained.
