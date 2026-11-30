# SVTV Android

Native Kotlin + Jetpack Compose Android streaming & offline download app.

## Keyless TMDB Proxy Setup (No API Key in APK)

SVTV never compiles `TMDB_API_KEY` into the APK. Instead, deploy the included Cloudflare Worker proxy in `tmdb-proxy/` so your TMDB key stays strictly on the server:

```bash
cd tmdb-proxy
npx wrangler secret put TMDB_API_KEY   # Paste your TMDB v3 API key here (stays on server)
npx wrangler deploy                     # Outputs https://svtv-tmdb-proxy.<subdomain>.workers.dev
```

Then either:
- Set `TMDB_PROXY_URL` to your deployed worker URL in **AI Studio Secrets** / **GitHub Repository Secrets** (safe to bundle because it contains no secret key), **or**
- Paste your worker URL directly inside the app under **Settings > TMDB Connection**.

*(Users who prefer not to host a proxy can still paste a personal TMDB v3 API key in **Settings**, stored only on their device in DataStore and never compiled into the APK.)*

## Building an APK on GitHub Actions

Push this repository to GitHub to automatically build an installable APK via `.github/workflows/build-apk.yml`.

- **Automatic runs:** Triggers on pushes/PRs to `main` or `master`, on `v*` tag pushes, or manually from **Actions > Build Android APK > Run workflow**.
- **Download the APK:** Open the completed workflow run under **Actions** and download the `SVTV-debug-apk` artifact (contains `app-debug.apk`).

### Optional GitHub Repository Secrets

Add any of the following under **Settings > Secrets and variables > Actions**:

| Secret | Purpose |
| --- | --- |
| `TMDB_PROXY_URL` | Public HTTPS URL of your `tmdb-proxy` worker (no key compiled into APK) |
| `ADMOB_APP_ID` | Your AdMob Application ID (defaults to Google test ID) |
| `ADMOB_BANNER_UNIT_ID` | Your AdMob Banner Ad Unit ID (defaults to Google test ID) |
| `ADMOB_INTERSTITIAL_UNIT_ID` | Your AdMob Interstitial Ad Unit ID (defaults to Google test ID) |
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded upload keystore (`alias: upload`) to also build `app-release.apk` |
| `STORE_PASSWORD` | Release keystore password |
| `KEY_PASSWORD` | Release key password (`upload` alias) |
