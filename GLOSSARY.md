# GKUI 图库（GKUIPhotos）

基于 LineageOS Glimpse 的图库应用。本词汇表只收录本项目特有的概念，不含实现细节。

## 发行与安装身份

**发行版（Distribution）**：
从同一份源码构建出的一种**安装身份**。本项目有且只有两个发行版：**legacy** 与 **standalone**。
_Avoid_: 变体、渠道、flavor、分支版

**安装身份（Install identity）**：
系统用来区分应用的包名（applicationId）。不同安装身份就是系统眼中的不同应用，私有数据互不相通。
_Avoid_: 包名版本、马甲

**legacy**：
默认**发行版**，安装身份与 LineageOS 内置图库相同（`org.lineageos.glimpse`），用于替换系统图库，沿用现有的更新路径。
_Avoid_: 原版、系统版、旧版

**standalone**：
与 **legacy** 并存的第二个**发行版**，安装身份为 `io.github.gxbangsong.gkuiphotos`，可与 legacy 同时安装。
_Avoid_: 独立版、副本、克隆版、第二图库

**GKUI release key**：
签发所有 GKUI 应用正式版的同一把签名密钥。两个**发行版**都只用它签名。
_Avoid_: 同签名证书、发布证书
