# Screentime for Kids

**English** · [简体中文](README.zh-CN.md)

Screentime for Kids helps families set daily viewing hours, limit total screen time, and schedule breaks on Android TV. It works offline and supports a TV remote. It follows the TV’s language by default and falls back to English.

## Getting started

1. Open **Screentime for Kids**. Enter either integer solution to the equation on screen to access settings.
2. Set the start time, bedtime, daily limit, continuous viewing limit, and break duration. Choose **Every day** or **School days and weekends**. The app saves changes automatically.
3. By default, the timer counts all screen-on time during viewing hours. To count only specific apps, open **Choose apps to track**, select the apps, and choose **Save**.
4. Select **Start monitoring** and allow the app to display over other apps. Enable **Start on boot** if you want monitoring to resume after a restart.

## Language

Open **Language** in the upper-right corner of the settings screen. Choose **Follow system**, **English**, or **简体中文** and press OK. The app remembers your choice and uses it for menus, reminders, and monitoring notifications. The TV’s language stays the same.

## School days and weekends

Choose **Every day** (the default) to use one schedule all week. Select **School days and weekends** and press OK to see two columns side by side, with Monday–Friday on the left and Saturday–Sunday on the right. Use the remote’s left and right buttons to move between columns, then press OK to edit a setting.

The first time you choose separate schedules, both columns inherit your current settings. You can switch back to **Every day** at any time. The app keeps all three schedules and today’s usage when you switch modes.

The left panel always shows the schedule in effect today. You can edit the other schedule without activating it. The app uses the TV’s local calendar day, including for bedtime. App selection and start on boot apply to all schedules.

## How the timer works

The start time must be earlier than bedtime on the same day. Daily usage resets at midnight in the TV’s local time zone.

| Setting | Default | What happens |
| --- | --- | --- |
| Start time | 07:00 | Viewing is blocked until this time. |
| Bedtime | 21:00 | The timer stops and the bedtime screen appears. |
| Daily limit | 120 minutes | Viewing stops when the daily total reaches this limit. Set it to 0 to block viewing for the day. |
| Continuous viewing limit | 60 minutes | A break begins when the session reaches this limit. |
| Break duration | 15 minutes | Once the countdown ends, select **Continue watching** to start a new session. |

- **Light reminder.** The first time the screen is on during viewing hours each day, the app asks you to turn on the lights. The timer waits for confirmation. Once confirmed, the reminder stays off for the rest of the day.
- **Pausing.** Turning off the screen or leaving a selected app pauses both timers. They resume where they left off. App selection only affects which minutes count. Schedule restrictions, breaks, and daily limits still cover the entire TV screen.
- **Overlapping limits.** Bedtime takes priority over the daily limit, which takes priority over breaks. Finishing a break resets only the continuous viewing timer.
- **Early viewing.** Solve an equation before the scheduled start time to watch until then. Early viewing counts toward neither the daily limit nor the continuous viewing limit. At the start time, normal rules resume, including the light reminder if you have not confirmed it yet.
- **Other math unlocks.** Solving an equation during a break skips that break. After bedtime or when the daily limit is reached, solving an equation unlocks viewing for up to five minutes. Daily usage stays intact. Anyone who can solve the equation can also change the settings.

## Permissions and local data

The app requires no internet connection. It stores settings, selected app package names, viewing time, the break end time, and the date of the last light confirmation on the TV.

- Overlay permission lets the app display the timer and full-screen reminders. A foreground service runs while monitoring is active and can show its status in a notification.
- To track selected apps, grant usage access. On TVs that do not report foreground app changes, you can instead enable the app’s accessibility service in system settings. It identifies apps from window change events without reading window contents.
- Start on boot is off by default. When enabled, the app tries to resume monitoring after a reboot or app update. Support for background services, media controls, and overlays varies by TV.

## Building from source

Use JDK 17 and Android SDK 34. The minimum supported version is Android 5.0 (API 21). Open the project in Android Studio, or set `ANDROID_HOME` and run the following command from the project root.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is available at `app/build/outputs/apk/debug/app-debug.apk`. Run `./gradlew :app:assembleRelease` to build an unsigned release APK.

`ViewingSession.java` defines the timing rules. `UsageMonitorService.java` supplies the current time and screen state, and `OverlayManager.java` updates the on-screen reminders. Unit tests are in `app/src/test`.

## License

Screentime for Kids is licensed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`).
