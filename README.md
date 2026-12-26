# Sankalp

Android keyboard + habit/urge toolkit + website blocker.

Build: push to `main`, GitHub Actions builds the debug APK (Actions tab, artifact `Sankalp-debug-apk`).
Signing uses the bundled `app/debug.keystore`, so every new APK installs over the old one and keeps data.

Permissions: INTERNET is used only by the DNS filter, to forward allowed DNS lookups to
Cloudflare Family (1.1.1.3), then 1.0.0.3, then 8.8.8.8. Nothing else leaves the phone.

Setup order: keyboard enable + default, then Mode tab: Website blocker, Device admin,
Allow restricted settings (Android 13+), Guard (Accessibility), and last Protection ARM.
