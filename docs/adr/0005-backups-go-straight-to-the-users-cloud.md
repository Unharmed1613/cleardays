# Backups go straight to the user's cloud, with internet permission

cleardays backs up to Koofr, Google Drive or Dropbox by signing in there itself, as clearnotes does. For that it requests the internet permission and gives up the promise "no internet access" (decided by Timo on 24 December 2026). Android's Google backup becomes a switch that is off by default.

## Considered Options

- **Through Android's file picker, without internet permission** (as clearpass does): keeps the promise, but Google Drive and Dropbox offer apps no folder there, so the user would have to save every backup by hand.
- **WorkManager** for the daily backup: brings more permissions along (see ADR 0003). `JobScheduler` is enough.

## Consequences

- One cloud at a time. The way in lies encrypted in the `no_backup` folder, so it never reaches Google's backup or another phone.
- Each phone removes only its own old backups. Otherwise a new, still empty phone would push out those of the old one.
- The backups are not encrypted, and the app says so. Whoever can open the cloud can read them.
- Koofr has no PKCE yet, so its client secret is in the app and in this repository. Koofr allows that for apps without a server.
- Android has no switch for one app's backup, so `OptInBackupAgent` hands over nothing while it is off. The direct move to a new phone always works from Android 9 on.
- Google Drive needs Google Play services. Where they are missing it is not offered.
- A service is offered only once its key is in `CLOUD_KEYS`, see `docs/cloud-setup.md`.
