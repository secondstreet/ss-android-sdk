# Copilot instructions

## Build, test, and lint

The project contains a root Android library and the `ss-sample-test` app module. It uses Gradle 8.4, Android Gradle Plugin 8.1.0, Kotlin 1.9.0, and Java 17.

Run commands from the repository root:

| Purpose | Windows | macOS/Linux |
|---|---|---|
| Build debug library | `.\gradlew.bat assembleDebug` | `./gradlew assembleDebug` |
| Build release library | `.\gradlew.bat assembleRelease` | `./gradlew assembleRelease` |
| Run unit tests | `.\gradlew.bat testDebugUnitTest` | `./gradlew testDebugUnitTest` |
| Run one unit test class | `.\gradlew.bat testDebugUnitTest --tests "com.secondstreet.sdk.ExampleTest"` | `./gradlew testDebugUnitTest --tests "com.secondstreet.sdk.ExampleTest"` |
| Run Android lint | `.\gradlew.bat lint` | `./gradlew lint` |

There are currently no checked-in unit or instrumentation tests. When adding tests, put local JVM tests under `src/test` and device/emulator tests under `src/androidTest`; substitute the fully qualified test class name in the single-test command.

## Architecture

- This repository builds and publishes the `com.secondstreet.sdk` Android library (`com.github.secondstreet:ss-android-sdk`). Its public entry point and integration surface is `PromotionKit`; `PromotionConfig`, `PromotionMode`, `PromotionListener`, and `PromotionError` define configuration and callback contracts.
- `PromotionKit.show` launches the manifest-declared `PromotionActivity`, which hosts a full-screen or height-limited WebView. `PromotionKit.attach` adds a floating button to the host Activity and opens the same promotion Activity when tapped.
- Inline embedding uses `PromotionKit.inline` to return a configured WebView. The deprecated `PromotionKit.inlineView` wraps it with a loading overlay but can clip resized content. Inline and Activity-backed paths use the `"PromotionBridge"` JavaScript interface; keep event names, callback behavior, and relevant WebView handling aligned across these surfaces.
- Web content is loaded from the production or QA embed URL assembled by `PromotionConfig.buildUrl` (or from `customUrl` for inline use). Link routing and file chooser result handling are factored into `PromotionLinkHandlingUtils`, `PromotionFileChooserUtils`, and `PromotionInlineFileChooserManager`; share or extend these helpers rather than duplicating platform handling.
- `PromotionInlineBridgeUtils` centralizes inline bridge message parsing, resize acknowledgements, and WebView scrolling. Inline scroll handling can also fall back to scrolling a native `ScrollView`/`NestedScrollView` parent in `PromotionKit`.
- Implementation is under `src/main/java/com/secondstreet/sdk`; the manifest and theme are under `src/main`. The manifest contributes the SDK Activity and network/file-related permissions to consuming apps.
- `ss-sample-test` exercises the display modes and listener callbacks. It defaults to the local SDK project; use `-PsampleSdkSource=jitpack` and optionally `-PsampleSdkVersion=<tag-or-commit>` to build it against JitPack. See the README for sample build commands.

## Repository-specific conventions

- Keep SDK-facing API types in `com.secondstreet.sdk` and implementation-only helpers/classes `internal` where possible.
- Build embed URLs through `PromotionConfig.buildUrl` for standard production/staging hosts. Inline callers may supply `customUrl`; preserve its `/embed/{promoId}/` path behavior.
- Web-to-native lifecycle events are relayed through `PromotionListener`. When changing bridge behavior, preserve the existing event aliases (`promotion_*` and `secondstreet:*`) on both the Activity and inline paths, and route unrecognized inline events through `onEvent`.
- UI/WebView operations and listener dispatch from JavaScript bridge callbacks must remain on the UI thread (`runOnUiThread`/`WebView.post`).
- Preserve the library's Android API 21 minimum and Java/Kotlin 17 compilation targets.
