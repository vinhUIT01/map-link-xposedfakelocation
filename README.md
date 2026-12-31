# Map Link

Android companion app that parses map share links, coordinates, and Open Location Codes (plus codes), then sends the resulting coordinates to a companion app on the same device via an explicit broadcast intent.

## Compatibility

Map Link is compatible with [XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation) (`com.noobexon.xposedfakelocation`). It uses XposedFakeLocation's external broadcast control interface:

- Receiver: `com.noobexon.xposedfakelocation/.manager.control.ControlReceiver`
- Set location action: `com.noobexon.xposedfakelocation.action.SET_LOCATION` with `latitude` (double), `longitude` (double), and `start` (boolean) extras
- Stop action: `com.noobexon.xposedfakelocation.action.STOP`

To use it, enable **Settings → External Control → Allow external broadcast control** in XposedFakeLocation, then share a Maps link, coordinate, or plus code to Map Link, or paste it into the app. Map Link checks that the receiver exists, is exported, and is not force-stopped before sending, and warns instead of reporting false success when External Control is off.

Map Link needs no root or location permission. It uses internet access to resolve short links and short plus codes.

## Security

**Map Link External Control is off by default.** Ordinary shares and opened links fill the input for review. Tap **Gửi tọa độ** to process them. Manual send and stop work without a Map Link token.

For automation, enable **External Control (Map Link)** and tap **Xem mã truy cập**. Long-press to copy the 256-bit token generated on first enable and stored in private app preferences. Disabling and re-enabling retains it. Clearing app data resets it and removes saved location history.

Trusted callers must explicitly target `vn.morton.maplink/.MainActivity` and include the token as a string extra named `vn.morton.maplink.extra.TOKEN` on every `ACTION_SEND` or `ACTION_VIEW`. Keep it out of URLs, shared text and logs. Disabled control or a missing or incorrect token prevents automatic resolution and sending. Existing confirmation prompts still apply.

**XposedFakeLocation has a separate External Control setting.** Its receiver is outside this repository. While that unauthenticated receiver is enabled, any local app can bypass Map Link and send SET_LOCATION or STOP directly. Keep it off when idle. Closing this gap requires authentication in XposedFakeLocation itself.

## Features

- Share sheet (`SEND text/plain`) and `VIEW` handling for `geo:` and Google Maps links
- Parses decimal coordinates, `geo:0,0?q=...`, `/@lat,lon`, `!3dlat!4dlon`, `!1d...!2d...`, DMS dropped pins, and `q=` / `query=` / `destination=` parameters
- Resolves short links (`maps.app.goo.gl`) by following redirects, unwraps consent pages, and falls back to HTML `center=` metadata for Place ID links
- Decodes full plus codes offline; recovers short plus codes using a Nominatim locality lookup
- Checks the target receiver exists, is exported, and is not force-stopped before sending, to avoid false success
- Confirmation dialog for uncertain sources (viewport center or recovered short plus code)
- Haversine distance and recommended wait estimate from the last sent point

## Build

Requires JDK 17 and Android SDK build-tools 36 / platform android-34.

```bash
export ANDROID_HOME=/path/to/android-sdk
export KEYSTORE_PASSWORD='your-keystore-password'
bash build.sh release
```

Signing credentials are read from environment variables only. For CI, store `KEYSTORE_PASSWORD` (and the keystore itself, if needed) in GitHub Actions secrets; never commit them. See `.env.example`.

## Tests

Run the parser and authentication tests on the JVM:

```bash
javac -cp "$ANDROID_HOME/platforms/android-34/android.jar" -d build/test-classes \
  src/vn/morton/maplink/MainActivity.java test/vn/morton/maplink/TestMain.java
java -cp "build/test-classes:$ANDROID_HOME/platforms/android-34/android.jar" \
  vn.morton.maplink.TestMain
```

## License

MIT
