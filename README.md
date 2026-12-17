# WAQQAR — Browse Beyond

Android browser project written in Kotlin. The supplied WAQQAR logo is included unchanged at `app/src/main/res/drawable/waqqar_logo.png`.

## Implemented in this source
- Android WebView browsing with address/search input.
- Google, Bing, DuckDuckGo and Yahoo search selection.
- Multiple tabs and private tabs (private tabs do not add URLs to browser history and use no-cache WebView settings).
- Persistent bookmarks and browsing history.
- DownloadManager integration and a download status list.
- Basic request-level ad/tracker host blocking.
- Google Translate page hand-off.
- QR scanning using ZXing.
- Voice search using Android speech recognition.
- Local password vault encrypted with AES-GCM and an Android Keystore key.
- Dark/light browser chrome.

## Build
Open this folder in Android Studio (Giraffe or newer), allow Gradle sync, then select **Build > Build Bundle(s) / APK(s) > Build APK(s)**. The generated debug APK is normally at `app/build/outputs/apk/debug/app-debug.apk`.

Requirements: JDK 17, Android SDK platform 35, Android Gradle Plugin 8.7.3. Gradle dependencies are resolved by Android Studio from Google Maven and Maven Central.

## Important scope notes
This is a real starter browser implementation, not a fully audited commercial browser. The ad/tracker filter is a basic hostname blocklist, not a comprehensive content blocker. Android WebView's own cookie/cache behavior still applies; private tabs are isolated from history and disable cache but are not a forensic-grade privacy boundary. The password vault encrypts stored values, but it is a basic local vault and does not yet provide autofill, biometric unlock, sync, or password generation. Translation opens Google's translation service. The interface currently has English labels; Arabic/English page content works, while full RTL interface localization is not yet implemented. Download status is listed, but in-app file preview/open controls are not included.

Before public release, add a privacy policy, test on target devices, audit WebView settings and permissions, and perform security review.
