# 夜间静听 · NightQuiet

Android 应用。夜间环境持续吵闹时，自动恢复手机上已暂停的 Spotify 音乐。麦克风音频仅用于在手机上计算电平，不保存录音。

## 使用

1. 在 Spotify 播放想听的歌曲，然后暂停。
2. 打开夜间静听，在 Spotify 区域授权通知使用权，以读取歌曲信息和控制播放。开启夜间自动监听，并授予麦克风权限。
3. 在首页设置监听时段、触发阈值和持续超阈值时间。默认时段为 22:00 至次日 07:00，默认阈值为 −35 dBFS，默认持续时间为 3 秒，可调范围为 1 至 60 秒。电平低于阈值会重新计时。
4. 查看首页的监听状态、实时电平、歌名和歌手。dBFS 越接近 0 表示输入越响，数值受手机麦克风影响。

自动播放满 5 分钟后，应用会等到检测到曲目切换或进度回到开头再暂停。下一首可能短暂响起，手动切歌或拖回开头也会影响判断。总播放时长上限为 20 分钟。播放时停止采样，自动暂停后有 1 分钟冷却期。

## 在 Windows 构建

准备 Node.js、Rust、JDK 17、Android SDK Platform 36 和 Android NDK。本地使用的 NDK 版本为 27.2.12479018。把 JAVA_HOME、ANDROID_HOME 和 NDK_HOME 分别指向相应的安装目录，将 JDK 的 bin 和 SDK 的 platform-tools 加入 PATH。

在仓库根目录用 PowerShell 执行以下命令，构建适合 arm64 手机的调试 APK。

```powershell
rustup target add aarch64-linux-android
npm ci
./prepare-android.ps1
npm run tauri -- android build --apk --debug --target aarch64
```

手机开启 USB 调试并连接电脑后，可覆盖安装。

```powershell
adb install -r src-tauri/gen/android/app/build/outputs/apk/universal/debug/app-universal-debug.apk
```

## 项目结构

- `android/` 包含原生首页、麦克风监听服务和 Spotify 媒体控制代码。修改这些文件后，运行 `prepare-android.ps1` 同步到 Android 工程。
- `src-tauri/` 包含 Rust 入口、Tauri 配置和 Android Gradle 工程。
- `ui/` 包含 Tauri 静态页面。Android 启动时直接进入原生控制面板。
