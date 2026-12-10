# Watcher — Global Streaming Finder

Find where any movie or TV series is streaming across 36 countries, filter by genre and IMDb rating, manage phone-only or Google-synced watchlists, share lists as app links, and track your watching stats.

## Download & Share the Android APK

Every push to this repository automatically builds **`Watcher.apk`** via GitHub Actions and publishes it to the **Latest Release**.

- **Direct 1-Tap Download Link** (replace `<owner>/<repo>` with your GitHub repo URL, or open **Releases** on the right sidebar):
  `https://github.com/<owner>/<repo>/releases/latest/download/Watcher.apk`
- Anyone with an Android phone can tap that link to download and install **`Watcher.apk`** directly—no GitHub account or `.zip` extraction required when this repository is public.

### How to install on Android
1. Tap the `Watcher.apk` download link on your Android phone.
2. Open the downloaded file from your notifications or Files app.
3. If prompted, allow **Install unknown apps** for your browser, then tap **Install**.

## Optional: Enable Google Cloud Sync & AI Recommendations in GitHub Builds

Phone-only Watchlists, global streaming search, genre & rating filters, stats, and shareable list links all work out of the box with zero configuration.

If you also want Google Sign-In Cloud Sync and Firebase AI Logic inside APKs built on GitHub:
1. Open **Settings -> Secrets and variables -> Actions** in your GitHub repository.
2. Add a repository secret named `GOOGLE_SERVICES_JSON` containing the contents of your `app/google-services.json`.
3. Re-run the **Build & Share Watcher APK** workflow.
