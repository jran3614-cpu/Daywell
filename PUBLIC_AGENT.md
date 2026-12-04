# Daywell agent instructions

Use Java and Android system SDK APIs only. Preserve the existing application ID, database schema and user data. Read README.md and actual source before editing; it describes current behavior rather than future commitments. Support Chinese, English and Japanese. Do not introduce runtime dependencies or silently change the toolchain.

Never embed, log, commit or publish any provider Key, access token, private signing material, personal data, local configuration, backups or generated test reports. Use the allowlisted exporter in tools/prepare_release.py for publication; never upload the entire working directory. This rule applies to future submissions as well as releases. Inspect staged content before publishing.

Personal provider keys are encrypted on the device and sent only to the official Beijing Model Studio endpoint. Default free mode requires provider-console stop-on-exhaustion plus a local expiry guard. Paid personal calls require explicit opt-in. Do not make real model calls during tests. Future managed paid-service keys belong only on the server and must never be distributed in the app.

App updates use public GitHub Releases, SHA-256 and installed-certificate checks, then the system installer with user approval. Do not implement silent replacement, remote executable-code loading, certificate bypasses, unknown-host redirects or downgrade installation. Preserve the existing private signer outside the source export. Do not publish test APKs or overwrite a versioned released APK.

Run relevant native instrumentation in the isolated verification package and report what was actually checked. Never seed, clear or overwrite the normal app records for testing. Release builds must not be debuggable. All changes involving data storage or update installation need preservation checks. Live network and real-device testing must be reported separately from mocked tests.
