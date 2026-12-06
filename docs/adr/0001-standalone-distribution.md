# A second, coexisting install identity built from the same source

GKUI Photos needs an install that can sit next to the stock-replacing app, so we added a
**standalone** distribution with applicationId `io.github.gxbangsong.gkuiphotos`, chosen with
`-Pdistribution=standalone` and signed with the same GKUI release key. The **legacy**
distribution keeps `org.lineageos.glimpse`, its release file names and its update path, because
GKUI-Pack replaces the LineageOS gallery by that package name. A published applicationId can
never change without stranding its users, so this name is permanent.

## Considered Options

- **Gradle productFlavors.** Rejected: task and output names become `assembleLegacyRelease`
  and `app-legacy-release.apk`, which breaks `ci-build.sh`, the build action and the screenshot
  workflow for no gain. The closed Gradle property keeps every legacy name as it was, the same
  approach GKUIRecorder uses.
- **Renaming legacy release assets to `Glimpse-legacy-*`, as GKUIRecorder did.** Rejected: the
  monotonic versionCode gate compares against the previous release's `build-info.json`, so
  renaming it would silently skip that gate on the next release.
- **A separate key for standalone.** Rejected: one publisher identity, one secret set, and one
  fingerprint gate. Different applicationIds already keep the two installs apart.

## Consequences

- The two distributions share no private data (settings, 私密相册 locked album, 证件夹 ID
  folder, custom assets). Uninstalling legacy deletes its locked album and ID folder. No import
  is provided (`docs/DISTRIBUTION.md`).
- Only legacy can hold the system gallery role, through the existing RRO.
- A release publishes only if both distributions pass every gate.
