# Sankalp

Android keyboard + habit/urge toolkit + website blocking through Private DNS.

Two editions (same app id and signature, so one installs over the other):
- LITE: keyboard, Private DNS helper, habits, journal, usage alerts. No Accessibility service and no
  Device admin, so Google Play Protect does not block the install.
- FULL: LITE + Guard (Accessibility), Device admin and WRITE_SECURE_SETTINGS (set Private DNS from the app after
  one adb grant) for uninstall / settings protection.

No INTERNET permission: the app never touches the network. DNS filtering is done by Android itself
(Settings, Private DNS) with a family-safe provider such as family-dns.cloudflare.com.

Build: push to `main`; GitHub Actions builds both. Artifacts: `Sankalp-LITE-apk`, `Sankalp-FULL-apk`.
Signing uses the bundled `app/debug.keystore`.
