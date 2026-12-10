<!-- arena-ui-evidence -->
## 模拟器截图自动回传

运行：48241188897；提交：a7cdace4c8180844dd5a92eb7b0cdb8e463f3d1f
截图分块清单 Git blob：`f2809ef6655dd1f87b8c221cef18cc35f4b1e241`（未提交到分支，可能被清理）

完整 ZIP：95035558 字节；SHA-256 `943c4299e07ba203b1caf93d2753c0cfcc3ba77aeb897cb0df506d7594d48714`。
按顺序获取以下 Git blobs 并拼接为 ZIP，使用 SHA-256 校验：
```bash
test ! -e ui-evidence.zip || { echo "ui-evidence.zip already exists"; exit 1; }
touch ui-evidence.zip
git fetch origin 1f97912d3884c66b9fd1fa882bc102f7bd413d37 && git cat-file blob 1f97912d3884c66b9fd1fa882bc102f7bd413d37 >> ui-evidence.zip
git fetch origin f55e20ad3456e00912008405f3bf2cae957a06cc && git cat-file blob f55e20ad3456e00912008405f3bf2cae957a06cc >> ui-evidence.zip
git fetch origin 69190fa331e00fb1f26150db7670de56e87b2890 && git cat-file blob 69190fa331e00fb1f26150db7670de56e87b2890 >> ui-evidence.zip
git fetch origin c5678e1bd4d3279f5fc9f5a0fa4624b42cd0104d && git cat-file blob c5678e1bd4d3279f5fc9f5a0fa4624b42cd0104d >> ui-evidence.zip
git fetch origin 8e1ef7bfce753cce4df3efc6f09dc4dcdfaf75ac && git cat-file blob 8e1ef7bfce753cce4df3efc6f09dc4dcdfaf75ac >> ui-evidence.zip
git fetch origin 532d5ee98fb0b16bb27ee5d2f1f0ab563f896f07 && git cat-file blob 532d5ee98fb0b16bb27ee5d2f1f0ab563f896f07 >> ui-evidence.zip
git fetch origin dcf2e943f9306103c6ca98d4b62051a560ef5412 && git cat-file blob dcf2e943f9306103c6ca98d4b62051a560ef5412 >> ui-evidence.zip
git fetch origin 680cd6c147b9b93e466a14e02bf677b2eeea1ea4 && git cat-file blob 680cd6c147b9b93e466a14e02bf677b2eeea1ea4 >> ui-evidence.zip
git fetch origin 15bf600fa6e031cbc7d1b49761d07ae26fd4b439 && git cat-file blob 15bf600fa6e031cbc7d1b49761d07ae26fd4b439 >> ui-evidence.zip
git fetch origin 602d9a904706ea954c6033dca5747d552038fc87 && git cat-file blob 602d9a904706ea954c6033dca5747d552038fc87 >> ui-evidence.zip
git fetch origin 28f09c05525d51a3d5f8df448daf0ef578df72d5 && git cat-file blob 28f09c05525d51a3d5f8df448daf0ef578df72d5 >> ui-evidence.zip
git fetch origin 879f1ea7dee965970e896eda13fa32801ae8ae96 && git cat-file blob 879f1ea7dee965970e896eda13fa32801ae8ae96 >> ui-evidence.zip
git fetch origin ed8f980ba336f84e9d6e3acae5985aa2117aaa22 && git cat-file blob ed8f980ba336f84e9d6e3acae5985aa2117aaa22 >> ui-evidence.zip
git fetch origin 749cb53b6147c4b441b87b9b801e6fbaacc2a33a && git cat-file blob 749cb53b6147c4b441b87b9b801e6fbaacc2a33a >> ui-evidence.zip
git fetch origin 73ce51975dbafd26a79d74107b2c856c84abeaa2 && git cat-file blob 73ce51975dbafd26a79d74107b2c856c84abeaa2 >> ui-evidence.zip
git fetch origin fbef1f441708ffb1b87742ff19b099d8d60dadf6 && git cat-file blob fbef1f441708ffb1b87742ff19b099d8d60dadf6 >> ui-evidence.zip
git fetch origin 919f49d9fd71013a361977adf0eef1af56ac197c && git cat-file blob 919f49d9fd71013a361977adf0eef1af56ac197c >> ui-evidence.zip
git fetch origin 3cccdfb1e8e374ea36adb46bbc028ad90eed5c04 && git cat-file blob 3cccdfb1e8e374ea36adb46bbc028ad90eed5c04 >> ui-evidence.zip
git fetch origin 84e364bbeacb5d10758bec6b3f073a3471395c01 && git cat-file blob 84e364bbeacb5d10758bec6b3f073a3471395c01 >> ui-evidence.zip
git fetch origin d058d295691d8a236ec68725368addd386025d11 && git cat-file blob d058d295691d8a236ec68725368addd386025d11 >> ui-evidence.zip
git fetch origin 5aeaa44d2263e121332d66564bb3928dc759506a && git cat-file blob 5aeaa44d2263e121332d66564bb3928dc759506a >> ui-evidence.zip
git fetch origin 59dc92fd3a8b4ea78b73c20b1b08b07c56de3807 && git cat-file blob 59dc92fd3a8b4ea78b73c20b1b08b07c56de3807 >> ui-evidence.zip
git fetch origin d415a8a2061615f64a45bc654aed1f4c7bc345c9 && git cat-file blob d415a8a2061615f64a45bc654aed1f4c7bc345c9 >> ui-evidence.zip
echo '943c4299e07ba203b1caf93d2753c0cfcc3ba77aeb897cb0df506d7594d48714  ui-evidence.zip' | sha256sum -c -
```

APK Git blob：`00b20fd446e67fc408a617ea8db0bff40bf3a7f1`（debug，未提交到分支，可能被清理）
APK 来源：`a7cdace4c8180844dd5a92eb7b0cdb8e463f3d1f`；包名：`org.lineageos.glimpse.dev`；versionCode：`704`；versionName：`20261209.704`
APK SHA-256：`1432807835f5d68d0a17f3d034de68290cfae13fd3ad012fd2f0f487c551f267`；签名证书 SHA-256：`a01e35afb5d93d27a0b6991c5c91e133bdfb2ed79def7a8c59dccd6c76781203`

覆盖安装如遇签名或版本冲突，请停止；不要卸载或清除数据。

| Job | 状态 |
|---|---|
| screenshots (candidate, light) | failure |
| screenshots (candidate, dark) | failure |
| lint | success |
| screenshots (baseline, dark) | success |
| screenshots (baseline, light) | success |

### 失败日志末尾（过滤摘要）
**screenshots (candidate, light)**
```
java.lang.AssertionError: all photos: a 相册 button on the title bar
java.lang.AssertionError: java.lang.AssertionError: all photos: a 相册 button on the title bar
java.lang.AssertionError: all photos: a 相册 button on the title bar
> Task :app:connectedDebugAndroidTest FAILED
FAILURE: Build failed with an exception.
* What went wrong:
Caused by: org.gradle.api.GradleException: There were failing tests. See the report at: [url]
```
**screenshots (candidate, dark)**
```
java.lang.AssertionError: all photos: a 相册 button on the title bar
java.lang.AssertionError: java.lang.AssertionError: all photos: a 相册 button on the title bar
java.lang.AssertionError: all photos: a 相册 button on the title bar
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

