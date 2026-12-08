# Open-source catalog

The version dialog opens an offline, searchable catalog of major open-source libraries and resources. This is a curated list, not a complete software bill of materials or an assertion that every transitive/native dependency is listed.

`app/src/main/assets/licenses/catalog.json` contains project names, resolved runtime versions, authors, upstream descriptions, project URLs, license labels and references to packaged legal text. The ordinary edition includes Microsoft Authentication Library; the F-Droid edition does not. No new runtime dependency or build plugin was added for this screen.

## Maintenance

When updating a listed dependency, check the actual resolved `releaseRuntimeClasspath` (for example, `:app:dependencies --configuration releaseRuntimeClasspath`), its published POM and the upstream release license. Update the catalog version and retain original copyright and notices. Do not infer a license from another project with a similar name. CommonMark Java 0.22.0 uses BSD-2-Clause; RE2/J uses BSD-3-Clause. Versionless resource credits must not be assigned invented release numbers.

Read every referenced asset with the offline catalog instrumentation test. Both editions share screen/navigation behavior and localized UI strings but retain their own dependency catalogs. Project descriptions and legal notices preserve upstream language. Library cards open the full bundled text; browsing a project website is an explicit separate action.

## Sources

Maven library metadata was checked against each edition's resolved release graph and cached published POMs. Original notices already shipped by Monica cover ImageToolbox (ab763ce76effd13ae3b8c7cfea37835eb9e0f8b9), Authnkey (e8bc2193017313eb7322e8d58943926d9490e278), HyperPasskey (da8569a9e955b9d361f08c11c73f42b044e9cdde), password-manager-switch (1f409c6d3e53d257a4ba2520ea5633f99e208a7a), Public Suffix List and Unicode. Kotpass retains its vendored MIT notice. These notices are now accessible in the app.

Additional bundled text sources:

- [CommonMark 0.22.0](https://github.com/commonmark/commonmark-java/blob/commonmark-parent-0.22.0/LICENSE.txt)
- [Argon2Kt 1.6.0](https://github.com/lambdapioneer/argon2kt/blob/v1.6.0/LICENSE)
- [RE2/J 1.8](https://github.com/google/re2j/blob/re2j-1.8/LICENSE)
- [Bouncy Castle 1.78](https://github.com/bcgit/bc-java/blob/r1rv78/LICENSE.html) (HTML markup removed for plain-text reading; legal wording retained)
- [Stratum Auth 1.4.0](https://github.com/stratumauth/app/blob/v1.4.0/LICENSE)
- [ZXing 3.5.3](https://github.com/zxing/zxing/blob/zxing-3.5.3/LICENSE)
- [libphonenumber 9.0.17](https://github.com/google/libphonenumber/blob/v9.0.17/LICENSE)
- [zxcvbn4j](https://github.com/nulab/zxcvbn4j/blob/master/LICENSE.txt)
- [Shizuku API](https://github.com/RikkaApps/Shizuku-API/blob/master/LICENSE)
- [Sardine Android](https://github.com/thegrizzlylabs/sardine-android/blob/master/LICENSE)
- [Microsoft Authentication Library](https://github.com/AzureAD/microsoft-authentication-library-for-android/blob/master/LICENSE) (ordinary edition only)

The layout references ImageToolbox's LibrariesInfoContent and LibrariesContainer: a large title, grouped rounded cards, version and license badges, and a separate text view. This screen is implemented with Monica's existing Compose/Material components; no AboutLibraries runtime or copied upstream UI source was added.

Tink Android 1.8.0 is now an explicit dependency for Bitwarden XChaCha20-Poly1305. Its cached published source header credits Google LLC (2021), Apache-2.0. The curated catalog references the existing complete Apache-2.0 legal text. [Tink 1.8.0 source](https://github.com/google/tink/tree/v1.8.0).
