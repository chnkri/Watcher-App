# Watcher — Global Streaming Finder

Find where any movie or TV series is streaming across 36 countries, explore IMDb and Rotten Tomatoes ratings, organize watchlists with instant widget sync, customize 8 dark/OLED color themes and Liquid Glass effects, and get personalized picks from Watcher AI.

## Key Features

- **36-Country Multi-Platform Search**: Discover where any movie or series is streaming across Netflix, Prime Video, Disney+, Max, Apple TV+, JioHotstar, Airtel Xstream, Tata Play Binge, and regional platforms—with collapsible country rows and series season-by-season platform breakdowns.
- **Smart Genre Tag Discovery & Franchise Recommendations**: Search by genre tags (e.g. `horror`, `#sci-fi movies`, `period pieces`, `anime series`) or browse collapsible similar-title recommendations that match franchises, universes, authors, and eras (e.g. Marvel/MCU, Jane Austen & period dramas, Dune).
- **8 OLED & Dark Color Themes + Adjustable Liquid Glass**: Defaults to **Stealth Black** (pure OLED black & platinum), with instant switching to Midnight Cobalt, Emerald Noir, Ultraviolet Noir, Obsidian Gold, Aurora Teal, Midnight Slate, and Obsidian Ruby, plus a live Liquid Glass intensity slider.
- **Phone-Only or Google Cloud Watchlists & Stats**: Save unlimited titles on-device or sync with Google Sign-In, create custom/genre/rating-based lists, mark titles watched with instant move to **Already Watched**, share lists via deep links (`https://watcher.app/share?...`), and view your **Stats Dashboard**.
- **Resizable Home Screen Widgets**: Pin any built-in or custom watchlist to your home screen in **Scrollable List**, **Card Scroll**, or **Compact Grid** view, resize freely, and check off titles directly from the widget with instant two-way sync.
- **Watcher AI Concierge**: Ask for mood/genre recommendations or have Watcher AI add, remove, and build custom watchlists directly from chat.

## Download & Share the Android APK

Every push to this repository automatically runs core unit tests, builds **`Watcher.apk`** via GitHub Actions, and publishes it to the **Latest Release**.

- **Direct 1-Tap Download Link** (replace `<owner>/<repo>` with your GitHub repository path, or open **Releases** on the right sidebar):
  `https://github.com/<owner>/<repo>/releases/latest/download/Watcher.apk`
- Anyone with an Android phone can tap that link to download and install **`Watcher.apk`** directly—no GitHub account or `.zip` extraction required on public repositories.

### How to Install on Android
1. Tap the `Watcher.apk` download link on your Android phone.
2. Open the downloaded file from your notifications or Files app.
3. If prompted, allow **Install unknown apps** for your browser, then tap **Install**.

## Local Development

### Prerequisites
- Android Studio (Meerkat / Narwhal or newer) with JDK 21
- Android SDK 36 (minSdk 24, targetSdk 36)

### Build & Run Locally
```bash
./gradlew :app:assembleDebug
```

### Run Unit Tests
```bash
./gradlew :app:testDebugUnitTest \
  --tests "com.example.data.DiscoveryAndWidgetLogicTest" \
  --tests "com.example.data.ai.MovieChatReplyParserTest" \
  --tests "com.example.data.model.WatchlistStatsCalculatorTest"
```

## Optional: Enable Google Cloud Sync & Watcher AI in GitHub Builds

Phone-only Watchlists, global streaming search, genre & rating filters, themes, Liquid Glass, Home Screen Widgets, stats, and shareable list links all work out of the box with zero secret setup.

If you also want Google Sign-In Cloud Sync and Firebase AI Logic inside APKs built on GitHub:
1. Open **Settings -> Secrets and variables -> Actions** in your GitHub repository.
2. Add a repository secret named `GOOGLE_SERVICES_JSON` containing the contents of your `app/google-services.json`.
3. Optionally add `DEBUG_KEYSTORE_BASE64` if you want consistent APK update signatures across builds.
4. Re-run the **Build & Share Watcher APK** workflow.
