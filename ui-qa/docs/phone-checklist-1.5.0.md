# 1.5.0 phone checklist (Samsung)

Run these on the test phone after installing the 1.5.0 QA build. Nobody has run them yet; there was no device available.

1. **First reminder.** Turn a reminder on for 2 minutes from now. The permission prompt appears once. Allow it, and check that the nudge arrives.
2. **Permission denied.** Deny the permission instead. The app must not crash, and the reminder card should say notifications are off and show an "Open notification settings" button.
3. **Reboot.** Set a reminder for later today, then reboot the phone. The nudge must fire without opening the app.
4. **Upgrade.** Install a newer build over the old one. Reminders must still fire.
5. **Clock change.** Change the clock or the time zone. The reminder must re-arm.
6. **Already logged.** Log the habit before the reminder time: no nudge. Skip it: no nudge.
7. **Battery saver.** Turn on battery saver, and set Rabit to Samsung "Sleeping apps" and then to "Never sleeping". Note whether the nudge arrives in each case. Reminders are inexact, so a few minutes' delay is expected.
8. **Muted channel.** Mute the "Habit reminders" channel in system settings. No nudge should arrive, and nothing should crash.
9. **Undo.** In Quick Log, log a habit and then tap Undo. The same card must return.
10. **Log, undo, log again.** Then check the web app shows the final log.
11. **Settings and screens.** Check Reduce motion (all animation stops), Simple Quick Log ("2 of 5", no points), "Not logged" circles in dark theme, the About card, and the Done and Skip buttons in Quick Log.
12. **First launch with the camera denied.** On a fresh QA install run `maestro test ui-qa/flows/qr-sign-in.yaml`. Check manual fallback, invalid-code feedback and returning to the welcome screen.
13. **Successful scan.** With a disposable TEST account, open Settings on the web and show a code. Open Scan to sign in on Android, allow the camera and check the preview after switching apps and coming back. Confirm the address before signing in. The phone should display the web account without uploading a starter run. Check Scan again and a previously used code. Never capture a live sign-in code in screenshots.
