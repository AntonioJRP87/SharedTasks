# SharedTasks

Mobile app for iOS and Android that lets a couple split household chores that have a deadline, such as the car inspection, insurance or the boiler check, and choose who takes care of each one. The app reminds them in time (30 days before, 7 days before and on the due date) and, if the date passes, it also notifies the partner so they can sort it out together.

It is built with Kotlin Multiplatform and Compose Multiplatform, with Firebase as the backend (Auth, Firestore, Remote Config, Crashlytics and Messaging) and Koin for dependency injection.

## Requirements

- Android Studio
- JDK
- Xcode (Mac only, needed to build the iOS app)

## Firebase files (not in the repo)

The Firebase configuration files contain project keys, so they are in `.gitignore` and **are not uploaded to the repository**. When cloning the project on a new machine you have to get them and place them by hand. Without them the app does not build or crashes on launch.

There are two environments, each with its own Firebase project:

| Environment | Firebase project | Android | iOS |
| --- | --- | --- | --- |
| Development | `shared-tasks-dev` | `androidApp/src/dev/google-services.json` | `iosApp/Firebase/Dev/GoogleService-Info.plist` |
| Production | `shared-tasks-prod` | `androidApp/src/prod/google-services.json` | `iosApp/Firebase/Prod/GoogleService-Info.plist` |

### How to get them

1. Go to the [Firebase console](https://console.firebase.google.com) and open the environment's project.
2. Click the gear next to "Project Overview" and go to **Project settings**.
3. In the **General** tab, scroll down to "Your apps".
4. In the Android app, click **Download google-services.json**.
5. In the iOS app, click **Download GoogleService-Info.plist**.
6. Copy each file to its path in the table, keeping the exact name.

Repeat the process with the other project.

### Which app belongs to each environment

| | Development | Production |
| --- | --- | --- |
| Android | `com.antonio.sharedtasks.dev` | `com.antonio.sharedtasks` |
| iOS | `com.antonio.sharedtasks.SharedTasks.dev` | `com.antonio.sharedtasks.SharedTasks` |

Thanks to this, both versions can be installed at the same time on the same phone.

## How to run

### Android

Choose the build variant (`devDebug` or `prodDebug`) in Android Studio, or use Gradle:

```
./gradlew :androidApp:assembleDevDebug
./gradlew :androidApp:assembleProdDebug
```

### iOS

Open the `iosApp` folder in Xcode and select the `iosApp-Dev` or `iosApp-Prod` scheme. The iOS app is run from Xcode.

Do not choose a development team from Android Studio: it would change the Bundle ID and the app would stop matching the one registered in Firebase.

### Checking that it works

The app must open without crashing, on both Android and iOS. For now the screen looks empty, with only the background color, because there is no functionality on it yet.

If it crashes on launch, most likely one of the files from the previous section is missing or in the wrong path. The specific error shows in Logcat (Android) or in the Xcode console (iOS).

## Architecture tests

The `architecture-test` module checks that the project layers are respected. To run them:

```
./gradlew :architecture-test:test --rerun
```

`--rerun` forces Gradle to run the tests again instead of reusing a cached result.

## Project structure

- `domain`: business rules, with no platform or Koin dependencies.
- `data`: data access (Firebase) and repositories. Registers its dependencies in `dataModule`.
- `presentation`: screens and presentation logic. Registers its dependencies in `presentationModule`.
- `shared`: common entry point for Android and iOS with Compose Multiplatform. Contains `initKoin`, which joins the modules and starts Koin.
- `androidApp`: Android application, with the `dev` and `prod` flavors. Starts Koin from the `Application` class.
- `iosApp`: iOS application, with the `Dev` and `Prod` configurations and schemes. Starts Koin from `iOSApp.swift`.
- `architecture-test`: tests that check the architecture is respected.

## Known limitations

- Push notifications on iOS need a paid Apple Developer account (APNs), so for now they only work on Android.
