<!-- arena-ui-evidence -->
## 模拟器截图自动回传

运行：48244779625；提交：419afcbeb653442b38e7bbda5131d2616d1c2334
截图分块清单 Git blob：`197fad9374364c919f0ed042dacb848a92786d1a`（未提交到分支，可能被清理）

完整 ZIP：94910639 字节；SHA-256 `cee0cb9bf56a3a801c204fce442f29942750494ab455719e4ac740f169ce6176`。
按顺序获取以下 Git blobs 并拼接为 ZIP，使用 SHA-256 校验：
```bash
test ! -e ui-evidence.zip || { echo "ui-evidence.zip already exists"; exit 1; }
touch ui-evidence.zip
git fetch origin 88d240169f44f77a14f72e46f862c2b2fd17a772 && git cat-file blob 88d240169f44f77a14f72e46f862c2b2fd17a772 >> ui-evidence.zip
git fetch origin 173ea740190c70e40315dc102d0aad92369c0cfe && git cat-file blob 173ea740190c70e40315dc102d0aad92369c0cfe >> ui-evidence.zip
git fetch origin e7aff00c751ab95e7e227d3fa08a31b933918902 && git cat-file blob e7aff00c751ab95e7e227d3fa08a31b933918902 >> ui-evidence.zip
git fetch origin 935b21e7310dd489ad003f03ee8a7e5caf896aad && git cat-file blob 935b21e7310dd489ad003f03ee8a7e5caf896aad >> ui-evidence.zip
git fetch origin 25f66812ba43909839682e6d4f74eebca28f491a && git cat-file blob 25f66812ba43909839682e6d4f74eebca28f491a >> ui-evidence.zip
git fetch origin 08ed87889494bf1bbc4d7356f817c182c15314a0 && git cat-file blob 08ed87889494bf1bbc4d7356f817c182c15314a0 >> ui-evidence.zip
git fetch origin e25e7e143ad7778b0ac34fee16a845251ed533a6 && git cat-file blob e25e7e143ad7778b0ac34fee16a845251ed533a6 >> ui-evidence.zip
git fetch origin 8e93435d2be13480c2a42f10f477e0aded7ce186 && git cat-file blob 8e93435d2be13480c2a42f10f477e0aded7ce186 >> ui-evidence.zip
git fetch origin cc0c7cac78a10e0224ba29ffb0340ecf15f3bd52 && git cat-file blob cc0c7cac78a10e0224ba29ffb0340ecf15f3bd52 >> ui-evidence.zip
git fetch origin 46b5fc970f656826396d401f04c0fb5ce0329fa1 && git cat-file blob 46b5fc970f656826396d401f04c0fb5ce0329fa1 >> ui-evidence.zip
git fetch origin ceacac700ee032bb80522ef463026248d01ecd48 && git cat-file blob ceacac700ee032bb80522ef463026248d01ecd48 >> ui-evidence.zip
git fetch origin 7c94395bb320171f105616812f0c478565f9e099 && git cat-file blob 7c94395bb320171f105616812f0c478565f9e099 >> ui-evidence.zip
git fetch origin 15997e7ffb83d657636175f0e03b579b577af01d && git cat-file blob 15997e7ffb83d657636175f0e03b579b577af01d >> ui-evidence.zip
git fetch origin 195478f3c9edfcac3e5cb6ce87a5289e4c05e502 && git cat-file blob 195478f3c9edfcac3e5cb6ce87a5289e4c05e502 >> ui-evidence.zip
git fetch origin fe3c6e28c32685b054d81aff0beb23272a71b609 && git cat-file blob fe3c6e28c32685b054d81aff0beb23272a71b609 >> ui-evidence.zip
git fetch origin eac85d30d9643a89b20ab39fe7c6276f941c444a && git cat-file blob eac85d30d9643a89b20ab39fe7c6276f941c444a >> ui-evidence.zip
git fetch origin bbbce9227dbaaf3afcdfd1ec599b92e3bedbe4e7 && git cat-file blob bbbce9227dbaaf3afcdfd1ec599b92e3bedbe4e7 >> ui-evidence.zip
git fetch origin 1cc4f21775dc30f65232efcc1b27d459eecdd650 && git cat-file blob 1cc4f21775dc30f65232efcc1b27d459eecdd650 >> ui-evidence.zip
git fetch origin bbde20bfaaf7cb58e29b1f4939f8e51084f6980a && git cat-file blob bbde20bfaaf7cb58e29b1f4939f8e51084f6980a >> ui-evidence.zip
git fetch origin 5d323dcf23b64e28b03b0168581f21ab03ca70e8 && git cat-file blob 5d323dcf23b64e28b03b0168581f21ab03ca70e8 >> ui-evidence.zip
git fetch origin 61cf483c8e04787937f80d62e907fdb0e9b65dd7 && git cat-file blob 61cf483c8e04787937f80d62e907fdb0e9b65dd7 >> ui-evidence.zip
git fetch origin 61bb5eb4d8abe1fa5bcf67c063b63e241c30b3ed && git cat-file blob 61bb5eb4d8abe1fa5bcf67c063b63e241c30b3ed >> ui-evidence.zip
git fetch origin 71b3b7e7b9a3a16665b6d1f6e997b1dd5cec049d && git cat-file blob 71b3b7e7b9a3a16665b6d1f6e997b1dd5cec049d >> ui-evidence.zip
echo 'cee0cb9bf56a3a801c204fce442f29942750494ab455719e4ac740f169ce6176  ui-evidence.zip' | sha256sum -c -
```

APK Git blob：`8e9955fd1413e39035db061ae3627cf7216f1821`（debug，未提交到分支，可能被清理）
APK 来源：`419afcbeb653442b38e7bbda5131d2616d1c2334`；包名：`org.lineageos.glimpse.dev`；versionCode：`706`；versionName：`20261209.706`
APK SHA-256：`87fe158f6381b9a98c245351d5433d2bbf73a4d6387813b6096e147b48117574`；签名证书 SHA-256：`773d356220520dc00307a5dfda5fc9902daaa02387c7513cf44520070d5b403d`

覆盖安装如遇签名或版本冲突，请停止；不要卸载或清除数据。

| Job | 状态 |
|---|---|
| lint | success |
| screenshots (baseline, light) | success |
| screenshots (candidate, dark) | failure |
| screenshots (baseline, dark) | success |
| screenshots (candidate, light) | failure |

### 失败日志末尾（过滤摘要）
**screenshots (candidate, dark)**
```
java.lang.AssertionError: Last photo is covered by collapsed sheet
java.lang.AssertionError: java.lang.AssertionError: Last photo is covered by collapsed sheet
java.lang.AssertionError: Last photo is covered by collapsed sheet
> Task :app:connectedDebugAndroidTest FAILED
FAILURE: Build failed with an exception.
* What went wrong:
Caused by: org.gradle.api.GradleException: There were failing tests. See the report at: [url]
```
**screenshots (candidate, light)**
```
java.lang.AssertionError: Last photo is covered by collapsed sheet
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
分析 182/182 个界面；小于 48dp 的可点击 bounds 候选 14 个；同级或非祖先可点击 bounds 重叠候选 22 个。
XML 无法可靠证明文字截断、TouchDelegate 实际点击范围或画布遮挡；明细在 `bounds-report.json`，需逐图复核。

### 压缩包内路径
`ui-baseline-light/`、`ui-baseline-dark/`、`ui-candidate-light/`、`ui-candidate-dark/`：各含状态 PNG、XML 和模拟器配置。
`bounds-report.json`、`job-status.json`、`lint-errors.json`：自动诊断。

baseline 使用 772071a（本轮修改前）；拼图按实际色面亮度验证浅/深色，标注页面沿用媒体查看器深色主题。
这些是合成素材的模拟器截图，不代表手机 MCP 真机验收。

