# Rabit — Habit and Goals Tracker

Build a routine one day at a time. Rabit helps you plan a habit run, check in each day, and see how your progress adds up. Use the Android app offline or connect it to a self-hosted server and browser app.

## What you can do

- **Plan a run:** choose its length and habits, then track each day in one place.
- **Check in quickly.** Open **Quick Log** on Android or the web to see one habit at a time. Add an optional comment, then choose Done, Partial, or Skip. The strip fills as you log each habit. Use Undo to go back.
- **See your progress:** review daily completion, impact points, and run charts.
- **Share a run with an AI:** open the current or a past run, choose **Export for AI**, then copy or download its report. Notes are included by default and can be excluded. The report assesses weekly targets after each full seven-day period from the run's start.
- **Catch up on Android.** To log a day in a completed run, select its date on **Today** and use the habit's check-in circle. To find an older completed run, tap the run card, then **Show past runs → View run**. Tap the habit's name to open its stats.
- **Keep control of your data:** use Android offline, or sync through a server you host.
- **Share an update:** on Android, choose which habits can appear in a copied daily text summary. Sharing choices currently stay on that device.
- **Show it in Reskon:** connect the server to the [Reskon dashboard](docs/reskon-plugin.md) to see today's habits, daily counts, and streaks as widgets, and tick a habit from inside Reskon.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/quicklog-final.png" alt="Android Quick Log screen showing a habit ready for check-in" width="240"><br>Quick Log on Android</td>
    <td align="center"><img src="docs/screenshots/web-runs-desktop.png" alt="Browser app showing a run, daily habit grid, and progress charts" width="600"><br>Runs and progress in the browser</td>
  </tr>
</table>

These screenshots show earlier builds; some controls and labels have since changed.

## Track a negative habit

In the run editor, add a habit, choose **Negative**, and set a daily or weekly maximum and the bad points per slip. The type stays fixed once saved so past check-ins keep their meaning.

On **Today → Limits**, tap **Log slip** each time it happens, even twice on one day. Use **Undo** or **Remove one** to correct it. Quick Log only prompts for positive habits. You can leave a limit alone on days without slips.

With a weekly maximum of one and three bad points per slip, zero slips or one slip earns 100% when the week ends. Two slips earns 0% for that week and records −6 bad points. Good points stay unchanged. Each complete week starts on the same weekday as the run. A short final week stays unassessed. Use **Export for AI** to include limits in a report. YAML supports positive habits only.

Update all synced devices before using limits. Sync before switching devices. If two devices edit the same daily count offline, the latest edit wins.

## Get started

**Android** — Install Rabit from your configured F-Droid repository or choose an APK from [GitHub Releases](https://github.com/CreativeCheebs/Rabit-Habit-Tracker/releases). The available versions may differ. Choose **Use offline** for a starter run.

**Scan to sign in** — With Android 1.5.0 or later, open **Settings → Sign in on Android → Show QR code** in the signed-in web app. On your phone, tap **Scan to sign in** on the welcome screen or in Settings. Check that the server address matches your browser before tapping **Sign in**. Each code works once and expires in five minutes. Keep it private. If the camera is unavailable, choose **Enter code manually**.

**Browser:** The web app is included with the self-hosted sync server. Follow the [Docker setup guide](docs/docker.md), then open your server's address in a browser and create an account.

Rabit is open source. For build instructions, server configuration, API details, and contributor tooling, see the [developer guide](docs/developer-guide.md).
