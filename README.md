# Myleaner

Local-first file management for Windows and Android. Find identical copies
and older versions, review a cleanup plan, inspect storage usage, recover
available files and overwrite free space.

**WARNING — RISK OF PERMANENT DATA LOSS.** Make an independent backup before
deleting files or overwriting free space. Review the selected files and drives.
The software is provided as is, subject to mandatory rights under applicable law.

## Platforms and limitations

- Windows x64: .NET 8 / WinForms, requires Microsoft Edge WebView2 Runtime.
- Android 8+: native Java host and local WebView; shared storage access requires
  user permission. No root required. Ordinary thumbnail caches are excluded
  from recovery results when deletion of the original cannot be established.
- Windows recovery optionally invokes separately installed The Sleuth Kit and
  PhotoRec executables. They are not distributed with Myleaner.
- Free-space overwriting cannot guarantee physical erasure on flash/SSD.
- Version grouping is heuristic; verify older versions before deletion.
- All application file analysis runs locally.

## Build and tests

Windows: `dotnet publish windows/Myleaner.csproj -c Release -r win-x64 --self-contained true -o out`

Android: JDK 17, Android SDK 35, Gradle 8.9:
`gradle -p android assembleDebug`. Local debug builds use a local signing key.
Public Android packages are non-debuggable Release builds. Official signing configuration is described in [ANDROID_SIGNING.md](docs/ANDROID_SIGNING.md).

GitHub Actions runs layout tests, native Windows tests and Android emulator tests.
Test releases are not production security certifications.

## Security and privacy

See [SECURITY.md](SECURITY.md), [PRIVACY.md](PRIVACY.md), and [CONTRIBUTING.md](CONTRIBUTING.md). Test releases are not a guarantee of safe deletion; keep independent backups. Do not uninstall Android while quarantine contains files: new quarantine entries are stored privately and are removed by uninstalling or clearing app data. Legacy entries remain accessible for restoration.

## License

Original Myleaner code and documentation: [MIT](LICENSE).
Third-party components retain their own licenses; see
[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

[Implementation plan and safety criteria](docs/IMPLEMENTATION_PLAN.md).
