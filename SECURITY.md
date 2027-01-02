# Security Notes — NexusForge 2.8

This is a source-review note, not a security certification or penetration-test report.

## Findings from the 2.6 source

| Severity | Finding | Impact |
|---|---|---|
| **Critical for public release** | `src/com/aicouncil/hall/apk/SignerKey.java` embeds a reusable APK signing private key. | Anyone who obtains the source can extract the private key and sign an APK that appears to use the same signing identity. Treat this key as compromised; never use it for a production app identity. |
| **High** | `Config.java` in v2.6 serialized provider and custom-model API keys into ordinary `MODE_PRIVATE` SharedPreferences. | App sandbox permissions help, but this is not encryption at rest. Avoid storing high-value or shared credentials; consider Android Keystore-backed AES-GCM encryption and migration. |
| **Medium** | `AndroidManifest.xml` permits cleartext traffic. | This may be required for local Ollama/LM Studio or user-configured HTTP endpoints, but credentials sent over HTTP can be intercepted on untrusted networks. Prefer HTTPS; show a warning before saving HTTP endpoints. |
| **Medium** | `AndroidManifest.xml` originally enabled Android backup. | App configuration could be included in device backup depending on platform and user settings. v2.7 disables automatic backup as a mitigation, not as a replacement for encryption. |
| **Medium** | Generated source is compiled into APKs on-device. | Treat AI-generated or imported source as untrusted. Build/test in a separate app or disposable environment and inspect permissions before installing. |

## v2.8 mitigation applied

- Set `android:allowBackup="false"` in the app manifest.
- Store the serialized app configuration using AES-GCM with a non-exportable Android Keystore AES key. Legacy `cfg_v1` plaintext configuration is migrated on successful parse and then removed.
- Incremented the manifest version to `2.7` / versionCode `9`.
- Added this review note and clarified the AI co-development attribution.

## Remaining risks and required work before a public production release

1. **Replace the embedded signing design.** Generate a unique signing key controlled by the app owner; never ship its private key in source or APK. Existing users will not be able to update an installation signed by a different key unless the migration is handled deliberately.
2. **Encrypt stored API credentials.** Use Android Keystore-backed AES-GCM, authenticate ciphertext, handle key invalidation, and migrate existing plaintext settings safely. Do not log keys or include them in crash reports.
3. **Review endpoint security.** Prefer HTTPS, warn on HTTP, and prevent custom headers from overriding security-sensitive headers unexpectedly.
4. **Review generated APKs.** Display requested permissions, package name, signing-certificate fingerprint, and source files before installation.
5. **Run verification.** Build with a pinned Android Build Tools version; run `apksigner verify`, ZIP alignment checks, static analysis, and tests on API 26, 28, 34 and current Android releases.
6. **Review dependency licenses and provenance.** Pin versions and verify downloaded artifacts by checksum.

## Important compatibility warning

Do not casually replace `SignerKey` or change the signing certificate in an already-published app. Android update installation requires a compatible signing identity. Plan a signing-key migration before shipping a different certificate.
