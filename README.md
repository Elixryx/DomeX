# DomeX 📄🔒

**Universal Document Reader, All-in-One PDF Toolkit & Secure File Vault**

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white)]()
[![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)]()
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)]()

DomeX is a fast, secure, offline-first Android document app. Read any file format, convert and manage PDFs, listen to documents with Text-to-Speech, use AI summaries and translation, sync with Google Drive, and protect your sensitive files with a built-in App Lock and Hidden Vault.

---

## 📥 Download

Get the latest official APK from the **[Releases Page](../../releases/latest)**.

> **Note:** DomeX is distributed directly as an APK. When installing, Android may show a standard "Install from unknown source" prompt — simply allow it and confirm installation.

---

## ✨ What's New in v1.4.0

- ☁️ **Google Drive Sync & Backup** — Upload, sync, and download documents using the official Drive REST API v3 with the least-privilege `drive.file` scope.
- 🪄 **Magic Pro Filter & Save Filtered PDF** — Enhanced tone curve, shadow removal, and export filtered pages into a single PDF.
- 📄 **Large PDF Support** — Raised PDFBox text extraction limit from 40 pages to 150 pages.
- 🧹 **Cleaner Structure** — Magic Pro Studio separated into its own independent project folder.

---

## 📸 Screenshots

| Home & Auto-Import | Google Drive Sync | Reader View |
|:-----------------:|:----------------:|:-----------:|
| ![Home](Scs/Sc1.jpg) | ![Drive Sync](Scs/Sc6.jpg) | ![Reader](Scs/Sc7.jpg) |

| Tools & PDF Toolkit | Security & Vault | Settings |
|:------------------:|:----------------:|:--------:|
| ![Tools](Scs/Sc3.jpg) | ![Security](Scs/Sc4.jpg) | ![Settings](Scs/Sc5.jpg) |

---

## ✨ Features

### 📖 Universal Document Reader
- Read **PDF, DOCX, DOC, XLSX, CSV, PPTX, TXT, RTF, ODT, EPUB, HTML, Markdown, JSON, XML**
- Open image-based documents with built-in **OCR** (PNG, JPG, TIFF, scanned PDFs)
- Auto-detect file types and optimize the reading layout
- Dark mode, sepia, eye-care, and high-contrast reading themes
- Font size, zoom, and reading progress tracking (resume where you left off)
- Highlights, annotations, and bookmarks

### 🛠️ All-in-One PDF Toolkit
- Convert **PDF ↔ Word, Excel, PowerPoint, JPG, TXT, HTML**
- **Merge, Split, Compress, Rotate** PDFs
- Extract, delete, and reorder pages
- Add watermarks, page numbers, headers/footers
- **PDF OCR** — turn scanned PDFs into searchable text
- Sign PDFs and compare two PDFs side-by-side
- Batch conversion and ZIP export

### ☁️ Google Drive Sync & Backup
- Sign in with Google using the `drive.file` scope (privacy-first)
- Upload individual documents or run **Sync All**
- Download backed-up files back into your Library
- Auto-backup new files toggle, storage quota display, and cloud-synced badges
- Full error handling for network, quota, and permission issues

### 🪄 Magic Pro Filter
- Cleaner, brighter Magic Pro tone curve with adaptive shadow removal
- Balanced vibrance and halo-free sharpening
- **Save Filtered PDF** directly from the Reader
- **Images to Filtered PDF** batch scan in Tools

### 🔐 Security & Lock System
- **App Lock:** PIN, pattern, password, and biometric unlock (fingerprint / face)
- **Auto-lock** after inactivity
- **File Lock:** password-protect individual documents (AES-256-GCM)
- **Hidden Vault:** move sensitive files into a biometric-protected folder
- Screenshot blocking for locked/vault files
- Encrypted local storage for annotations and history

### 📱 Great User Experience
- Smart navigation sidebar with auto-generated Table of Contents
- Regex search with instant navigation
- Offline mode and cloud sync
- Recent files, favorites, and smart folders
- **Automatic Update Checker** — get notified inside the app when a new version is available

---

## 🛠️ Tech Stack

- **Language:** Kotlin
- **UI:** Jetpack Compose + Material 3
- **Document Engine:** PDFBox Android, ML Kit Text Recognition (OCR)
- **AI & Cloud:** Firebase AI / Gemini API, Google Drive REST API v3
- **Local Database:** Room
- **Security:** Android Keystore, AES-256-GCM
- **Build System:** Gradle (Kotlin DSL)
- **CI/CD:** GitHub Actions (automated signed release builds)

---

## 🚀 Installation

1. Download the latest `app-release.apk` from the **[Releases Page](../../releases/latest)**.
2. On your Android phone, open the downloaded file.
3. If prompted, enable **"Install unknown apps"** for your browser or file manager.
4. Tap **Install** and open DomeX.

**Requirements:**
- Android 7.0 (API 24) or higher
- ~30 MB free storage

---

## 🔄 Automatic Updates

DomeX includes a built-in update checker:
- On app launch, it checks the latest GitHub Release.
- If a newer version is available, you receive a notification.
- Tap **Update Now** to download and install the update directly.

> Updates are signed with the same permanent release key, so they install smoothly over older versions.

---

## 🛡️ Privacy & Security

- Local processing is used wherever possible.
- Your documents are **never uploaded** without your explicit action.
- Google Drive access uses the least-privilege `drive.file` scope.
- Locked files and vault contents are encrypted on-device.
- The app requests only the minimum permissions needed:
  - `INTERNET` — for updates and optional cloud/AI features
  - `POST_NOTIFICATIONS` — for update alerts
  - `REQUEST_INSTALL_PACKAGES` — for in-app updates
  - Storage / Camera — only when you open or scan documents

📄 Read the full **[Privacy Policy](https://elixryx.github.io/DomeX/privacy.html)** and **[Terms of Service](https://elixryx.github.io/DomeX/terms.html)**.

---

## 🤝 Contributing

DomeX is open source and contributions are welcome!

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/new-feature`)
3. Commit your changes (`git commit -m "Add new feature"`)
4. Push to the branch (`git push origin feature/new-feature`)
5. Open a Pull Request

Please open an **Issue** first for major changes so we can discuss the design.

---

## 🐞 Reporting Bugs

Found a bug? Please open an **[Issue](../../issues)** with:
- App version (shown in Settings → Apps → DomeX)
- Android version and device model
- Steps to reproduce
- Screenshots or logs if possible

---

## 📄 License

This project is open source and licensed under the **MIT License**.  
See the [LICENSE](LICENSE) file for full details.

---

## 📬 Contact & Support

- **Support Email:** [elixryx07@mail4.uk](mailto:elixryx07@mail4.uk)
- **Personal / Backup Email:** [Elixry@proton.me](mailto:Elixry@proton.me)
- **GitHub:** [@Elixryx](https://github.com/Elixryx)
- **Website:** [elixryx.github.io/DomeX](https://elixryx.github.io/DomeX/)

---

<p align="center">
  <b>DomeX</b> — Read. Convert. Protect. 🔐📄
</p>
