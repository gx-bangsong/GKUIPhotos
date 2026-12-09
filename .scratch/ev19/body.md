<!-- arena-ui-evidence -->
## 模拟器截图自动回传

运行：48225701609；提交：63468de96254ab70d48c975b8d70489ffbb1d4e6
截图分块清单 Git blob：`31546e87a7d55c608de90e8aee60ad66347afb1d`（未提交到分支，可能被清理）

完整 ZIP：89407632 字节；SHA-256 `d2270e8149ccae64909136b7e80fed8383c3fad059c9a1eee7adfb6243fcbc28`。
按顺序获取以下 Git blobs 并拼接为 ZIP，使用 SHA-256 校验：
```bash
test ! -e ui-evidence.zip || { echo "ui-evidence.zip already exists"; exit 1; }
touch ui-evidence.zip
git fetch origin 90f86a6dfe964f750e1a4151f23cf26d7828f73b && git cat-file blob 90f86a6dfe964f750e1a4151f23cf26d7828f73b >> ui-evidence.zip
git fetch origin debf2b41647e8adec09b21fe4da2cc4e32c351d1 && git cat-file blob debf2b41647e8adec09b21fe4da2cc4e32c351d1 >> ui-evidence.zip
git fetch origin d60d004524d2db52cdb7de7076c92de084a3ca79 && git cat-file blob d60d004524d2db52cdb7de7076c92de084a3ca79 >> ui-evidence.zip
git fetch origin dd9bd73b4af1101403458681e827b0e1f189a686 && git cat-file blob dd9bd73b4af1101403458681e827b0e1f189a686 >> ui-evidence.zip
git fetch origin a1ae42ce89dced6eee5d9696a637521088a65d8b && git cat-file blob a1ae42ce89dced6eee5d9696a637521088a65d8b >> ui-evidence.zip
git fetch origin dbd74f56d99730003717a3a0b3ec4f7037364c05 && git cat-file blob dbd74f56d99730003717a3a0b3ec4f7037364c05 >> ui-evidence.zip
git fetch origin 34031ecf1733d8d0a3273eb7428878b251b7580b && git cat-file blob 34031ecf1733d8d0a3273eb7428878b251b7580b >> ui-evidence.zip
git fetch origin 9edeaf1cd7bf9ca5e59fb4cac6a9968923c4f52b && git cat-file blob 9edeaf1cd7bf9ca5e59fb4cac6a9968923c4f52b >> ui-evidence.zip
git fetch origin 7777009c83433b57f8ff48ee7ee8d0138796ec1d && git cat-file blob 7777009c83433b57f8ff48ee7ee8d0138796ec1d >> ui-evidence.zip
git fetch origin 2a089ef96a32746d6395bf0921282ef90352fefd && git cat-file blob 2a089ef96a32746d6395bf0921282ef90352fefd >> ui-evidence.zip
git fetch origin fd5758b9e688c7fb3ab31334abea038aab618a67 && git cat-file blob fd5758b9e688c7fb3ab31334abea038aab618a67 >> ui-evidence.zip
git fetch origin ef1b3523fe0345df44a9eba29e03c6570093a5ec && git cat-file blob ef1b3523fe0345df44a9eba29e03c6570093a5ec >> ui-evidence.zip
git fetch origin 67a29a24f00a1433b52c478aec06475ce22c7990 && git cat-file blob 67a29a24f00a1433b52c478aec06475ce22c7990 >> ui-evidence.zip
git fetch origin 865e0a29ac4e3d5db78ee7fd2dbf2ab598bf51c9 && git cat-file blob 865e0a29ac4e3d5db78ee7fd2dbf2ab598bf51c9 >> ui-evidence.zip
git fetch origin 1d850c5b97d17ed0fc15a3a509f42de39f061e5e && git cat-file blob 1d850c5b97d17ed0fc15a3a509f42de39f061e5e >> ui-evidence.zip
git fetch origin f4188e166b721a0429004d0adfce486f857c48b3 && git cat-file blob f4188e166b721a0429004d0adfce486f857c48b3 >> ui-evidence.zip
git fetch origin c01510e6c84f9e1cfa752428645f715209bca762 && git cat-file blob c01510e6c84f9e1cfa752428645f715209bca762 >> ui-evidence.zip
git fetch origin b9aeb659f376bc14cbc4e5d576655e25b165b13e && git cat-file blob b9aeb659f376bc14cbc4e5d576655e25b165b13e >> ui-evidence.zip
git fetch origin e2e60140a9cb23f4899ca276aabed4cd2796094c && git cat-file blob e2e60140a9cb23f4899ca276aabed4cd2796094c >> ui-evidence.zip
git fetch origin 2b726a122b5338e8f52d7a29293c4751c3a1d7fa && git cat-file blob 2b726a122b5338e8f52d7a29293c4751c3a1d7fa >> ui-evidence.zip
git fetch origin 5939eace296a6131e51835c7a9a4c310b722176d && git cat-file blob 5939eace296a6131e51835c7a9a4c310b722176d >> ui-evidence.zip
git fetch origin e7a012dc6d682dd711ff0d1d830028b4eb30fd11 && git cat-file blob e7a012dc6d682dd711ff0d1d830028b4eb30fd11 >> ui-evidence.zip
echo 'd2270e8149ccae64909136b7e80fed8383c3fad059c9a1eee7adfb6243fcbc28  ui-evidence.zip' | sha256sum -c -
```

APK Git blob：`19bfd9d13e7520809b18493183dbb8030039a006`（debug，未提交到分支，可能被清理）
APK 来源：`63468de96254ab70d48c975b8d70489ffbb1d4e6`；包名：`org.lineageos.glimpse.dev`；versionCode：`701`；versionName：`20261209.701`
APK SHA-256：`56fda2294bdce6ea73951ea06f36397ac01f69133da514a401bb4f9e1f962b58`；签名证书 SHA-256：`c82441339cbcdaee95e429e3eede74b19919662445bc1b3f0ae7a60f0ebe8ed3`

覆盖安装如遇签名或版本冲突，请停止；不要卸载或清除数据。

| Job | 状态 |
|---|---|
| screenshots (baseline, dark) | success |
| lint | failure |
| screenshots (candidate, light) | success |
| screenshots (baseline, light) | success |
| screenshots (candidate, dark) | success |

### 失败日志末尾（过滤摘要）
**lint**
```
> Task :app:lintDebug FAILED
FAILURE: Build failed with an exception.
* What went wrong:
Caused by: java.lang.RuntimeException: Lint found errors in the project; aborting build.
```

### lint errors
- UseAppTint: Must use `app:tint` instead of `android:tint`

### bounds 自动检查（候选，不是验收结论）
分析 182/182 个界面；小于 48dp 的可点击 bounds 候选 14 个；同级或非祖先可点击 bounds 重叠候选 22 个。
XML 无法可靠证明文字截断、TouchDelegate 实际点击范围或画布遮挡；明细在 `bounds-report.json`，需逐图复核。

### 压缩包内路径
`ui-baseline-light/`、`ui-baseline-dark/`、`ui-candidate-light/`、`ui-candidate-dark/`：各含状态 PNG、XML 和模拟器配置。
`bounds-report.json`、`job-status.json`、`lint-errors.json`：自动诊断。

baseline 使用 772071a（本轮修改前）；拼图按实际色面亮度验证浅/深色，标注页面沿用媒体查看器深色主题。
这些是合成素材的模拟器截图，不代表手机 MCP 真机验收。

