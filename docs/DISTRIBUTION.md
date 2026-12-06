# 发行版与安装身份 (Distributions and install identities)

This repository builds two **distributions** (see `GLOSSARY.md`) from the same source tree. Both
are first-party builds of this code, signed with the same **GKUI release key**. Neither is a
stealth or detection-resistant build: a package name is visible to the system, to other apps and
to anyone who inspects the APK. Decision record: `docs/adr/0001-standalone-distribution.md`.

| Distribution | Release applicationId | Debug applicationId | Purpose |
|---|---|---|---|
| `legacy` (default) | `org.lineageos.glimpse` | `org.lineageos.glimpse.dev` | Replaces the LineageOS stock gallery (GKUI-Pack). Existing update path. |
| `standalone` | `io.github.gxbangsong.gkuiphotos` | `io.github.gxbangsong.gkuiphotos.dev` | Second install that coexists with `legacy`. |

The source namespace (`org.lineageos.glimpse`), the R class, the class names, the app name and
icon, and the upstream copyright and license notices are the same in both. Only the install
identity and the APK file name change.

## 构建 (Building)

The distribution is a Gradle property. Anything other than `legacy` or `standalone` fails the
configuration.

```sh
./gradlew assembleDebug                                   # app/build/outputs/apk/debug/app-debug.apk
./gradlew -Pdistribution=standalone assembleDebug         # app/build/outputs/apk/debug/app-standalone-debug.apk
./gradlew assembleRelease                                 # app/build/outputs/apk/release/app-release.apk
./gradlew -Pdistribution=standalone assembleRelease       # app/build/outputs/apk/release/app-standalone-release.apk
./gradlew app:generateBp                                  # Android.bp, legacy identity only
```

`legacy` file names are unchanged because CI, the screenshot workflow and `scripts/ci-build.sh`
read them. `standalone` APKs get their own file name, so building one distribution does not
replace the other's APK.

## 签名 (Signing)

Unchanged from `docs/BUILD.md` and `AGENTS.md` §4, for both distributions:

- Release signing comes only from `KEYSTORE_FILE`, `KEYSTORE_PASS`, `KEY_ALIAS`, `KEY_PASS`.
- Without them a local release build is **unsigned**; it never falls back to the debug key.
  CI refuses release builds without them.
- Both distributions must be signed by the certificate in `release-signer.sha256`.
- Same key, different applicationIds: the two are still separate apps and install side by side.
  Each distribution is updated only by a newer build of the same distribution.

## 发布 (Release)

`scripts/ci-build.sh` builds both distributions, then gates each APK: exact applicationId, no
`.dev`/`.debug`, not debuggable, valid version, exactly one signer equal to
`release-signer.sha256`. The two must agree on versionCode, versionName and signer. **If either
distribution fails, nothing is published.** The monotonic versionCode gate keeps reading the
previous release's `build-info.json`.

| File | Distribution |
|---|---|
| `Glimpse-<versionName>.apk`, `.sha256`, `build-info.json` | `legacy` (names unchanged) |
| `Glimpse-standalone-<versionName>.apk`, `.sha256`, `build-info-standalone.json` | `standalone` |

`build-info-standalone.json` uses the same field names as `build-info.json`.

## standalone 不继承的内容 (What does not carry over)

A different applicationId is a different app. Android keeps each app's private data separate,
so installing `standalone` gives it nothing from `legacy`, and the reverse is also true. No
import is provided.

- Settings and the privacy PIN.
- Custom crop ratios, markup colours, fonts, stickers and mosaic patterns, ID-photo presets,
  and smart-album rules.
- **私密相册 (Locked album) and 证件夹 (ID folder).** Locked-album items are removed from the
  shared media library and kept only in the installed app's private storage; ID-folder photos
  are stored there too. `standalone` cannot see `legacy`'s, and **uninstalling an app (or
  clearing its data) deletes its locked album and ID folder for good.** Before uninstalling,
  move locked-album items back to the public album and save any ID-folder photos you need.

Photos and videos in the shared media library are visible to both distributions.

## 运行时差异 (Runtime differences)

| Place | Status |
|---|---|
| System gallery role | The RRO `rro_overlays/GlimpseFrameworksBaseOverlay` names `org.lineageos.glimpse`, so only `legacy` can be the system gallery. `standalone` is an ordinary app. |
| Trash, delete, favourite, overwrite | Both use MediaStore confirmation requests. With the "Media management" special access (`MANAGE_MEDIA`, which the app already asks for and any package can be granted) they skip the confirmation dialog. Without it, `standalone` shows the system dialog for media other apps own. |
| Locked album ownership check | Compares `OWNER_PACKAGE_NAME` with the installed package, so it is scoped to the installed distribution. |
| FileProvider | Authority is `${applicationId}.fileprovider`, so it follows the installed identity. |
| PiP play/pause broadcasts | Sent with `setPackage(packageName)` to a non-exported receiver; the two installs do not cross-talk. |
| Image/video viewer and picker intents | Both distributions register them, so Android may offer both in its chooser. |
| `Android.bp` (AOSP) | Generated from the `legacy` identity only. |

## 验证状态 (Verification status)

- CI (`.github/workflows/build/action.yml`) builds the standalone debug APK and checks with
  `aapt2` that `app-debug.apk` is `org.lineageos.glimpse.dev`, that `app-standalone-debug.apk`
  is `io.github.gxbangsong.gkuiphotos.dev`, that no provider authority contains `lineageos`, and
  that an unknown `-Pdistribution` value is rejected. It uploads `app-standalone-debug.apk`
  (kept for one day).
- The standalone **release** identity is checked only by `scripts/ci-build.sh` during a release,
  because CI cannot build release APKs without the production secrets.
- **Not verified on a device:** installing both distributions side by side, launch, viewer,
  editors, locked album, ID folder, wallpaper, picker, and the legacy-to-legacy update path.
- The screenshot workflow does not test `standalone`.
