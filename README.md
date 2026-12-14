# KelasYar (کلاس یار) — Android 1.2

Opens your online class on time and logs you in with your national ID. Everything stays on the phone (no server, no account).

## What is new in 1.2 (new interface, same icons and logo)
- **Home** redesigned: large colour hero card with live countdown, a new **Today** list (every class of the day with its state: finished / in progress / starts at …), weekday in the header, Telegram / YouTube cards.
- **Classes**: new cards with a big start/end time block, days, next session, login badges, and one row of actions (Open · Edit · Delete). Class counter under the title.
- **Settings**: grouped cards with icon headers; options are now segmented buttons instead of chips; the colour picker shows a check on the chosen colour; language cards highlight the selected language.
- **Add / edit class**: top bar with close button, step cards with icons, big time buttons, rounded fields with icons, and a fixed **Save** bar at the bottom.
- New softer palette, rounder shapes (14 / 18 / 28 dp), flat white cards on a tinted page, light and dark tuned again for all 5 accent colours.
- Class screen: refined floating timer pill and login banner.
- Nothing changed in how classes open, login or reminders work. Version 1.2 installs over 1.1 and keeps your data.

## What was new in 1.1
- New logo, new look: Material 3 design, bottom tab bar (Home · Classes · Settings), light / dark / system theme and 5 colour themes.
- Persian and English inside the app (with flags), switchable any time; the notification follows the same language.
- Home: next class with a live countdown, "in progress" state, setup checklist, Telegram and YouTube cards with logos.
- Add-class screen redesigned in sections. **Login helper** (the old "Advanced"): tap *Pick on page* and touch the ID box or Login button once, no CSS needed.
- Class opens **full screen**; the page can use the **camera and microphone** (permission asked once, https pages only); file upload, fullscreen video, desktop-site switch and a small menu were added.
- Class timer: counts down to the end time (or counts up since the start), colour white / yellow / black.
- Faster: encrypted preferences are created once, alarms are re-armed only when something changes, release build is shrunk by R8.
- Bug fixes: the login script could type the national ID into a chat box and press random buttons after you were in; the setup card showed even when nothing was missing; "use for all classes" was switched off by editing any other class; the timer showed on days without a class; a repeated alarm reloaded the class page; Persian-keyboard digits were rejected; cookies for pages that log in inside a frame; links like tel: / intent: failed.

## Get the APK (no Android Studio needed)
1. Create a repository on github.com (name: `KelasYar`).
2. Extract this zip. In the repository press **Add file → Upload files** and drag the **contents** of the `KelasYar` folder
   (`app`, `.github`, `store`, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, …), then **Commit changes**.
   If `.github` did not upload: **Add file → Create new file**, name it `.github/workflows/build.yml` and paste the file's text.
3. Open the **Actions** tab → the build runs (about 4–8 minutes) → open the finished run → download at the bottom:
   - **KelasYar-apk-optimized** (smaller, faster; use this one), or
   - **KelasYar-apk** (debug build; use it if the optimized one is missing).
4. Unzip it and install the `.apk` on the phone (allow "install unknown apps").
   Version 1.2 installs over 1.1 / 1.0 (same package name).

## First run on the phone
Allow notifications, remove battery limits, allow full-screen alerts and camera / microphone (the Home tab shows only what is still needed).
On Xiaomi / Huawei / Oppo / Vivo / Samsung also allow "Auto-start" and "Unrestricted battery".

Telegram: https://t.me/KelasYar123 · YouTube: https://www.youtube.com/@KelasYar
