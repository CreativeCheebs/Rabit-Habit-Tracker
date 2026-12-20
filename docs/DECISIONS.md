# Owner decisions pending

These items from `docs/adhd-roadmap.md` cannot be built until the owner decides them. The same list appears on the **About** section of Settings in the Android app and the web app. When you decide an item, tell the engineering team; they will move it here into "Decided" and update both About pages.

## Waiting on you

1. **Mood and energy check-in.** Should the app offer an optional one-tap daily check-in? This is health data, so it would need opt-in, encryption, export and delete, and crisis resources shown on repeated low mood.
2. **Medication habit.** Should the app treat "take medication" as a special habit (private, never shared, gentle reminder only)? Or should it stay an ordinary habit?
3. **Home-screen widget.** Build it after reminders have proven themselves on your Samsung phone, or skip it?
4. **Browser notifications.** Add web push only for servers on HTTPS? It routes messages through Google, Mozilla or Apple, and that weakens the privacy promise.
5. **Accountability partner.** Let a friend see a read-only "done today: yes/no" link? This needs new account permissions and a security review (very large effort).
6. **iOS release.** Publish an iPhone app? That needs an Apple developer account (US$99/year), a Mac for builds, and device testing.
7. **AI helper.** Add an optional "shrink this habit" helper that runs only on a private model, or leave AI out entirely?
8. **Habit limit.** Warn when a run has more than 5 habits, or use a different number, or no warning at all?
9. **First-run choice.** Ask new users "Simple or Detailed?" on first launch, or keep Detailed as the default and leave the Simple view in Settings?
10. **How we measure success.** Agree to measure through your own daily use plus about 5 short ADHD-user interviews per release, with no usage tracking?
11. **Sign-in sessions.** Once signed in, a device stays signed in until the server secret changes. Accept this, or make sign-ins expire and revokable?
12. **Open registration.** Anyone who can reach the server can create an account. Keep it open, or close registration by default?
13. **Server reach.** The server is reached directly on the home network, with no proxy in front. Confirm this stays as is, so rate limits keep working per device.
14. **Undo coverage.** Undo covers Today taps and Quick Log. Extend it to goals, trackers and run edits, or keep this scope?
15. **Widget framing trust.** Any signed-in account that links a dashboard widens widget display for everyone. Restrict to a fixed list, or keep it open?
16. **Deleted versus edited.** A deleted item always wins over a later edit from another device. Keep this, or prefer the newest change?
17. **Days logged.** The completed-run share counts any log, including skipped days, as logged. Count only done and partly-done days instead?
18. **Offline label.** The apps show offline quietly in the sync line. Add an explicit offline note, or keep it quiet?
19. **Sync error wording.** Sync errors now use plain wording with no codes. Keep codes available for support, or keep plain wording only?

## Decided

- 2026-12-02: Production runs as a `habitlab-prod` container on 8789 with its database bind-mounted outside it (same 1.5.0 code as test).

- 2026-11-29: Android app work is authorised.
- 2026-11-29: Phone reminders are the first build. They are opt-in, stored on the phone only, and keep working after a restart. They never use Google or Firebase push.
- 2026-11-29: Progress is shown as "days with progress". The streak counts any day with progress instead of requiring every habit.
- 2026-11-29: Undo after every log. Missed days are shown with neutral "not logged" wording instead of red.
- 2026-11-29: A Simple view in Quick Log, a reduce-motion setting, and larger tap targets.
