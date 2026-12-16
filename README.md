# MemoDeck (Android)

Offline flashcard app: Jetpack Compose + Room + DataStore + WorkManager + Coil.
Supports Anki `.apkg` import (legacy/“older Anki versions” format), spaced repetition (SM-2 style) and Normal study mode.

## Build locally
1. Open this folder in Android Studio (Koala or newer, JDK 17).
2. Let Gradle sync (accept the prompt to create the Gradle wrapper if shown).
3. Build > Build APK(s) -> `app/build/outputs/apk/debug/app-debug.apk`
   or run `./gradlew assembleDebug`.

## Build in the cloud (GitHub Actions)
1. Create a GitHub repository and push the contents of this folder (including the hidden `.github` folder).
2. Open the repo's **Actions** tab -> **Build APK** -> *Run workflow* (it also runs on every push to main).
3. When it finishes, download the **MemoDeck-debug-apk** artifact, unzip it, and install `app-debug.apk` on your phone
   (allow "install unknown apps" for your browser/file manager).

Debug APKs are signed with the automatic debug key, which is fine for personal use.
