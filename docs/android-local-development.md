# Android Local Development

This checkout is configured to build RetroArch locally and deploy the AArch64 debug APK to the Android 6.0.1 test device.

## Verified baseline

- Source revision: `c0162bb`
- Java: 21.0.5
- Gradle wrapper: 9.3.1
- Android SDK: 36
- Android Build Tools: 36.0.0
- Android NDK: 29.0.14206865
- APK flavor: `aarch64Debug`
- Application ID: `com.retroarch.aarch64`
- Minimum/target SDK: 21/36
- Native ABIs in APK: `arm64-v8a`, `x86_64`
- Test device: `d5b6ea30`, API 23, `arm64-v8a`

`pkg/android/phoenix/local.properties` contains the machine-specific SDK path and is ignored by Git.

## Build

From the repository root:

```powershell
Set-Location pkg\android\phoenix
.\gradlew.bat assembleAarch64Debug
```

The generated APK is:

```text
pkg/android/phoenix/build/outputs/apk/aarch64/debug/phoenix-aarch64-debug.apk
```

Inspect the manifest and packaged native libraries:

```powershell
$apk = 'pkg\android\phoenix\build\outputs\apk\aarch64\debug\phoenix-aarch64-debug.apk'
& "$env:ANDROID_SDK_ROOT\build-tools\36.0.0\aapt2.exe" dump badging $apk
jar tf $apk | Select-String '^lib/(arm64-v8a|x86_64|armeabi-v7a|x86)/'
```

The installed command-line tools use an older flat directory layout. Its `apkanalyzer.bat` cannot locate the SDK build tools, so use the verified `aapt2` command above for APK manifest inspection.

## Chinese menu font

RetroArch loads Simplified and Traditional Chinese menu glyphs from this Android asset path:

```text
pkg/android/phoenix/assets/pkg/chinese-fallback-font.ttf
```

The current local build uses Alibaba PuHuiTi 2.0 55 Regular from:

```text
<path-to-font>/Alibaba-PuHuiTi-2-55-Regular.ttf
```

Verified source and destination properties:

```text
Font family: 阿里巴巴普惠体 2.0 55 Regular
Size: 8449680 bytes
SHA-256: A22AD467D9D6B4C9A0B2E033927ED41592743C987546A7397215CE96B850743B
```

Recreate the local asset when needed:

```powershell
New-Item -ItemType Directory -Force -Path 'pkg\android\phoenix\assets\pkg'
Copy-Item -Force -LiteralPath '<path-to-font>\Alibaba-PuHuiTi-2-55-Regular.ttf' -Destination 'pkg\android\phoenix\assets\pkg\chinese-fallback-font.ttf'
```

Upstream ignores `pkg/android/phoenix/assets/`, so this font is packaged into local APKs but is not published through the Git fork. The local source did not include an Alibaba font redistribution notice; do not remove the ignore rule or commit the TTF unless the repository has a license that explicitly permits redistributing the font. Developers on another machine must provide a properly licensed CJK TTF at the same destination or use the official `libretro/retroarch-assets` Chinese fallback font.

`UserPreferences.updateConfigFile()` copies this one bundled asset from the APK into the private runtime path `assets/pkg/chinese-fallback-font.ttf` whenever the application version changes or the destination is missing/empty. This explicit bootstrap is required on the Android 6.0.1 test device because the generic asynchronous APK asset extraction updates its version marker without materializing the font.

## Bundled test cores

The local AArch64 APK bundles these nine official ARM64 core archives and their matching core-info files:

- Nintendo NES/Famicom: FCEUmm, Nestopia, QuickNES
- Nintendo SNES/Super Famicom: Snes9x, Snes9x 2005, Snes9x 2010
- Arcade: FinalBurn Neo, MAME 2003-Plus, MAME 2010

The source packages are staged under the following Git-ignored paths:

```text
pkg/android/phoenix/assets/cores/*.zip
pkg/android/phoenix/assets/info/*.info
```

The nine compressed archives total 44,561,371 bytes (42.5 MiB). After installation they expand to approximately 180.27 MiB in the application's private `cores` directory. `UserPreferences.updateConfigFile()` extracts the exact declared `.so` from each archive and copies the corresponding `.info` file whenever the APK version changes or a destination is missing/empty. Other locally installed cores are left untouched.

The archives were downloaded from the official Libretro Android ARM64 buildbot. Because the entire Android assets tree is ignored upstream, these binaries are included in local APKs but not pushed to the public fork. Review each core's redistribution license before publishing a binary build or removing the ignore rule.

A future cloud catalog can reuse the same install boundary: download an archive to app-private temporary storage, verify an immutable SHA-256 digest or signature and its declared entry name, then atomically replace the destination core and info files. Do not install a network-delivered archive without integrity verification.

## Bundled touch controls

The local APK includes the official Neo RetroPad runtime overlay from `libretro/common-overlays` commit `d89fb7f05d6573833f717d95ffc85657afee2b72`. It provides auto-rotating portrait and landscape layouts with a digital D-pad, analog stick, ABXY, shoulder buttons, Start/Select, menu, fast-forward, and hide/show controls.

The packaged runtime subtree is:

```text
pkg/android/phoenix/assets/overlays/gamepads/neo-retropad/
```

It contains four presets and the referenced PNG images: 61 files totaling 436,637 bytes. Editable SVG and template sources are intentionally excluded. `assets/overlays/COPYING` contains the CC BY 4.0 license and `assets/overlays/SOURCE.txt` records the source repository and immutable commit.

On application startup, the Android bootstrap copies this fixed asset tree to the private runtime path:

```text
/data/user/0/com.retroarch.aarch64/overlays/gamepads/neo-retropad/
```

The default configuration already enables overlays and selects `gamepads/neo-retropad/neo-retropad.cfg`. Package updates refresh the bundled files; on the same package version, missing or empty files are restored without modifying unrelated overlays or changing the user's selected preset.

## Deploy and launch

```powershell
$adb = "$env:ANDROID_SDK_ROOT\platform-tools\adb.exe"
$apk = 'pkg\android\phoenix\build\outputs\apk\aarch64\debug\phoenix-aarch64-debug.apk'
$device = '<device-serial>'
& $adb -s $device install -r $apk
& $adb -s $device shell am start -W -n com.retroarch.aarch64/com.retroarch.browser.mainmenu.MainMenuActivity
```

Always launch `MainMenuActivity`, even when testing the native menu. It updates the configuration and forwards the required paths before opening `RetroActivityFuture`. Launching `RetroActivityFuture` directly leaves `assets_directory` empty, so RetroArch falls back to its pixel font and Chinese labels appear as `?` even when the APK contains a valid CJK font.

The first launch displays Android's storage permission dialog. Grant it on the device before testing content discovery or core downloads.

## Customization points

Make one category of changes at a time and rebuild/deploy after each category.

| Information | Source | Current behavior |
| --- | --- | --- |
| App display name | `pkg/android/phoenix/build.gradle`, `aarch64` flavor `resValue("string", "app_name", ...)` | `RetroArch (AArch64)` |
| Package ID | `pkg/android/phoenix/build.gradle`, namespace/base ID plus `aarch64.applicationIdSuffix` | `com.retroarch.aarch64` |
| Version name | `pkg/android/phoenix/AndroidManifest.xml` and the Gradle `versionName` expression | Manifest version plus `_GIT` |
| Version code | `pkg/android/phoenix/build.gradle` | Build-time Unix timestamp |
| Manifest metadata and permissions | `pkg/android/phoenix/AndroidManifest.xml`, inside `<application>` or the manifest root as required | Upstream defaults |
| Icons and banners | `pkg/android/phoenix/res` and `pkg/android/phoenix/res64` | Upstream RetroArch artwork |
| Bundled frontend assets/cores | `pkg/android/phoenix/assets` when present | Packaged by the Android asset tasks |
| Release signing | `pkg/android/phoenix/keystore.properties` and `RELEASE_*` Gradle properties | Debug key when release properties are absent |

Changing the package ID creates a separately installable app and avoids signature conflicts with official RetroArch builds. If the package ID must stay `com.retroarch.aarch64`, a locally signed APK cannot update an official APK signed by a different key; uninstalling the official APK would remove its app-local data.

For distributable builds, keep the signing keystore and passwords outside Git, back up the keystore, and use a monotonically increasing stable version code rather than the current timestamp-derived development value.
