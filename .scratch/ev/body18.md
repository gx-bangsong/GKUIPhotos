<!-- arena-ui-evidence -->
## 模拟器截图自动回传

运行：48109928523；提交：cb3120f5f5e5803e1aae8405acd22d7687e389ec
截图分块清单 Git blob：`d3efb716c41a9c37c49daafd62e94a6f233aa787`（未提交到分支，可能被清理）

完整 ZIP：90115872 字节；SHA-256 `e89b4c0ef32183ea5e4f55e50cb9b8a8b2ef25970fa03bbd9351f500e5707476`。
按顺序获取以下 Git blobs 并拼接为 ZIP，使用 SHA-256 校验：
```bash
test ! -e ui-evidence.zip || { echo "ui-evidence.zip already exists"; exit 1; }
touch ui-evidence.zip
git fetch origin edcdfbf5a54e57696d6c9af1ce100e947fcb2cac && git cat-file blob edcdfbf5a54e57696d6c9af1ce100e947fcb2cac >> ui-evidence.zip
git fetch origin f13d1f851bb7a340baa7b508e9cb59941641d7c6 && git cat-file blob f13d1f851bb7a340baa7b508e9cb59941641d7c6 >> ui-evidence.zip
git fetch origin c408527328ed62e3718acfe58fc326d39e8eb9a3 && git cat-file blob c408527328ed62e3718acfe58fc326d39e8eb9a3 >> ui-evidence.zip
git fetch origin 5ae15c5a0e094afafbe33dbcd7d14c2363732363 && git cat-file blob 5ae15c5a0e094afafbe33dbcd7d14c2363732363 >> ui-evidence.zip
git fetch origin 785f32f76be1cb61c3627f4c18fd82a27bb7f00b && git cat-file blob 785f32f76be1cb61c3627f4c18fd82a27bb7f00b >> ui-evidence.zip
git fetch origin 23bfd4d3c049bacbf73a1c82f5abab214b06b07f && git cat-file blob 23bfd4d3c049bacbf73a1c82f5abab214b06b07f >> ui-evidence.zip
git fetch origin 2c7a110ae2b7d55c3d391fbded929fd0f7151d60 && git cat-file blob 2c7a110ae2b7d55c3d391fbded929fd0f7151d60 >> ui-evidence.zip
git fetch origin 694a232776060315077e9172dfedea2da8bae8a7 && git cat-file blob 694a232776060315077e9172dfedea2da8bae8a7 >> ui-evidence.zip
git fetch origin f83cea229ed11556faf359858213ae5527341e74 && git cat-file blob f83cea229ed11556faf359858213ae5527341e74 >> ui-evidence.zip
git fetch origin a6b2a34a14d8dd359da1f7bfccc44409fcd54d8d && git cat-file blob a6b2a34a14d8dd359da1f7bfccc44409fcd54d8d >> ui-evidence.zip
git fetch origin 5da8b587aa3af03253be5f83057276ad7dbad273 && git cat-file blob 5da8b587aa3af03253be5f83057276ad7dbad273 >> ui-evidence.zip
git fetch origin c370e20f3dd919529dda98a0042a3ec6f908358a && git cat-file blob c370e20f3dd919529dda98a0042a3ec6f908358a >> ui-evidence.zip
git fetch origin 2fb4f5159f227dc9eae8ca36bd8e8e933546985c && git cat-file blob 2fb4f5159f227dc9eae8ca36bd8e8e933546985c >> ui-evidence.zip
git fetch origin b6199cb78f25862d7554a89b2823f45209ef9cb8 && git cat-file blob b6199cb78f25862d7554a89b2823f45209ef9cb8 >> ui-evidence.zip
git fetch origin 5f2cd953b074a2f5e7b49391b03050791505f2b8 && git cat-file blob 5f2cd953b074a2f5e7b49391b03050791505f2b8 >> ui-evidence.zip
git fetch origin 9948eb7ebde93335aa6d2f27ee095b4ac8e1ce16 && git cat-file blob 9948eb7ebde93335aa6d2f27ee095b4ac8e1ce16 >> ui-evidence.zip
git fetch origin c3fdc83142326c98f3120147e8d5580388b098a2 && git cat-file blob c3fdc83142326c98f3120147e8d5580388b098a2 >> ui-evidence.zip
git fetch origin eee3c846eaa70301a4a2d2233e023c1fc1d80df5 && git cat-file blob eee3c846eaa70301a4a2d2233e023c1fc1d80df5 >> ui-evidence.zip
git fetch origin 21f544a566fe05f0d492615a1153db4a513ab231 && git cat-file blob 21f544a566fe05f0d492615a1153db4a513ab231 >> ui-evidence.zip
git fetch origin 22e44ac0d0c992fc96420d20b60cef1009dd734b && git cat-file blob 22e44ac0d0c992fc96420d20b60cef1009dd734b >> ui-evidence.zip
git fetch origin 345b64afaddb22cdc7e285262537f2ed7419c207 && git cat-file blob 345b64afaddb22cdc7e285262537f2ed7419c207 >> ui-evidence.zip
git fetch origin 8addfb0c9e33ac6efc78df7d6d0ace45057651fa && git cat-file blob 8addfb0c9e33ac6efc78df7d6d0ace45057651fa >> ui-evidence.zip
echo 'e89b4c0ef32183ea5e4f55e50cb9b8a8b2ef25970fa03bbd9351f500e5707476  ui-evidence.zip' | sha256sum -c -
```

APK Git blob：`493a2583a27787e3069f9150fe3cdf510253e67e`（debug，未提交到分支，可能被清理）
APK 来源：`cb3120f5f5e5803e1aae8405acd22d7687e389ec`；包名：`org.lineageos.glimpse.dev`；versionCode：`698`；versionName：`20261208.698`
APK SHA-256：`0d85d47f87d5f1a5d008881a4ade09f36ac92f9b4dd6672a7ae8c314c088e9be`；签名证书 SHA-256：`b6b555c80f4dd64accdace9087a305acc20983852f8ff2506bc99189a2c7084a`

覆盖安装如遇签名或版本冲突，请停止；不要卸载或清除数据。

| Job | 状态 |
|---|---|
| lint | success |
| screenshots (candidate, light) | success |
| screenshots (baseline, light) | success |
| screenshots (baseline, dark) | success |
| screenshots (candidate, dark) | success |

### 失败日志末尾（过滤摘要）
无失败 job。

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

