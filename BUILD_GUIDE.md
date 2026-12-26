# Build Guide (phone only, no Android Studio)

You only need a free GitHub account and a browser on your phone.

## 1. Create the repository
1. In GitHub: **+ > New repository**. Name it `Mote`, keep it **Public** (private repos use limited free Actions minutes), tick *Add a README*, create it. The default branch must be `main`.

## 2. Add the workflow file first
GitHub's upload page skips hidden folders, so create the workflow by hand:
1. **Add file > Create new file**.
2. In the name box type exactly `.github/workflows/build-apk.yml` (typing `/` creates folders).
3. Paste the full contents of the `build-apk.yml` file you received. **Commit changes**.

## 3. Upload the project
Option A (simplest): upload `Mote-Android-Project.zip` itself (**Add file > Upload files**) and commit. GitHub does not unzip it; the workflow detects the ZIP and extracts it before building.

Option B: unzip on your phone and upload the folders/files (`app`, `gradle`, `gradlew`, `*.kts`, ...). The folder `gradle/wrapper` with `gradle-wrapper.jar` must be included.

## 4. Run it
Committing to `main` starts the build. Or: **Actions > Build Mote APK > Run workflow**. Takes roughly 5–12 minutes the first time.

## 5. Download and install
Open the finished run, scroll to **Artifacts**, download `Mote-debug-apk` (a ZIP containing `Mote-debug.apk`), extract, open the APK and allow "install unknown apps" for your browser/file manager.

## Optional: signed release
Add repository secrets (Settings > Secrets and variables > Actions): `MOTE_KEYSTORE_BASE64` (base64 of your .jks), `MOTE_KEYSTORE_PASSWORD`, `MOTE_KEY_ALIAS`, `MOTE_KEY_PASSWORD`. Without them the release APK is built **unsigned** and named `Mote-release-UNSIGNED-not-installable.apk`; use the debug APK instead.

## After installing
- Music widget/monitor needs **Notification access**. On Android 13+ a sideloaded app first needs: *Settings > Apps > Mote > ⋮ > Allow restricted settings*.
- Floating widgets need "Display over other apps".
- Set the live wallpaper from the Wallpaper screen.

## If the build fails
Open the red step and look for lines starting `e:` or "What went wrong". This first build is unverified, so please send me the error text and I will fix it. A failed dependency download is often fixed by re-running the job.

## What the workflow now gives you
- The job summary lists the first Kotlin/resource errors if the build fails.
- On failure the artifact `build-reports` contains the full Gradle log (`build-logs/debug.log`). Send me that text.
- If the Gradle wrapper jar is not recognised, the job warns and builds with Gradle 8.10.2 instead.
