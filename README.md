# SPIKE Remote

A remote control for LEGO® Education SPIKE™ Prime. Drive your model over Bluetooth from a Linux desktop or an Android tablet, with the screen, a keyboard or a game controller.

The app's own text is in Danish.

## What it does

- Drives two wheels with one stick (Joystick) or one stick per wheel (Tank)
- Runs extra motors: the right stick controls one helper motor at a time, and the D-pad can control others
- Lets you choose what each of the hub's six ports does, reverse a motor and test it
- Has seven gears and slows down in turns
- Shows every motor, stick and button live on screen

## Requirements

- A SPIKE Prime hub with **SPIKE App 3 firmware** (tested with 1.8.149)
- Linux with BlueZ, or Android 8.0 or later
- To build: JDK 27 and Gradle, both listed in `mise.toml`, and the Android SDK

## Run on Linux

```bash
./gradlew :desktopApp:run
```

Turn on the hub, press its Bluetooth button so it blinks, and press **Forbind** (Connect). The default hub name is `Hupsi`; change it under **Indstillinger** (Settings), or leave it empty to use the first SPIKE hub found.

When it connects, the app uploads a small MicroPython program to the hub. This **overwrites the chosen program slot**, 19 by default. The slot can be changed in the settings.

## Build for Android

```bash
./gradlew :androidApp:assembleRelease
```

The APK is written to `androidApp/build/outputs/apk/release/`. It is signed with the local debug key, so it is meant for your own devices.

## Controls

Button names follow the Nintendo Switch Pro Controller, which is the controller the app has been tested with on Linux.

| Control | Action |
|---|---|
| Left stick | Drive and turn |
| Right stick | Run the selected helper motor |
| L / ZL | Next / previous helper motor |
| X / Y | Select the helper motor assigned to the button |
| R / ZR | Gear up / down |
| D-pad | Run motors assigned to it |
| A or B | Stop |

In Tank mode, the right stick drives the right wheel, so helper motors on that stick are not available.

On a keyboard, use the arrow keys or WASD to drive and the space bar to stop.

## How it works

The app talks to the hub with LEGO's [SPIKE Prime protocol](https://lego.github.io/spike-prime-docs/) over Bluetooth Low Energy. The uploaded program receives motor speeds as JSON and stops the motors if it hears nothing for about half a second.

| Folder | Contents |
|---|---|
| `shared` | Protocol, driving logic, user interface and the hub program |
| `desktopApp` | Linux app |
| `androidApp` | Android app |

Run the tests with:

```bash
./gradlew :shared:jvmTest
```

## Disclaimer

LEGO® and SPIKE™ are trademarks of the LEGO Group, which does not sponsor, authorize or endorse this project.
