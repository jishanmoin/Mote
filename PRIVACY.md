# Privacy

- No telemetry, analytics, ads or crash reporting. No accounts.
- All settings are stored on the device (DataStore). `allowBackup` is off.
- **Network** is used only for the optional weather feature (off by default): the city you search and its coordinates are sent to Open-Meteo (open-meteo.com), which needs no API key. Nothing else goes online.
- **Glass weather widgets** (optional): the coordinates of the place you chose (a searched city, or your approximate position if you pick "My location") are sent to Open-Meteo for the forecast and to Open-Meteo's air-quality service. No account, no key, no identifiers beyond what any HTTPS request carries. Mote asks for the approximate-location permission only in the widget settings, reads the position only while Mote is on screen (settings, or the see-through screen after you tap a "My location" widget), never in the background, and keeps the last position on the phone only. Weather data is cached on the phone.
- **Personalise and Productivity widgets** (personal card, countdowns, habits, bookmarks, QR codes, text plates): everything you type, including the optional photo, stays on this phone in Mote's private storage. These features have no network code and ask for no permission. The photo is chosen with the system picker (Mote never gets access to your gallery). A QR image leaves the app only when you press Share or Save image. The card's buttons, bookmarks and QR links are opened by other apps only when you tap them; Mote itself never contacts those addresses. The button Delete all my personal data in the card editor erases all of it, including the photo.
- **Notification access** is used only to obtain media-session info (track, artist, play state) for the music widget. Mote does not read, store or send notification content.
- **Display over other apps** is used only to draw the floating widgets you enable.
- **Media** you pick is accessed through the system picker and used only to set wallpapers; it is not uploaded.
- Mote does not interact with the lock screen's authentication (PIN, pattern, password, biometrics).
- **Clear data** in Settings erases Mote's stored settings.

- **Health widgets** (steps, water): the step count is read from your phone's own step sensor, only while a widget refreshes, using the "Physical activity" permission you grant in the widget editor. Step totals, goals and your water log stay in Mote's private storage and are never uploaded. "Delete my health data" in the editor erases them.
- **Bluetooth widget:** uses the "Nearby devices" permission (Android 12+) only to see the name of your connected audio device and to read its battery level through the standard Bluetooth battery service. The name and level stay on the phone. Mote does not scan for devices and does not use location for this.

## Quick Settings widgets (Phase 2E-2)

- The widgets read your phone's current settings (Wi-Fi, Bluetooth, volume, brightness, ringer mode, torch, Do Not Disturb, location on/off, airplane mode) only to draw themselves. These values stay on the phone and are never uploaded or logged. Nothing is read from the network.
- No location, phone-state, contacts or Bluetooth-scan permission is used. "Location" only shows whether the system location switch is on.
- "Modify system settings" and Do Not Disturb access are special permissions you grant yourself on a system page, and only when you tap a tile that needs them. Mote uses them solely for brightness, auto-rotate, silent mode and Do Not Disturb, and you can revoke them in Android settings at any time.
- The only thing saved is which design and colour each widget uses, in the app's private storage.
