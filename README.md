# 無印音訊播放器 — Android MP3 下載與播放器

以**無印良品（MUJI）**簡約留白風格設計的原生 Android App（Kotlin + Jetpack Compose）。
App 內建 `yt-dlp` 與 `FFmpeg` 引擎，直接使用**手機本身的網路 IP** 下載並轉換 YouTube 音訊為 MP3，搭配 **Media3 (ExoPlayer)** 提供背景播放與離線音樂庫管理。

## 功能特色

- **手機本機直連下載**：使用手機自己的網路 IP 擷取音訊，不經由雲端機房中轉。
- **無印良品極簡風格**：米白紙張底色（`#F7F6F2`）、細線框卡片與臙脂紅（`#7F0019`）重點控制。
- **MP3 播放器**：支援背景播放、鎖定畫面 / 通知欄控制、進度條拖曳、上一首 / 下一首、隨機播放與單曲 / 全部循環。
- **音質選擇與引擎更新**：支援 `128 / 192 / 320 kbps` MP3 轉檔，並可於 App 右上角一鍵更新 `yt-dlp` 引擎。

## 取得安裝檔（APK）

本專案已設定 GitHub Actions（[`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)）：
1. 將專案推送到 GitHub 後，前往倉庫的 **Actions** 分頁。
2. 等待 **Build Android APK** 工作流程執行完成（約 2–3 分鐘）。
3. 在該次執行的 **Artifacts** 區塊下載 `muji-mp3-player-debug-apk`，解壓後將 `.apk` 傳至 Android 手機安裝即可。

## 本機建置（Android Studio）

使用 Android Studio Ladybug 或更新版本開啟 `d:\projects\muji-mp3-app`，同步 Gradle 後即可直接執行或打包 APK。
