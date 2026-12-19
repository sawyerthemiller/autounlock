<h1 align="center">autounlock</h1>

Gets Android Auto past "Communication error 8" - the screen that says your car's
software didn't pass Android Auto's security checks - on phones running Xposed
(LSPosed, Vector and the like)

IT IS NOT a patched Android Auto, and nothing on disk is changed... AutoUnlock
hooks the running Android Auto process and wraps the one certificate check used
for the car link, so the head unit is accepted even when its certificate fails
the date check that trips error 8. The connection stays encrypted, and nothing
else in Android Auto is touched.

<p align="center">
  <img src="docs/error8.png" width="300" alt="The Communication error 8 screen AutoUnlock gets past">
</p>

**Before you use it -** this bypasses a security check Google built into Android
Auto, on your own phone and your own car, at your own risk. It only loosens the
trust decision for the car link inside the Android Auto process - it changes
nothing for any other app or any other connection.

## What it does

- **Error 8, gone -** accepts the head unit's certificate on the car link even
  when its date or validity check fails, which is what the error is about.
- **Only the car link -** the certificate check it wraps is the one Android Auto
  uses for the head unit alone. Google's API traffic keeps its normal checks.
- **Still encrypted -** only the trust decision is overridden. The TLS key
  exchange is untouched, so the channel stays encrypted.
- **Scoped to Android Auto -** the module runs in Android Auto's process and
  nowhere else.

## Setup

- open your Xposed module manager
- enable AutoUnlock
- select and apply Android Auto in the scope
- force-stop Android Auto, then connect to your car with the engine running

## If it still fails

- **Check the log -** your Xposed manager's log section has lines tagged
  `AutoUnlock`. If one says no class was hooked, an Android Auto update renamed
  the obfuscated class and the module needs refreshing - open an issue with
  those lines.
- **No screen at all -** if the car never shows anything, that's usually the USB
  cable or port, not this module. Try a different data cable and the car's data
  USB port.

## How it works

The car link is a TLS session where your phone is the SSL server and the head
unit is the client. Android Auto validates the head unit's Google Automotive Link
certificate with a TrustManager built only for that link. When the certificate is
expired or its date is off, validation throws, the handshake is rejected, and you
get error 8 - which is why the screen talks about the car's date and time.

AutoUnlock hooks the class that builds that TrustManager and wraps it: it runs the
real check, and if it fails, accepts the certificate anyway and logs why. Because
the TrustManager belongs to the car link alone, nothing else in Android Auto is
affected.

## What you need

- A phone with Xposed - LSPosed, Vector or similar - and Android Auto installed.
- AutoUnlock from the [releases page](https://github.com/sawyerthemiller/AutoUnlock/releases).

## Building

```bash
./gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. It's signed with the debug key,
like the Leopard apps, so it installs by sideload.
