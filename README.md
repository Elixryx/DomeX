# DomeX 📄🔒

**Universal Document Reader, All-in-One PDF Toolkit & Secure File Vault**

DomeX is a fast, secure, and all-in-one Android document app. Read any file format, convert and manage PDFs, listen to documents with Text-to-Speech, use AI summaries and translation, and protect your sensitive files with a built-in App Lock and Hidden Vault.

---

## 📥 Download

Get the latest official APK from the **[Releases Page](../../releases/latest)**.

> **Note:** DomeX is distributed directly as an APK. When installing, Android may show a standard "Install from unknown source" prompt — simply allow it and confirm installation.

---

## ✨ Features

### 📖 Universal Document Reader
- Read **PDF, DOCX, DOC, XLSX, CSV, PPTX, TXT, RTF, ODT, EPUB, HTML, Markdown, JSON, XML**
- Open image-based documents with built-in **OCR** (PNG, JPG, TIFF, scanned PDFs)
- Auto-detect file types and optimize the reading layout
- Dark mode, sepia, and eye-care reading themes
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

### 🤖 Smart AI & Accessibility
- **Text-to-Speech (TTS)** with adjustable speed and voice
- **Translation** for selected text or whole documents
- **AI Summaries** (short, medium, detailed)
- Context-aware **Q&A** — ask questions about your document
- Keyword and entity extraction (names, dates, organizations)

### 🔐 Security & Lock System
- **App Lock:** PIN, pattern, password, and biometric unlock (fingerprint / face)
- **Auto-lock** after inactivity
- **File Lock:** password-protect individual documents (AES-256 encryption)
- **Hidden Vault:** move sensitive files into a biometric-protected folder
- Screenshot blocking for locked/vault files
- Encrypted local storage for annotations and history

### 📱 Great User Experience
- Smart navigation sidebar with auto-generated Table of Contents
- Regex search with instant navigation
- Offline mode and cloud sync
- Recent files, favorites, and smart folders
- Export annotated PDFs, summarized Markdown, audio files, and translated copies
- Responsive UI for phones and tablets
- **Automatic Update Checker** — get notified inside the app when a new version is available

---

## 📸 Screenshots

*(Add your app screenshots here)*

| Reader View | PDF Toolkit | Lock & Vault |
|:-----------:|:-----------:|:------------:|
| ![Reader](screenshots/reader.png) | ![Tools](screenshots/tools.png) | ![Lock](screenshots/lock.png) |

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
- Locked files and vault contents are encrypted on-device.
- The app requests only the minimum permissions needed:
  - `INTERNET` — for updates and optional AI features
  - `POST_NOTIFICATIONS` — for update alerts
  - `REQUEST_INSTALL_PACKAGES` — for in-app updates
  - Storage / Camera — only when you open or scan documents

---

## 🧰 Tech Stack

- **Language:** Kotlin
- **UI:** Jetpack Compose + Material 3
- **Document Engine:** PDFBox Android, ML Kit Text Recognition (OCR)
- **AI:** Firebase AI / Gemini API
- **Local Database:** Room
- **Build System:** Gradle (Kotlin DSL)
- **CI/CD:** GitHub Actions (automated signed release builds)

---

## 🏗️ Building from Source

> The source code is open for learning and contributions. Official APKs are built and signed via GitHub Actions.

```bash
# Clone the repository
git clone https://github.com/Elixryx/DomeX.git
cd DomeX

# Build debug APK
./gradlew assembleDebug
