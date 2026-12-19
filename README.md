# Paradox: Take Back Your Attention

Paradox is a student wellbeing companion designed to help students regain control of their attention and build healthier digital habits. Its Shorts and Reels Blocker interrupts endless scrolling on YouTube and Facebook through two smart modes: Aggressive Mode and Watch First Mode. It also promotes productivity through daily task management, a tree-growing Focus Timer, and mindful break suggestions. Built for Android, Paradox works on-device without requiring root access, a VPN, or cloud processing.

## Tools, APIs & AI Models List
- **Languages & UI:** Kotlin, Jetpack Compose.
- **Android APIs:** Android Accessibility Service, Do Not Disturb (DND), Notification Policy integration.
- **Dev & Build Tools:** Android Code Studio, Git, GitHub.
- **Design & Video:** CapCut, ChatGPT (for thumbnail & visual assets).
- **AI Models:** Gemini, DeepSeek, ChatGPT (used for drafting and debugging only).

## Installation & Accessibility Note
Paradox is distributed primarily via source code and demo video for hackathon evaluation; signed APK binaries are not committed to this repository.

- **Play Protect & Sideloading Warnings:** Sideloaded builds (especially debug APKs) may trigger **Google Play Protect** warnings or blocks during installation, which is compounded in user perception when an app declares **Accessibility Service** capabilities.
- **Restricted Settings (Android 13+):** Sideloaded builds (both debug and signed release APKs) may also trigger Android's **Restricted settings** protection when enabling **Accessibility Service**. If blocked, open **Settings > Apps > Paradox**, tap the overflow menu (if shown) and select **Allow restricted settings**, then enable Accessibility Service again.
- **Privacy & Permissions:** Paradox runs on-device without requiring root access, a VPN, external cloud APIs, or external storage permissions.

## Submission Reference
- **Hackathon:** Ryze Hacks 2026 (Student Wellbeing and Productivity)
- **Submission ID:** `RYZE-BP7KD6`
