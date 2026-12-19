# Rabit website navigation

The public site helps visitors try Android offline or find the web app on their own server. It contains no sign-in form. All paths below are relative to the [GitHub Pages project root](https://creativecheebs.github.io/Rabit-Habit-Tracker/). Opening `docs/index.html` locally works too.

```text
Home  /
|-- Features  /features/
|   |-- Habit runs  /features/runs.html
|   |-- Daily check-ins  /features/check-ins.html
|   |-- Progress  /features/progress.html
|   `-- Offline & sync  /features/offline-sync.html
`-- Get started  /get-started.html
    |-- Android  #android
    `-- Web browser  #web
```

```mermaid
graph TD
    Home --> Features
    Home --> Setup[Get started]
    Home --> Steps[How it works]
    Steps --> Runs
    Steps --> Log[Check-ins]
    Steps --> Progress
    Features --> Runs
    Features --> Log
    Features --> Progress
    Features --> Sync[Offline and sync]
    Runs --> Log --> Progress --> Sync --> Setup
    Setup --> Android --> Releases[GitHub releases]
    Setup --> Web --> Docker[Docker guide]
```

| Page | Path | Parent | Access | Priority |
|---|---|---|---|---|
| Home | `/` | — | Rabit logo | High |
| Get started | `/get-started.html` | Home | Header, home actions, footer | High |
| Features | `/features/` | Home | Header and footer | High |
| Habit runs | `/features/runs.html` | Features | How it works, footer | Medium |
| Daily check-ins | `/features/check-ins.html` | Features | How it works, Quick Log, footer | High |
| Progress | `/features/progress.html` | Features | How it works, footer | Medium |
| Offline & sync | `/features/offline-sync.html` | Features | Header, setup guide, footer | High |

## Navigation and checks

- The header links to Home, Features, How it works, Offline & sync, GitHub and Get started in that order. On the setup page, Releases replaces Get started. The compact header keeps GitHub in the footer.
- The footer groups feature pages under Explore, platform links and sync under Get started, and GitHub, releases and licensing under Open source.
- Interior pages have breadcrumbs. Each feature detail links back to Features and forward to the next topic. The setup guide links back to runs and sync. All six pre-existing URLs and the home bookmarks `#features`, `#how` and `#privacy` still work.
- Run `node ui-qa/public-site-check.mjs` from the repository root to catch broken links, pages with no incoming links, missing images and layout overflow. The test checks the exact setup links without contacting GitHub. Verify that a public APK is available under Releases before changing the Android instructions. Keep screenshots clearly identified as previews when they show a newer build.
