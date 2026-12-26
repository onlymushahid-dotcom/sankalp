# Sankalp

Android keyboard + habit/urge toolkit + website blocker.

Two editions (same app id and signature, so one installs over the other):
- LITE: keyboard, website blocker (VPN DNS filter), habits, journal, usage alerts. No Accessibility
  service and no Device admin, so Google Play Protect does not block the install.
- FULL: LITE + Guard (Accessibility) and Device admin for uninstall / settings protection.

Build: push to `main`; GitHub Actions builds both. Artifacts: `Sankalp-LITE-apk`, `Sankalp-FULL-apk`.
Signing uses the bundled `app/debug.keystore`.

INTERNET is used only by the DNS filter, to forward allowed lookups to Cloudflare Family (1.1.1.3),
then 1.0.0.3, then 8.8.8.8.
