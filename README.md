# NotificationHub

NotificationHub is a native Android app that signs users in with Google, registers the device's Firebase Cloud Messaging token with a backend API, and displays incoming FCM messages as Android notifications.

## Project Map

This Android repo is only one part of the NotificationHub system. Other related code lives in separate local repos/folders:

| Area | Local path | GitHub repo | Notes |
| --- | --- | --- | --- |
| Android app | `C:\projects\android\notificationhub` | `tommyNZ23/notificationhub` | Native Kotlin/Compose app. Notification taps open the app; tapping a message card opens the web inbox detail URL. |
| Web inbox | `X:\Personal\michael\Projects\katproductions.co.nz\notificationhub` | `tommyNZ23/katproductions-co-nz` | React + TypeScript inbox hosted at `https://notificationhub.katproductions.co.nz`. This is part of the katproductions website repo. |
| Lambda/API | `X:\Personal\michael\Projects\AWSLambda1` | `tommyNZ23/aws-lambdas` | BodyGood email parser, DynamoDB message persistence, SNS/FCM payload creation, and `NotificationHub.MessagesApi`. |
| AWS infrastructure | `C:\projects\aws-infrastructure` | `tommyNZ23/aws-infrastructure` | Terraform. Production root is `C:\projects\aws-infrastructure\environments\prod`. |

If a Codex session starts in this Android folder, check the other paths above before assuming the missing web/API/infrastructure code is unavailable. Likewise, if a session starts in any related repo, it can still be given fix instructions for another part of the NotificationHub system.

The BodyGood website repo is not part of the NotificationHub ecosystem.

Older copied working folders may exist, but are not canonical:

- `C:\projects\OLD_notificationhub-workspace` was the previous Terraform workspace. The canonical Terraform now lives in `C:\projects\aws-infrastructure`.
- `C:\projects\OLD_notificationhub-web-build` was a duplicate web build/staging copy. The canonical web app is under the katproductions repo above.

## System Overview

Inbound booking emails are stored in the existing S3 bucket `bodygood-inbound-email`. The BodyGood parser Lambda reads the raw email, extracts booking metadata, stores metadata in DynamoDB table `NotificationHubMessages`, and publishes push notifications. The Android app stores received notifications locally and displays them as booking cards. The protected web inbox reads message metadata and original raw email content through the Messages API.

The web inbox URL pattern is:

```text
https://notificationhub.katproductions.co.nz/?messageId=<messageId>
```

The raw original email is not duplicated; DynamoDB stores the source S3 bucket/key reference.

## Stack

- Kotlin
- Jetpack Compose
- Firebase Cloud Messaging
- Google Sign-In
- OkHttp
- Gradle Kotlin DSL

## Local Setup

1. Open the project in Android Studio.
2. Ensure `local.properties` points to your Android SDK.
3. Add the local NotificationHub backend values to `local.properties`:

   ```properties
   notificationHubApiBaseUrl=https://your-api.example.com/dev
   notificationHubSharedSecret=your-local-shared-secret
   ```

4. Place your Firebase `google-services.json` at:

   ```text
   app/google-services.json
   ```

5. Build the debug app:

   ```powershell
   .\gradlew.bat assembleDebug
   ```

## Git Notes

The following files are intentionally not tracked:

- `local.properties`
- `app/google-services.json`
- Gradle and Android build output
- keystores and signing config

Use environment variables `NOTIFICATION_HUB_API_BASE_URL` and `NOTIFICATION_HUB_SHARED_SECRET` in CI if you build outside Android Studio.

## FCM Token Refresh

After the user signs in successfully, the app stores the registered email locally. If Firebase later issues a new FCM token, `MyFirebaseMessagingService.onNewToken()` calls the backend `/update-device-token` route with that email and the new token so the SNS endpoint can be repaired without opening the app.
