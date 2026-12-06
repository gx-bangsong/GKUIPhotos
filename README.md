<!--
SPDX-FileCopyrightText: The LineageOS Project
SPDX-License-Identifier: Apache-2.0
-->

# GKUIPhotos（Glimpse）

GKUIPhotos 是在 LineageOS 图库 Glimpse 基础上改出来的 Android 图库。在原有的浏览和播放之外，它加了照片编辑、证件照制作、图像工具箱、GIF 编辑、拼图、私密相册和证件夹。

GKUIPhotos is an Android gallery based on LineageOS Glimpse. On top of browsing and playback it
adds a photo editor, an ID photo maker, a batch image toolbox (compress, convert, video to GIF),
a GIF editor, collages, and a PIN-protected locked album and ID folder. The added features are
translated into English, Simplified Chinese and Traditional Chinese; screens inherited from
Glimpse keep its other translations. This README is mainly in Chinese.

> [!CAUTION]
> **从 `dev`/`debug` 版本换到 `release` 版本必须先卸载再安装，App 里的私有数据会丢失。**
> 两者包名不同（`org.lineageos.glimpse.dev` 和 `org.lineageos.glimpse`），系统不会把它当成升级。
> 私有数据包括[私密相册和证件夹](#私密相册与证件夹的数据)里的内容。
>
> **Switching from a `dev`/`debug` build to a `release` build requires uninstalling first, which
> deletes the app's private data.** The two have different application IDs and Android cannot
> upgrade one into the other.

## 主要功能

### 浏览与播放

- 底部有时间轴、相册、库三个页面，另有收藏夹和回收站。相册可以置顶。
- 多选时可以按日期一次选中当天的全部照片。
- 查看大图时，点屏幕左右边缘可以切到上一张或下一张（设置里可关闭）。
- 动态照片可以在照片和视频之间切换。可以给照片写描述、查看信息，或设为主屏、锁屏壁纸。
- 视频支持双击快进 / 快退（时长可调）、长按倍速播放（速度可调）、默认播放倍速、记住播放位置和画中画。

### 照片编辑

编辑器分为裁剪、调整、滤镜、标注、工具五页，支持撤销和重做。

- **裁剪**：自由、原始比例，以及 1:1、4:3、3:4、16:9、9:16、3:2、2:3、5:7、7:9、11:16。自定义比例可以存成常用预设，也可以从文件批量导入。另有旋转和镜像翻转。
- **调整**：饱和度、对比度、色温、锐度。
- **滤镜**：灰度、棕褐色、反色、暖色、冷色，强度可调。
- **标注**：
  - 涂鸦：普通笔、荧光笔、霓虹笔、虚线笔，可以导入自己的画笔。
  - 图形：箭头、矩形、圆形、五角星等，可以导入自己的形状。
  - 文字：可以导入字体。
  - 马赛克：模糊、像素化、毛玻璃、纯色遮挡、斑马斜纹、密文噪点等，可以导入遮挡纹理。
  - 贴纸：可以从相册导入。
- **隐私水印**：在图片上加“仅供……使用，他用无效”这类文字，带几条常用预设，也能清除。
- **保存方式**：每次询问、始终覆盖原图、始终另存为新图片，在设置里选。
- 在平板、横屏和分屏窗口里，编辑器会把画布和工具分成左右两栏。

### 证件照制作

- 32 种规格，分为常用寸照、官方证件、国际签证、各类考试四组。例如标准一寸、第二代居民身份证、中国护照 / 通行证、美国签证（DS-160）、英语四六级。
- 底色可以保留原底，也可以换成纯白、官方淡蓝、行业天蓝、政法深蓝、国旗红、结婚红、官方浅灰，或自定义颜色。换底只适用于纯色背景的照片；背景不均匀时会提示，并保留原背景生成。
- 可以按毫米或像素自定义尺寸，DPI 默认 300。
- 可以导出单张，也可以排版到 6 寸相纸上打印。成品保存在 `Pictures/Glimpse`。

### 图像工具箱

在查看照片时点照片上方的“工具箱 / 压缩 / 转换”进入，也可以多选后对多张照片一起处理。这些处理都在手机上完成。

- **压缩**：按画质、分辨率、缩放比例，或目标大小（200 KB 到 10 MB）。
- **格式转换**：JPEG、PNG、WebP、PDF。
- **批量编辑**：旋转、滤镜。
- **视频转 GIF**：可设帧率、画质和时长。

设置里可以调这几个按钮的不透明度。

### GIF 编辑与拼图

- **GIF 编辑**：逐帧查看、加速或减速、裁剪时长，然后重新导出。
- **拼图**：选 2 到 6 张照片，有多种布局可选。可以拖动构图、双指缩放、长按交换照片、拖动分隔线调比例，还能加文字、贴纸、画笔和图形。

### 隐私

- **私密相册**：用 4 到 6 位数字的隐私密码保护。照片和视频移入后会从系统媒体库删除，只存在 App 自己的目录里；移出时会放回公开相册。
- **证件夹**：保存身份证（人像面和国徽面）、驾驶证（正页和副页）、护照、行驶证和其他证照的照片，同样需要隐私密码。
- **隐私分享**：分享前可以抹掉照片里的 GPS 位置，以及设备型号和拍摄时间。

### 智能相册

按照片来自哪个应用自动归类，归类规则可以自己改。

## 安装

每次 Release 里有两个 APK，签名相同，包名不同，可以同时安装：

| 文件 | 包名 | 适合 |
|---|---|---|
| `Glimpse-<版本>.apk` | `org.lineageos.glimpse` | 替换 LineageOS 自带的图库（GKUI-Pack 用的就是它），可以设为系统默认图库 |
| `Glimpse-standalone-<版本>.apk` | `io.github.gxbangsong.gkuiphotos` | 不想动系统图库，只想另装一个 |

两个版本的数据互不相通：设置、私密相册、证件夹、自定义的比例、画笔、字体、贴纸和证件照尺寸都不会带过去，也没有导入功能。系统媒体库里的照片和视频两边都能看到。详见 [docs/DISTRIBUTION.md](docs/DISTRIBUTION.md)。

### 私密相册与证件夹的数据

私密相册和证件夹的内容只存在当前这个 App 的私有目录里。**卸载这个 App 或清除它的数据，这些内容会被一起删除，无法恢复。** 卸载前（包括从 dev 换到 release、从一个版本换到另一个版本），先在私密相册里把照片和视频移出到公开相册，把证件夹里需要的证件照另外保存。

## 权限说明

`android.permission.MANAGE_MEDIA`（媒体管理）：

- **保护级别（已验证）**：在 Android 真机上执行 `pm list permissions -f`，结果是 `signature|appop|preinstalled`。测试机型和系统版本当时没有记录（TODO）。
- **普通安装**：安装时系统不会自动授予。App 启动时会引导你到系统设置页（`Settings.ACTION_REQUEST_MANAGE_MEDIA`）手动开启；有 root 时也可以执行 `appops set <包名> MANAGE_MEDIA allow`，包名见上方安装表。不开启也能正常使用，只是修改或删除其他应用保存的媒体时，系统会弹出确认框。
- **预装到系统分区（待验证）**：权限带 `preinstalled` 标志，所以把 App 放进 `/system` 可能会直接获得授权，但还没有实测。
- 这个权限没有 `privileged` 标志，所以放进 `/system/priv-app` 再加 privapp 白名单的做法对它无效。

## 构建与发布

完整步骤见 [docs/BUILD.md](docs/BUILD.md)，两个发行版的区别见 [docs/DISTRIBUTION.md](docs/DISTRIBUTION.md)。要点如下：

- **本地构建不受影响**：`./gradlew assembleDebug` 照常可用。本地没有签名变量时，`assembleRelease` 输出未签名的 APK，不会改用 debug 证书。加 `-Pdistribution=standalone` 可以构建 standalone 版本。
- **生成密钥**：用 `keytool` 生成一个长期使用的 release keystore。之后所有正式版都必须用这把密钥签名，丢失后无法再给已安装的用户推送更新。
- **配置 secrets**：在 GitHub Actions 里设置 `KEYSTORE_BASE64`、`KEYSTORE_PASS`、`KEY_ALIAS`、`KEY_PASS`。CI 构建 release 时缺任何一项都会直接失败。
- **`release-signer.sha256`**：记录预期签名证书的 SHA-256 指纹。发布脚本会比对两个 APK 的签名证书，不一致就不发布。
- **版本号**：versionCode 是 `git rev-list --count HEAD`；versionName 是 `<UTC 日期>.<versionCode>`，可以用环境变量 `VERSION_NAME` 覆盖。新版本的 versionCode 必须大于上一个 Release 的。

## 许可证

Apache-2.0，衍生自 LineageOS 项目。版权与许可信息见各源文件开头的 SPDX 声明。
