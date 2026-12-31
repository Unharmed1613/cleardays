# Registering cleardays with the cloud services

Each service has to know cleardays before anyone can connect. Until then the app does not offer it. The keys go into `CLOUD_KEYS` in `app/src/main/java/eu/cleardays/app/backup/SignIn.kt`; none of them is secret (see ADR 0005).

The debug build has a package name of its own, so it needs its own addresses.

## Koofr

1. app.koofr.net > Preferences > Developer > OAuth applications: new application, name `cleardays`.
2. Redirect URIs: `eu.cleardays.app://oauth/koofr` and `eu.cleardays.app.debug://oauth/koofr`
3. Scopes: `mounts.read files.read files.edit`
4. Client ID to `koofrId`, client secret to `koofrSecret`.
5. Ask Koofr to approve the application for public use, as for clearnotes.

## Dropbox

1. dropbox.com/developers/apps > Create app: Scoped access, **App folder**, name `cleardays`.
2. Permissions (`account_info.read` is always there, the app does not use it): `files.metadata.read`, `files.content.read`, `files.content.write`. Submit.
3. Settings > Redirect URIs: `eu.cleardays.app://oauth/dropbox` and `eu.cleardays.app.debug://oauth/dropbox`
4. App key to `dropboxKey`. The app secret is not needed.
5. Before the release: apply for production. In development, Dropbox limits how many people can connect.

## Google Drive

1. console.cloud.google.com: new project `cleardays`, enable the Google Drive API.
2. OAuth consent screen: external, name, home page and privacy policy, scope `https://www.googleapis.com/auth/drive.appdata` only.
3. Two OAuth clients of the type **Android**:
   - `eu.cleardays.app` with the SHA-1 of the app signing key (Play Console > App integrity)
   - `eu.cleardays.app.debug` with the SHA-1 of `keystore/debug.keystore`: `59:F3:80:C7:A8:6D:C7:BB:F2:10:30:72:3E:81:CB:C8:14:01:7F:74`
4. Publish the consent screen, or add the test accounts.
5. Set `googleDrive = true`. There is no key: Google knows the app by its package name and signature.
