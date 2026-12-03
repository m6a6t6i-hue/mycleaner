# Changelog

## 0.5.6

- Windows recovery: without administrator rights the recovery page explains why and offers "Restart as administrator"; Mylean restarts elevated directly on the recovery page (separate WebView profile for the elevated instance). Previously every scan failed with a raw "access denied" error.
- Recovery errors are shown once, in plain language (no access, BitLocker, unknown file system), with technical details folded away. Repeated attempts no longer stack error banners.

## 0.5.5

- Android: when one copy is in a folder Mylean does not clean (WhatsApp, Telegram, Android/media, Bluetooth), that copy is kept and the duplicate in Download/Documents/DCIM/... is removed. Previously the whole group stayed on disk. Hidden folders, Android/.Trash and Android/data are never used as the kept copy.
- Duplicate rows that remove nothing now say why (older version, excluded, location) instead of a disabled checkbox and 0 B. The row title is the file that will be removed.

- Older versions are planned for removal automatically; the newest version in each family is kept (highest version number, otherwise the most recently modified file). Every decision can still be changed per file.
- Windows: older versions are moved to the Recycle Bin instead of being deleted permanently. Windows asks before permanently deleting a file that does not fit in the bin.
- Shared name family (`familyKey`) in the Windows and Android engines: revisions are recognized after dropping numbers and version, stage and copy markers (for example `Raport.docx`, `Raport v2.docx`, `Raport poprawiony.docx`, `Raport - Kopia.docx`). The engines re-check the family before removal.
- New stage markers: old/stara/poprzednia (older) and poprawiona/nowa/latest/updated (newer than an unmarked file).
- Ambiguous families no longer stay unresolved; the most recently modified file is kept.

## 0.5.2

- Compact cleanup confirmation, explicit operation types, optional details, consistent actions and concise safety warnings.
- Remove redundant diagnostic scroll shortcut and unrelated file picker/compare shortcuts from storage and cleanup overviews. Preserve comparison in file/version details.

## 0.5.1

- Compact duplicate rows with selection checkbox and direct group navigation; readable retained location.
- Standard scan buttons; no minimize-scan control; centered stop; cancelled scan returns to its origin after acknowledgement.
- Full-width wipe progress map, simplified metrics and single primary percentage; consistent green storage bars.
- Hide successful temporary-file cleanup messages and misleading relative benchmark bars; keep errors and cached-read caveat.

## 0.5.0

- Shared neutral green visual system, flat circular cleanup action, compact home, desktop workspace and diagnostic-only device telemetry.
- Single cleanup plan includes selected screenshots as a distinct move-to-trash stage after existing deletions; never counts screenshot bytes as freed space. Android confirmation remains mandatory. If interrupted, the screenshot stage is not replayed automatically.
- Different file revisions require explicit per-file deletion or quarantine choices; trash and screenshots are opt-in. Identical-copy checks and native safety checks retained.
- Disk map prioritizes file types, with folder navigation available; visual regression checks updated.

## 0.4.3

- Restore the circular green cleanup button in the main menu with a continuous breathing halo, rotating light ring, sheen sweep and press feedback. Preserve the hit target and reduced-motion accessibility.
- Regression checks for both Android and Windows home layouts and cleanup history states.

## 0.4.2

- Integrate supplied six vector animations in both platform builds, with static reduced-motion frames, localized scan button labels and phase-specific operation art. Retain the main circular cleanup control and real progress metrics.
- Fix recovery destination validation: exclude previously recovered directories only during searching, not when creating output.
- Build-time SVG embedding uses the existing data-only content security policy, no network or new dependencies.

## 0.4.1

- Extend shared read-only carver with GIF, static WebP, and conservative non-fragmented MP4/MOV candidate detection (explicit atom sizes, track metadata and chunk offsets inside media data). No full decoding or guarantee of original deletion. Applies to accessible cache containers and RAW image scanning.
- Preview GIF/WebP images, correct MIME types on export; test exact extracted bytes and rejection of malformed records.

## 0.4.0

- Android: explicit read-only search for embedded JPEG, PNG and WAV in accessible cache/container files. Separate thumbnail/embedded labels, hash deduplication, bounded scan, verified extraction on demand and image preview. No claim of deleted originals.
- Search for hidden .trashed-* files in shared storage, separate from MediaStore-confirmed trash. Never rename or delete sources.
- RAW image recovery remains available; direct USB sector access and proactive backups are not part of this release.

## 0.3.4

- Main cleanup orb starts scanning immediately (Windows opens the folder selector); existing results reopen without discarding selections.
- Rename disk cleaning to free-space overwrite throughout navigation, with a description of its actual purpose. Permanent deletion still requires confirmation.
- Regression checks for direct scan invocation and both languages.

## 0.3.3

- Flat uniform borders including keep/decision cards; clear recovery amounts and compact trash list, largest first, with exact selection total.
- All identical copies shown in the Copies section, including copies of versioned files; no hidden second list.
- Moving screenshots to trash updates the native scan snapshot, remaps remaining file IDs and refreshes the trash without scanning the entire device. Changed copy groups are conservatively excluded from automatic deletion.

## 0.3.2

- Android disk map starts at the real mounted volume root, showing DCIM, Download and Pictures immediately. Separate volume selection, compact parent navigation and unchanged original file paths.

## 0.3.1

- Flat borders and neutral scan completion with skipped-item counts; system locations excluded without treating them as failures.
- Custom file/folder exclusions from Settings, including device browsing, manual paths and removal. Android trash respects the same rules.
- Existing history remains readable; actual errors are distinct from successful scans with skips.

## 0.3.0 (development)

- Non-debuggable signed Android release artifact; emulator smoke test runs the signed package when configured.
- Private storage for new Android quarantine entries; existing shared-storage entries remain restorable. Restore before uninstalling or clearing app data.
- Restrict WebView navigation, network access and native message sources.
- Pinned CI actions, secret-history scan, CodeQL, Dependabot and open-source documentation.
- Existing cleanup verification, incremental scanning and screenshot gallery retained.

## 0.2.58

- Plain-language cleanup UI and screenshot age filter.
- Incremental scanning on Android and Windows, safe file exclusions, and screenshot previews.
