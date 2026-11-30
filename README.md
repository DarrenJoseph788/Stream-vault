# StreamVault Android

Native Kotlin + Jetpack Compose Android streaming & offline download app.

## Building an APK on GitHub Actions

Push this repository to GitHub to automatically build an installable APK via `.github/workflows/build-apk.yml`.

- **Automatic runs:** Triggers on pushes/PRs to `main` or `master`, on `v*` tag pushes, or manually from **Actions > Build Android APK > Run workflow**.
- **Download the APK:** Open the completed workflow run under **Actions** and download the `StreamVault-debug-apk` artifact (contains `app-debug.apk`).

### Optional GitHub Repository Secrets

Add any of the following under **Settings > Secrets and variables > Actions**:

| Secret | Purpose |
| --- | --- |
| `TMDB_API_KEY` | Pre-bundle your TMDB v3 API key into the APK |
| `ADMOB_APP_ID` | Your AdMob Application ID (defaults to Google test ID) |
| `ADMOB_BANNER_UNIT_ID` | Your AdMob Banner Ad Unit ID (defaults to Google test ID) |
| `ADMOB_INTERSTITIAL_UNIT_ID` | Your AdMob Interstitial Ad Unit ID (defaults to Google test ID) |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded upload keystore (`alias: upload`) to also build `app-release.apk` |
| `STORE_PASSWORD` | Release keystore password |
| `KEY_PASSWORD` | Release key password (`upload` alias) |
