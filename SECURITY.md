# Security policy

## Supported versions

Only the latest successfully tested release is supported. All older prereleases are unsupported and may have weaker data-loss safeguards. Do not use them for real data.

## Reporting a vulnerability

Use GitHub's private vulnerability reporting on this repository when available. Otherwise contact the maintainer through the [MyAppz support page](https://myappz.kanik.dev/). Do not publish private file contents, signing material, access tokens, or an active exploit in a public issue. Include version, platform, minimal synthetic reproduction and expected versus actual behaviour.

## Safety boundaries

Mylean can permanently delete user files. Maintain independent backups. Duplicate deletion verifies identities and file contents; version grouping is heuristic. File changes between verification and deletion cannot be completely ruled out on all Android filesystems. SSD/flash overwriting does not guarantee physical erasure. Test builds and static analysis are not certifications.

New Android quarantine entries are private to the app. Uninstalling or clearing app data removes them: restore or independently back them up first. Older shared-storage entries can be restored but are not protected from other apps with broad storage access.
