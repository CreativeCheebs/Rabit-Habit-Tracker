package app.habitlab.ui

/** Shown in Settings > About; kept equal to versionName in composeApp/build.gradle.kts (checked by a JVM test). */
internal const val APP_VERSION = "1.6.0"

internal const val APP_NAME = "Rabit - Habit and Goals Tracker"

internal const val APP_DIRECTION =
    "Rabit is becoming ADHD-friendly: sprints, not streaks. Any progress counts, lapses carry no shame, and your data stays private."

/** Mirrors "Waiting on you" in docs/DECISIONS.md; titles are verbatim so Android and web stay in step. */
internal val PENDING_DECISIONS =
    listOf(
        "Mood and energy check-in" to "An optional one-tap daily check-in. It is health data, so it needs opt-in, encryption and export.",
        "Medication habit" to "Treat \"take medication\" as a private, never-shared habit, or keep it ordinary.",
        "Home-screen widget" to "Build it once reminders have proven themselves on the Samsung phone, or skip it.",
        "Browser notifications" to "Web push for HTTPS servers only; it routes through Google, Mozilla or Apple.",
        "Accountability partner" to "A read-only \"done today\" link for a friend. Very large effort with a security review.",
        "iOS release" to "Publish an iPhone app: needs an Apple developer account, a Mac and device testing.",
        "AI helper" to "An optional \"shrink this habit\" helper on a private model, or no AI at all.",
        "Habit limit" to "Warn when a run has more than 5 habits, pick another number, or never warn.",
        "First-run choice" to "Ask \"Simple or Detailed?\" on first launch, or keep Detailed with Simple in Settings.",
        "How we measure success" to "Your own daily use plus about 5 short ADHD-user interviews per release, no tracking.",
        "Sign-in sessions" to
            "A device stays signed in until the server secret changes. Accept, or make sign-ins expire and revokable.",
        "Open registration" to
            "Anyone who can reach the server can create an account. Keep it open, or close it by default.",
        "Server reach" to
            "The server is reached directly on the home network, with no proxy in front. Confirm this stays as is.",
        "Undo coverage" to
            "Undo covers Today taps and Quick Log. Extend it to goals, trackers and run edits, or keep this scope.",
        "Widget framing trust" to
            "Any signed-in account that links a dashboard widens widget display for everyone. Restrict to a fixed list, or keep it open.",
        "Deleted versus edited" to
            "A deleted item always wins over a later edit from another device. Keep this, or prefer the newest change.",
        "Days logged" to
            "The completed-run share counts any log, including skipped days, as logged. Count only done and partly-done days instead.",
        "Offline label" to
            "The apps show offline quietly in the sync line. Add an explicit offline note, or keep it quiet.",
        "Sync error wording" to
            "Sync errors now use plain wording with no codes. Keep codes available for support, or keep plain wording only.",
    )

/** Recent releases from CHANGELOG.md, newest first; the web About lists the same versions. */
internal val CHANGELOG_ENTRIES =
    listOf(
        "1.6.0" to "Set daily or weekly limits for negative habits. Log slips and track bad points separately.",
        "1.5.2" to "The AI run prompt uses a ten-point scale and no longer suggests a habit limit.",
        "1.5.1" to "Export runs for AI, avoid overlapping dates, and review completed runs.",
        "1.5.0" to
            "Progress counts any day with progress; Undo after every log; Simple Quick Log; reduce motion; opt-in phone reminders; QR sign-in.",
        "1.4.1" to "Share separates Run so far from Full challenge completion.",
        "1.4.0" to "New visual design: hero ring, week strip and run editor on Android and web.",
        "1.3.0" to "21-day history, burnup forecast and past-run editing.",
        "1.2.0" to "One current run; stopped-run history is read-only.",
    )

/** Mirrors "Decided" in docs/DECISIONS.md. */
internal val RECENT_DECISIONS =
    listOf(
        "Android app work is authorised.",
        "Phone reminders come first: opt-in, stored on the phone, no Google or Firebase push.",
        "Progress is shown as days with progress; the streak counts any day with progress.",
        "Undo after every log; missed days read \"Not logged\" instead of red.",
        "A Simple view in Quick Log, a Reduce motion setting and larger tap targets.",
        "Production runs as a container on 8789 with its database outside it (same 1.5.0 code as test).",
    )
