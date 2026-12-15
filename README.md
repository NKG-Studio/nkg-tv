![TV 概念图：影视库，浏览片库，收藏与播放](docs/assets/concept.webp)

# NKG TV

搜索片库、收藏影片并从上次进度继续播放。支持通过 HTTPS 订阅或粘贴 JSON 导入片单。Android 版可预览低分辨率动画的 2 倍超分效果，默认关闭，不支持全分辨率实时增强。

## 安装

Android 调试版支持 Android 8.0 及以上的 arm64-v8a 和 x86_64 设备。准备 JDK 17、Android SDK 35、Build Tools 35.0.0、NDK 27.2.12479018 和 Rust 1.85.1，设置 `JAVA_HOME` 和 `ANDROID_HOME`，在仓库根目录运行：

```sh
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
rustup target add aarch64-linux-android x86_64-linux-android
./tools/fetch-ncnn.sh
export NCNN_ANDROID_DIR="$PWD/.tools/ncnn-20250503-android"
./tools/build-native.sh
./gradlew assembleDebug
```

把 `app/build/outputs/apk/debug/app-debug.apk` 传到设备上安装。[Windows x64 预览版构建说明](desktop/README.md)适用于已安装 WebView2 的 Windows 10/11，尚未在 Windows 实机验证。

## 使用

先播放内置测试片。导入自己的片单时，选择有权使用的 HTTPS 视频地址，按下面的格式替换示例链接。默认订阅源的兼容性尚未确认。

```json
{"format":"nkg-catalog-v1","videos":[{"id":"1","title":"短片","description":"自制短片","source":"我的片库","url":"https://example.org/video.mp4"}]}
```

目录最多 2 MiB、2000 部影片。播放格式取决于设备，收藏和历史保存在本机。
