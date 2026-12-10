# Zolie Android

Android client for Zolie (social feed, Clips, 18+ Sneh dating, messaging), built with Kotlin and Jetpack Compose against [Zolie-Api](https://github.com/cod-itor/Zolie-Api).

## Local Setup

1. **Get `google-services.json` privately** from the team (it is gitignored because this repo is public) and place it at:
    ```
    app/google-services.json
    ```
2. **Add your debug SHA-1** to Firebase Console → _Project Settings → Your apps → Zolie Android_ so Google Sign-In and Phone Auth work on your machine:
    ```bash
    keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android | grep SHA1
    ```
3. **Configure `local.properties`** (gitignored; see `local.properties.example`):
    ```properties
    API_BASE_URL=http://10.0.2.2:8080/api/v1/
    GOOGLE_WEB_CLIENT_ID=<web-client-id-from-firebase>
    ```
4. **Run `Zolie-Api` locally** (or point `API_BASE_URL` to the team's hosted URL):
    ```bash
    cd ../Zolie-Api
    docker compose up -d
    ./gradlew bootRun
    ```
5. Open this folder in Android Studio and run the `app` configuration:
    - **Emulator:** works out of the box with `http://10.0.2.2:8080/api/v1/`.
    - **Physical USB device:** enable USB debugging, run `adb -d reverse tcp:8080 tcp:8080`, and run the debug build — it automatically rewrites `10.0.2.2` to `127.0.0.1` in debug builds.
