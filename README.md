# SS-Android-SDK

Native Android SDK for embedding SecondStreet promotions inside any Android app — no browser takeover.

---

## Installation

### Step 1 — Add JitPack to `settings.gradle`
```gradle
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url 'https://jitpack.io' }
    }
}
```

### Step 2 — Add dependency to `app/build.gradle`

Use a JitPack tag or commit that contains the SDK changes you need:

```gradle
dependencies {
    implementation 'com.github.secondstreet:ss-android-sdk:0.0.6'
}
```

---

## Usage

Examples use the SDK types in `com.secondstreet.sdk` (`PromotionKit`, `PromotionConfig`, `PromotionMode`, `PromotionListener`, and `PromotionError`).

### Simple open
```kotlin
PromotionKit.show(
    activity = this,
    promoId  = "your-promo-id"
)
```

### With test server
```kotlin
PromotionKit.show(
    activity = this,
    promoId  = "your-promo-id",
    testServer = "staging"  // Uses https://consumer-qa-staging.secondstreetapp.com
)
```

### Floating button
```kotlin
PromotionKit.attach(
    activity      = this,
    promoId       = "your-promo-id",
    mode          = PromotionMode.FloatingButton(
        icon  = "🎁",
        label = "Win a Prize"
    ),
    heightPercent = 90
)
```

For custom colors, use a `PromotionConfig`:

```kotlin
val config = PromotionConfig(
    promoId = "your-promo-id",
    mode = PromotionMode.FloatingButton(
        icon = "🎁",
        label = "Win a Prize",
        buttonColor = android.graphics.Color.BLUE
    ),
    accentColor = android.graphics.Color.parseColor("#6200EE"),
    heightPercent = 90
)
PromotionKit.attach(activity = this, config = config)
```

### With callbacks
```kotlin
PromotionKit.show(
    activity = this,
    promoId  = "your-promo-id",
    listener = object : PromotionListener {
        override fun onLoad(promoId: String) { }
        override fun onComplete(promoId: String, reward: Map<String, Any>?) {
            val coupon = reward?.get("couponCode") as? String
        }
        override fun onClose(promoId: String) { }
        override fun onError(promoId: String, error: PromotionError) { }
        override fun onEvent(promoId: String, eventName: String, data: Map<String, Any>?) { }
    }
)
```

`onLoad` can be called for both a finished page load and a promotion-ready event. Activity-backed promotions share a listener stored by `PromotionKit`, so opening or attaching another promotion, including an inline one, can replace the listener used by an earlier Activity. Inline views use their own supplied listener.

### Inline in a scrollable page

Use `inline(...)` to add the WebView directly to a layout that can grow, such as a vertical layout inside a `ScrollView`. Place any native app content before or after it in that layout.

```kotlin
val promotionView = PromotionKit.inline(
    context = this,
    promoId = "your-promo-id",
    testServer = "staging", // Omit for production
    heightDp = 420,
    listener = object : PromotionListener {
        override fun onLoad(promoId: String) {}
        override fun onComplete(promoId: String, reward: Map<String, Any>?) {}
        override fun onClose(promoId: String) {}
        override fun onError(promoId: String, error: PromotionError) {}
    }
)

container.addView(promotionView)
```

`heightDp` is the initial minimum, not a fixed height; the SDK uses at least 300 dp. The WebView can grow or shrink above that minimum when the promotion sends `resize` events. The surrounding layout must allow it to grow; avoid placing it inside a fixed-height, clipping parent. The WebView shows an SDK loading indicator unless an `onLoadingStateChanged` callback is supplied.

For inline file uploads, pass an Activity context backed by a `FragmentActivity`, such as an `AppCompatActivity`.

The host owns the returned WebView: remove it from its parent and call `destroy()` when it is no longer needed. Supplying `onLoadingStateChanged` disables the SDK-drawn loader and lets the host show its own loading UI.

Inline `onReceivedError` currently stops the loading state but does not forward network errors to `PromotionListener.onError`; other inline errors may be reported or delivered as raw events. Activity-backed and inline callback behavior therefore differs.

### Fixed-height inline testing

`inline(...)` does not provide a fixed-height mode: it can change the WebView's height in response to promotion resize events. The sample app includes a **Fixed-height WebView with internal scrolling** experiment that constrains both the viewport and WebView and directs swipes inside the promotion to the WebView. Swipe outside the promotion to scroll the surrounding app page.

This is sample-only behavior, not an SDK configuration option. Its forced height can differ from the height acknowledged to the promotion, and results can vary with the promotion's layout and gestures. See `ss-sample-test\src\main\java\com\secondstreet\sample\InlineExperiments.kt` to evaluate the approach in a host app.

### Detecting SDK display mode in the promotion

The bridge is registered before the promotion loads. Read the mode synchronously:

```typescript
const displayMode = window.PromotionBridge?.getDisplayMode?.();
const isInline = displayMode === 'inline';
const isFloating = displayMode === 'floating';
const isDirect = displayMode === 'direct';
```

`inline` covers `inline()` and the deprecated `inlineView()` wrapper, `floating` identifies the Activity launched with a `PromotionMode.FloatingButton` configuration, and `direct` identifies a direct Activity configuration. The value describes the SDK presentation, not whether the floating button is currently visible.

For a typed promotion bridge, add this optional method to its existing declaration:

```typescript
getDisplayMode?: () => 'inline' | 'floating' | 'direct';
```

Older SDKs and non-SDK embeds may not expose this method, so keep the optional checks. This API requires a build containing these changes; it is not added to already-published artifacts.

### Android-to-promotion scroll messages

The local SDK sends scroll updates into the promotion's top-level window using `window.postMessage()`. This is separate from `window.PromotionBridge.postMessage()`, which sends promotion commands such as `scrollTo` to Android.

The message is a JavaScript object (not a JSON string):

```javascript
{
  event: 'scroll',
  data: {
    scrollX: 0,
    scrollY: 320,
    innerScrollY: 320,
    innerWidth: 390,
    innerHeight: 680,
    iframeOffset: 0,
    isNative: false
  }
}
```

Values above are illustrative. All coordinates are CSS pixels, converted using the document's current `window.innerWidth` and the WebView's native width:

| Field | Meaning |
|---|---|
| `innerScrollY` | Internal WebView scroll minus the WebView's top relative to the visible Android window; can be negative when the promotion is below the viewport |
| `scrollX`, `scrollY` | Accumulated native ancestor scroll minus the WebView's viewport-relative position, plus its internal scroll; follows the supplied iframe sender's formula with a zero body scroll offset |
| `innerWidth`, `innerHeight` | Visible Android window dimensions, not the expanded WebView's content height |
| `iframeOffset` | First geometrically visible WebView top position in the viewport, rounded up; zero if outside the iframe sender's 0–499 CSS-pixel scan range or not visible |
| `isNative` | `false`, matching the embedded-promotion payload convention |

Updates cover ancestor scrolling, internal WebView scrolling, and layout/viewport changes in inline and Activity-backed promotions. An initial update is sent after page load. Changed geometry is sampled before drawing and messages are coalesced to at most one per display frame; unchanged geometry is not resent. Observation stops on detach and resumes on reattach. Native overlay occlusion is not hit-tested, so `iframeOffset` is a geometric approximation of the browser sender's `elementFromPoint` scan.

The promotion must subscribe to the browser's `message` event and validate `event.data.event === 'scroll'` and its payload; the SDK does not implement that receiver or dispatch a custom DOM `scroll` event. A `scroll` message reports position, not scroll completion. These SDK changes are local and are not included in the published `0.0.7` artifact; build the sample with `'-PsampleSdkSource=local'` to exercise them.

---

## Parameters

| Parameter | Type | Default | Description |
|---|---|---|---|
| `promoId` | String | required | Your promotion ID |
| `testServer` | String? | null | Optional test server name (uses consumer-qa-{testServer}.secondstreetapp.com) |
| `heightPercent` | Int | 100 | Activity height %; use 1–100 (100 = full, 90 = 90%) |
| `mode` | `PromotionMode` | `Direct` in `PromotionConfig`; `FloatingButton()` in `attach` | `attach` adds a button for `FloatingButton`; a config with `Direct` opens the Activity |
| `accentColor` | Int | `#6200EE` | `PromotionConfig` color for the Activity close button and default floating button |
| `icon` | String | `🎁` | Floating button text/icon |
| `label` | String? | null | Optional floating button label |
| `buttonColor` | Int? | null | Floating button color; defaults to `accentColor` |
| `heightDp` | Int | 400 | Initial inline minimum height in dp (at least 300 dp) |
| `customUrl` | String? | null | Base URL override via `PromotionConfig` for Activity/floating modes, or the `inline()` argument; the SDK appends `/embed/{promoId}/` |
| `topOffset` | Float | 0 | Fallback top offset for selector scrolling, in CSS pixels; event-provided offsets take precedence |
| `listener` | PromotionListener? | null | Optional callback listener for events |
| `onLoadingStateChanged` | `((Boolean) -> Unit)?` | null | Inline-only callback: `true` while loading, `false` when loading ends |

## Base URLs

- **Production**: `https://consumer.secondstreetapp.com`
- **Staging**: `https://consumer-qa-{testServer}.secondstreetapp.com` (when testServer is provided)

---

## Requirements
- Android API 21+
- The library manifest contributes the promotion Activity and `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_EXTERNAL_STORAGE`, and `CAMERA` permissions to the host app via manifest merging. Review the merged manifest for your app.

## Sample app

The `ss-sample-test` Android app exercises the SDK with a promotion ID or UUID and an optional test server. It provides floating button and inline modes and displays listener events. The inline preview uses `PromotionKit.inline()` and shows scrollable native app content before and after the promotion. Its initial height is a minimum; the WebView can grow when the promotion sends resize events.

The sample also includes a fixed-height WebView with internal scrolling. This sample-only experiment requires at least 300 dp; actual behavior depends on the promotion's resize events and page layout.

The sample uses the local SDK project by default:

```powershell
.\gradlew.bat :ss-sample-test:assembleDebug
```

To build against JitPack instead, select the source at build time (not in the running app):

```powershell
.\gradlew.bat :ss-sample-test:assembleDebug -PsampleSdkSource=jitpack -PsampleSdkVersion=0.0.6
```

`sampleSdkVersion` defaults to `0.0.6` and may be changed to another published tag or commit that supports the sample's SDK APIs. JitPack builds use that published version, not local SDK changes. For macOS/Linux, use `./gradlew` in place of `.\gradlew.bat`. Open the project in Android Studio and run the `ss-sample-test` configuration, or install the debug APK from `ss-sample-test/build/outputs/apk/debug/`.

The sample permits HTTP custom URLs to support testing; use HTTPS in production apps.
