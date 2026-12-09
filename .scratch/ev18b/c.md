<!-- arena-ui-evidence -->
## 模拟器截图自动回传

运行：48241752537；提交：d1bdc5219c47f72857546f3f35c2d277721a4883
截图分块清单 Git blob：`0d4d6fcb5837534128b35aefa0fcca8a32e25e79`（未提交到分支，可能被清理）

完整 ZIP：89112544 字节；SHA-256 `ea1b0e9e3b98e4398763bae837bad652d40b36c9d650625c4a00d62c295decc7`。
按顺序获取以下 Git blobs 并拼接为 ZIP，使用 SHA-256 校验：
```bash
test ! -e ui-evidence.zip || { echo "ui-evidence.zip already exists"; exit 1; }
touch ui-evidence.zip
git fetch origin 066e3619779afa0e1bd16e158630f0f1ddb953cf && git cat-file blob 066e3619779afa0e1bd16e158630f0f1ddb953cf >> ui-evidence.zip
git fetch origin e65da075e1c79db72e35f5a4a40c6df1c4f58af2 && git cat-file blob e65da075e1c79db72e35f5a4a40c6df1c4f58af2 >> ui-evidence.zip
git fetch origin 84c55b4b4c19b2f1d30ec2994c0969fc4810e19e && git cat-file blob 84c55b4b4c19b2f1d30ec2994c0969fc4810e19e >> ui-evidence.zip
git fetch origin be29f24277b959f3f12bc765cffc95408ec2f38b && git cat-file blob be29f24277b959f3f12bc765cffc95408ec2f38b >> ui-evidence.zip
git fetch origin f971663853e93ce64e8e29a5f78f1e3461fa4585 && git cat-file blob f971663853e93ce64e8e29a5f78f1e3461fa4585 >> ui-evidence.zip
git fetch origin 3053f32ab7ddc8b8d827dea1ffd0cbebc31f86d6 && git cat-file blob 3053f32ab7ddc8b8d827dea1ffd0cbebc31f86d6 >> ui-evidence.zip
git fetch origin e07eceba7336609b62e46f5d24a92462591b60a2 && git cat-file blob e07eceba7336609b62e46f5d24a92462591b60a2 >> ui-evidence.zip
git fetch origin 48712f202b64ff326d2416d5cd41fbc311d19612 && git cat-file blob 48712f202b64ff326d2416d5cd41fbc311d19612 >> ui-evidence.zip
git fetch origin 4b1cd4f9534584b6e9b2a609fd42cb4b22ee8673 && git cat-file blob 4b1cd4f9534584b6e9b2a609fd42cb4b22ee8673 >> ui-evidence.zip
git fetch origin 18355df66edb26996e5e8487d8870a3021ae4b89 && git cat-file blob 18355df66edb26996e5e8487d8870a3021ae4b89 >> ui-evidence.zip
git fetch origin a02d4f04668f9d4a4e99a62098cb63c75992b8dc && git cat-file blob a02d4f04668f9d4a4e99a62098cb63c75992b8dc >> ui-evidence.zip
git fetch origin 876d8154c125293fe0e591fab91acb54ada58cb1 && git cat-file blob 876d8154c125293fe0e591fab91acb54ada58cb1 >> ui-evidence.zip
git fetch origin 7f89d67a8fee4e0ca41bbaec0a4975e9f26500b7 && git cat-file blob 7f89d67a8fee4e0ca41bbaec0a4975e9f26500b7 >> ui-evidence.zip
git fetch origin 4298568185cf2a709063a56d9416759f7873134d && git cat-file blob 4298568185cf2a709063a56d9416759f7873134d >> ui-evidence.zip
git fetch origin 811186199c3df69827e4c7bc86cff06490e94c9c && git cat-file blob 811186199c3df69827e4c7bc86cff06490e94c9c >> ui-evidence.zip
git fetch origin 7ba53542a00c177101a9ca4f5da4c7c4900af436 && git cat-file blob 7ba53542a00c177101a9ca4f5da4c7c4900af436 >> ui-evidence.zip
git fetch origin 45d7b0a555def88989c31f15299da4569d42f050 && git cat-file blob 45d7b0a555def88989c31f15299da4569d42f050 >> ui-evidence.zip
git fetch origin b8a1a132d95faabfc075c7e76c0823280266adec && git cat-file blob b8a1a132d95faabfc075c7e76c0823280266adec >> ui-evidence.zip
git fetch origin f57d7dc53b3ee2245d8c0c5f4246b7901747abce && git cat-file blob f57d7dc53b3ee2245d8c0c5f4246b7901747abce >> ui-evidence.zip
git fetch origin 2745637e94324b7dda39426cc9426ed0f4e31730 && git cat-file blob 2745637e94324b7dda39426cc9426ed0f4e31730 >> ui-evidence.zip
git fetch origin 70cc5cdab522b79e47c82c637e038813a2f9ec9f && git cat-file blob 70cc5cdab522b79e47c82c637e038813a2f9ec9f >> ui-evidence.zip
git fetch origin ce8f86143ab4acaf692292a36f630ae506eaa5aa && git cat-file blob ce8f86143ab4acaf692292a36f630ae506eaa5aa >> ui-evidence.zip
echo 'ea1b0e9e3b98e4398763bae837bad652d40b36c9d650625c4a00d62c295decc7  ui-evidence.zip' | sha256sum -c -
```

APK Git blob：`e1220dad70cfbf24212968ec68e1dd051f34ebb4`（debug，未提交到分支，可能被清理）
APK 来源：`d1bdc5219c47f72857546f3f35c2d277721a4883`；包名：`org.lineageos.glimpse.dev`；versionCode：`705`；versionName：`20261209.705`
APK SHA-256：`c2a75bf955122188787e0ac6077e37f74b99b1c348da3a1d0c656a0d2e292a16`；签名证书 SHA-256：`17b746692fa500ba6b133a9c7ce53787bbd0ca571c02d0d91aa47124ed258686`

覆盖安装如遇签名或版本冲突，请停止；不要卸载或清除数据。

| Job | 状态 |
|---|---|
| screenshots (baseline, dark) | failure |
| screenshots (candidate, light) | failure |
| screenshots (candidate, dark) | failure |
| screenshots (baseline, light) | success |
| lint | success |

### 失败日志末尾（过滤摘要）
**screenshots (baseline, dark)**
```
Caused by: org.gradle.internal.resolve.ModuleVersionResolveException: Could not resolve org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.7.1.
Caused by: org.gradle.api.resources.ResourceException: Could not get resource '[url]
Caused by: org.gradle.internal.resource.transport.http.HttpErrorStatusCodeException: Could not GET '[url] Received status code 429 from server: Too Many Requests
Caused by: org.gradle.internal.resolve.ModuleVersionResolveException: Repository MavenRepo is disabled due to earlier error below:
Caused by: org.gradle.internal.resolve.ModuleVersionResolveException: Could not resolve org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.7.1.
Caused by: org.gradle.api.resources.ResourceException: Could not get resource '[url]
Caused by: org.gradle.internal.resource.transport.http.HttpErrorStatusCodeException: Could not GET '[url] Received status code 429 from server: Too Many Requests
Caused by: org.gradle.internal.resolve.ModuleVersionResolveException: Repository MavenRepo is disabled due to earlier error below:
Caused by: org.gradle.internal.resolve.ModuleVersionResolveException: Could not resolve org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.7.1.
Caused by: org.gradle.api.resources.ResourceException: Could not get resource '[url]
Caused by: org.gradle.internal.resource.transport.http.HttpErrorStatusCodeException: Could not GET '[url] Received status code 429 from server: Too Many Requests
Caused by: org.gradle.internal.resolve.ModuleVersionResolveException: Repository MavenRepo is disabled due to earlier error below:
Caused by: org.gradle.internal.resolve.ModuleVersionResolveException: Could not resolve org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.7.1.
Caused by: org.gradle.api.resources.ResourceException: Could not get resource '[url]
Caused by: org.gradle.internal.resource.transport.http.HttpErrorStatusCodeException: Could not GET '[url] Received status code 429 from server: Too Many Requests
Screenshot collection from emulator failed.
```
**screenshots (candidate, light)**
```
java.lang.AssertionError: all photos: picked a fixture photo
java.lang.AssertionError: Last photo is covered by collapsed sheet
java.lang.AssertionError: java.lang.AssertionError: all photos: picked a fixture photo
java.lang.AssertionError: all photos: picked a fixture photo
java.lang.AssertionError: java.lang.AssertionError: Last photo is covered by collapsed sheet
java.lang.AssertionError: Last photo is covered by collapsed sheet
> Task :app:connectedDebugAndroidTest FAILED
FAILURE: Build failed with an exception.
* What went wrong:
Caused by: org.gradle.api.GradleException: There were failing tests. See the report at: [url]
```
**screenshots (candidate, dark)**
```
java.lang.AssertionError: all photos: picked a fixture photo
java.lang.AssertionError: Last photo is covered by collapsed sheet
java.lang.AssertionError: java.lang.AssertionError: all photos: picked a fixture photo
java.lang.AssertionError: all photos: picked a fixture photo
java.lang.AssertionError: java.lang.AssertionError: Last photo is covered by collapsed sheet
java.lang.AssertionError: Last photo is covered by collapsed sheet
> Task :app:connectedDebugAndroidTest FAILED
FAILURE: Build failed with an exception.
* What went wrong:
Caused by: org.gradle.api.GradleException: There were failing tests. See the report at: [url]
```

### lint errors
无。

### bounds 自动检查（候选，不是验收结论）
分析 154/182 个界面；小于 48dp 的可点击 bounds 候选 12 个；同级或非祖先可点击 bounds 重叠候选 11 个。
XML 无法可靠证明文字截断、TouchDelegate 实际点击范围或画布遮挡；明细在 `bounds-report.json`，需逐图复核。

### 压缩包内路径
`ui-baseline-light/`、`ui-baseline-dark/`、`ui-candidate-light/`、`ui-candidate-dark/`：各含状态 PNG、XML 和模拟器配置。
`bounds-report.json`、`job-status.json`、`lint-errors.json`：自动诊断。

baseline 使用 772071a（本轮修改前）；拼图按实际色面亮度验证浅/深色，标注页面沿用媒体查看器深色主题。
这些是合成素材的模拟器截图，不代表手机 MCP 真机验收。

