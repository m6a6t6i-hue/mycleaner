# Changelog

## 0.3.0 (development)

- Non-debuggable signed Android release artifact; emulator smoke test runs the signed package when configured.
- Private storage for new Android quarantine entries; existing shared-storage entries remain restorable. Restore before uninstalling or clearing app data.
- Restrict WebView navigation, network access and native message sources.
- Pinned CI actions, secret-history scan, CodeQL, Dependabot and open-source documentation.
- Existing cleanup verification, incremental scanning and screenshot gallery retained.

## 0.2.58

- Plain-language cleanup UI and screenshot age filter.
- Incremental scanning on Android and Windows, safe file exclusions, and screenshot previews.
