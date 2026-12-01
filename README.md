# 拾音 HIROI — 無印良品風 Android MP3 擷取與離線播放器

**拾音 HIROI** 是一款以無印良品極簡留白美學打造的原生 Android 音訊工具（Kotlin + Jetpack Compose）。內建離線音樂庫、中文優先動態同步歌詞（LRC）、即時合成環境白噪音混音，並支援透過手機自身網路直連擷取音訊。

- **官方介紹與下載網站**：https://geminieagleteng-max.github.io/mp3-app/
- **最新正式版 APK 下載**：https://github.com/geminieagleteng-max/mp3-app/releases/latest/download/hiroi-mp3.apk
- **版本更新日誌**：[CHANGELOG.md](CHANGELOG.md)

---

## 核心特色

1. **無印極簡設計與開啟動畫**：圓角臙脂紅方章描邊開啟動畫，打開即直達純淨「音樂庫」，零廣告、零追蹤。
2. **手機直連擷取 & 播放清單批次歸檔**：支援 YouTube「分享 → 拾音」一鍵帶入、整份播放清單批次下載（128 / 192 / 320 kbps MP3），並可設定自建 `MujiMp3App` 專屬資料夾不干擾手機空間。
3. **滿版播放器與中文同步歌詞（LRC）**：28 道極簡動態音波條、自動匹配時間軸歌詞高亮捲動、支援 `-10s / +10s`、`0.8x–2.0x` 倍速、背景與鎖定畫面控制。
4. **無印環境白噪音混音 & 睡眠定時**：內建即時演算合成「雨聲 / 篝火 / 夜風」，可單獨開啟或與 MP3 同時混播並獨立調音，搭配 15–60 分鐘睡眠定時器。
5. **R8 混淆保護與 SHA-256 防偽驗證**：正式版啟用 R8 程式碼壓縮混淆與專屬簽章，每次發行皆附帶 `.sha256` 雜湊校驗檔防止第三方竄改。

---

## 設定專屬私鑰簽章（GitHub Actions Secrets）

本專案支援於 GitHub Actions 自動簽署正式版 Release APK。請至倉庫 **Settings → Secrets and variables → Actions** 新增以下 4 個 Repository Secrets（本機已產生於 `signing/GITHUB_SECRETS_README.txt`，該資料夾受 `.gitignore` 保護不會上傳）：

| Secret 名稱 | 說明 |
| :--- | :--- |
| `KEYSTORE_BASE64` | 私密簽章金鑰檔（`.p12` / `.jks`）之 Base64 字串 |
| `KEYSTORE_PASSWORD` | 金鑰庫密碼 |
| `KEY_ALIAS` | 金鑰別名（例如 `hiroi`） |
| `KEY_PASSWORD` | 金鑰密碼 |

> 若尚未設定上述 Secrets，工作流程仍會自動完成 R8 混淆壓縮並使用預設簽章產出可安裝之 APK。

---

## 著作權、品牌保留與免責聲明（Legal & License）

Copyright © 2026 **geminieagleteng-max**. All rights reserved where applicable.

1. **開源授權（GNU GPL-3.0）**：本專案原始碼採用 [GNU General Public License v3.0](LICENSE) 授權發布。任何修改、衍生或再散佈之版本，**必須保留原作者著作權聲明並以相同 GPL-3.0 條款開放原始碼**，嚴禁轉為閉源商業軟體。
2. **品牌名稱與商標保留（Trademark Notice）**：GPL-3.0 授權範圍**不包含商標與品牌識別**。「**拾音**」、「**HIROI**」名稱及圓角臙脂紅方章播放圖示為原作者之專屬品牌識別；任何第三方衍生或修改版本不得冒用上述名稱與圖示，以免混淆視聽（詳見 [NOTICE](NOTICE)）。
3. **免責與合法使用條款（Disclaimer）**：本軟體依「現狀（AS IS）」提供，不附帶任何明示或默示擔保。本工具僅供個人學習、環境白噪音聆聽，以及使用者擁有合法權利、創用 CC（Creative Commons）或公開領域音訊之離線保存使用。使用者須自行遵守來源平台服務條款與所在地著作權法規，開發者不對使用者之個人行為承擔任何法律責任。
