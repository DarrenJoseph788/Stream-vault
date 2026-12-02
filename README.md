# SVTV Android

Native Kotlin + Jetpack Compose Android streaming & offline download app.

## Keyless TMDB Proxy & Secrets Setup (Pre-Bundled per Build)

Users never have to paste a TMDB URL or API key on install. Configure your proxy or key once in **AI Studio Secrets** and **GitHub Repository Secrets**, and SVTV bakes it into every built APK automatically:

1. Deploy the included Cloudflare Worker proxy in `tmdb-proxy/` so your TMDB key stays strictly on the server:
   ```bash
   cd tmdb-proxy
   npx wrangler secret put TMDB_API_KEY   # Paste your TMDB v3 API key here (stays on server)
   npx wrangler deploy                     # Outputs https://svtv-tmdb-proxy.<subdomain>.workers.dev
   ```
2. Set `TMDB_PROXY_URL` (or `TMDB_URL_KEY`) to your deployed worker URL in **AI Studio Secrets** and **GitHub Repository Secrets** (or set `TMDB_API_KEY` as a fallback).

## Building an APK on GitHub Actions

Push this repository to GitHub to automatically build an installable APK via `.github/workflows/build-apk.yml`.

- **Automatic runs:** Triggers on pushes/PRs to `main` or `master`, on `v*` tag pushes, or manually from **Actions > Build Android APK > Run workflow**.
- **Download the APK:** Open the completed workflow run under **Actions** and download the `SVTV-debug-apk` artifact (contains `app-debug.apk`).

### GitHub Repository Secrets

Add the following under **Settings > Secrets and variables > Actions** before running the workflow so every APK works out of the box:

| Secret | Purpose |
| --- | --- |
| `TMDB_PROXY_URL` (or `TMDB_URL_KEY`) | Public HTTPS URL of your `tmdb-proxy` worker (preferred; no API key in APK) |
| `TMDB_API_KEY` | Optional TMDB v3 API key fallback if `TMDB_PROXY_URL` is not set |
| `ADMOB_APP_ID` | Your AdMob Application ID (defaults to Google test ID) |
| `ADMOB_BANNER_UNIT_ID` | Your AdMob Banner Ad Unit ID (defaults to Google test ID) |
| `ADMOB_INTERSTITIAL_UNIT_ID` | Your AdMob Interstitial Ad Unit ID (defaults to Google test ID) |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded upload keystore (`alias: upload`) to also build `app-release.apk` |
| `STORE_PASSWORD` | Release keystore password |
| `KEY_PASSWORD` | Release key password (`upload` alias) |
