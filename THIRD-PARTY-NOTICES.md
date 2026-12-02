# Third-party software notices

The MIT license in LICENSE applies to the original Myleaner software and
documentation, not to third-party components. Copyright and license terms
of third-party components remain unchanged.

## Windows distribution

- Microsoft .NET 8 / Windows Desktop (WinForms): upstream source under MIT,
  with third-party notices and applicable Microsoft binary distribution terms.
  https://github.com/dotnet/runtime
  https://github.com/dotnet/winforms
  https://github.com/dotnet/core/blob/main/license-information.md
- Microsoft.Web.WebView2 SDK 1.0.2903.40: Microsoft software license terms.
  https://www.nuget.org/packages/Microsoft.Web.WebView2/1.0.2903.40
  The WebView2 Runtime is separately installed and retains its own terms.
  https://learn.microsoft.com/en-us/microsoft-edge/webview2/concepts/distribution

Preserve the actual license and notice files from the exact distributed NuGet
runtime packs and WebView2 SDK alongside the Windows distribution. Do not
replace those terms with the Myleaner MIT license.

## External recovery tools (installed from upstream)

- TestDisk / PhotoRec: GPL-2.0-or-later.
  https://www.cgsecurity.org/wiki/PhotoRec
  https://github.com/cgsecurity/testdisk
- The Sleuth Kit: multiple licenses, including IBM Public License and Common
  Public License for core components; standalone GNU strings under GPL-2.0.
  https://www.sleuthkit.org/sleuthkit/licenses.php
  https://github.com/sleuthkit/sleuthkit

Mylean's Windows installer downloads the complete official upstream archives (The Sleuth Kit 4.15.0 Windows binaries and TestDisk/PhotoRec 7.2 x64) directly from their publishers, verifies pinned SHA-256 values and installs them as separate command-line processes. The installer does not redistribute their executables, link their libraries or modify their code. Their original archive license files remain installed with them. Source code is available from the upstream projects linked above. Internet access is required during setup.

## Android and build tools

Android platform APIs and the device WebView implementation are supplied by
the operating system; Myleaner does not redistribute a browser engine.
Android Gradle Plugin, Gradle, JDK, Playwright and FFmpeg are used for building
or testing. They are not bundled with Myleaner. Their own licenses still apply.
https://developer.android.com/studio/terms
https://github.com/gradle/gradle
https://github.com/microsoft/playwright
https://ffmpeg.org/legal.html

This inventory describes the current dependency architecture. It is not a
claim that every historical commit or asset has been independently audited.
