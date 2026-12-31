# Todoist Geo

A personal Android app that shows your Todoist tasks when you arrive somewhere. You save
places and give each one a Todoist label. When you arrive, a notification lists the active
tasks with that label.

## How it works

1. Each place is registered as a geofence with Google Play Services.
2. After about 2 minutes inside a place's radius (150 m by default), Play Services wakes the app.
3. A WorkManager job waits for a connection, fetches the tasks for that label, and shows them.
   If no tasks match, there is no notification.

Good to know:

- Alerts can take several minutes. Android batches location checks to save battery.
- Saving a place while you're there doesn't alert you. It starts with your next arrival.
- If the phone stays offline for more than 2 hours after an arrival, that alert is dropped.
- Places are registered again after a reboot, an app update, or location being turned off and on.
  If you force-stop the app, open it once to start it again.

**Battery:** Play Services does the monitoring, mostly from cell and Wi-Fi signals. The app has
no always-running service and uses GPS only when you tap "I'm here now".

## Your Todoist token

You paste the token into the app, which encrypts it with a key held in the Android Keystore.
It is never in the source, `local.properties`, or the build. (A token supplied at build time
would be readable inside the app file uploaded to Play.)

In Todoist, the token is under **Settings > Integrations > Developer**.

## Build

You need Android Studio with Android SDK Platform 36. The app runs on Android 12 or later.

Open the folder in Android Studio and press Run. For the command line, first point Gradle at
Android Studio's Java and your SDK (Android Studio creates `local.properties` for you):

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
```

Then:

```bash
./gradlew testDebugUnitTest lintDebug   # tests and lint
./gradlew installDebug                  # install on a connected phone
```

A debug install and a Play install are signed differently, so uninstall one before installing
the other. Uninstalling deletes your places and token.

## First run

1. Follow the cards at the top of the screen: notifications, precise location, then
   **Allow all the time**.
2. Tap **Todoist token** and paste your token.
3. Tap **Add place**. Use **I'm here now**, or paste coordinates from Google Maps.

## Publish to Play internal testing

### 1. Create an upload key (once)

```bash
keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Create `keystore.properties` in the project root:

```properties
storeFile=upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

Both files are gitignored. Back them up somewhere private.

### 2. Build the bundle

Raise `versionCode` in `app/build.gradle.kts` for every upload after the first, then:

```bash
./gradlew bundleRelease
```

The result is `app/build/outputs/bundle/release/app-release.aab`. Without
`keystore.properties` it is unsigned, and Play will reject it.

### 3. Upload it

The application ID, `io.github.cbibbs.todoistgeo`, is permanent after the first upload. To
change it, edit `applicationId` before then.

1. In [Play Console](https://play.google.com/console), create an app and accept Play App Signing.
2. Go to **Testing > Internal testing**. Under **Testers**, create an email list containing the
   Google account on your phone.
3. Create a release, upload the `.aab`, and roll it out.
4. Open the tester opt-in link on your phone, accept, and install from Play.

### Background location declaration

Play asks for a declaration when an app uses background location
(**App content > Sensitive app permissions > Location permissions**).
[Google's policy page](https://support.google.com/googleplay/android-developer/answer/9799150)
doesn't exempt internal testing, although its
[testing page](https://support.google.com/googleplay/android-developer/answer/9845334) says
internal tests "might not be subject to" the usual reviews. If Play Console asks, you'll need:

- **Feature:** arrival reminders, which must work while the app is closed.
- **Video:** about 30 seconds showing the "Allow location all the time" card, Android's
  permission screen, and an arrival notification.
- **Privacy policy URL:** Google asks for one that covers location and is also linked inside the
  app. The section below is a starting point; the app doesn't link to a policy yet.

## Privacy

The app uses your location, including in the background, only to detect arrival at places you
saved. Google Play Services does the detection. Places and the encrypted token are stored on the
phone and excluded from backups. The app sends Todoist your token and the label being looked up,
never your location. It has no analytics or ads.
