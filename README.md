# Family Cinema app

1. Make a private GitHub repository for the app.
2. Copy the *contents* of this folder into the repository root, including `.github/`.
3. Set **Settings → Secrets and variables → Actions → Variables → `SERVER_URL`** to the Render HTTPS service URL.
4. Run **Actions → APK → Run workflow** and download the `family-cinema-apk` artifact.

This workflow creates a debug/test APK. Test the updated app on the actual phones before regular use. Earphones are recommended to reduce audio feedback. The app is landscape-only and connects to the configured server; the server URL must be set before building.
