# UI and UX comparison

Run `node ui-qa/public-site-check.mjs` from the repository root with the Playwright dependencies and Chromium installed. It loads the [public website](docs/public-site.md) from `docs/` at the GitHub Pages path, using only local files. It checks links, images, page metadata, keyboard navigation, normal and enlarged text, and phone through desktop layouts. It needs no account or running server.

This folder uses three open-source tools for different checks:

- **Playwright** captures the supplied HTML mockup at Android's 360 × 800 dp viewport, rendered at 2×.
- **Pixelmatch** compares those PNGs with ADB screenshots and writes pixel-diff images plus a changed-pixel ratio.
- **Maestro CLI** (Apache-2.0) exercises the installed Compose app through Android's accessibility/UI layer. It works with physical Android devices and does not need test code in the app.

The diff is a visual aid, not a UX score: status-bar differences, font rasterization, device font scale, sample data, scroll position, and dynamic content all affect raw pixels. Maestro checks navigation and interaction behavior separately.

## Run the comparison

```powershell
npm install --prefix ui-qa
npx --prefix ui-qa playwright install chromium
npm --prefix ui-qa run capture
npm --prefix ui-qa run capture-device
npm --prefix ui-qa run compare
```

`capture-device` uses ADB to open Runs and Quick Log and writes the screenshots to `docs/screenshots/`. It does not submit or modify check-ins.

The comparison outputs are `ui-qa/diff-runs.png` and `ui-qa/diff-quicklog.png`; the raw changed-pixel ratio appears in the terminal.

## Run the interaction review

To test without replacing the regular Android app, build `./gradlew.bat :composeApp:assembleQa` and install `composeApp/build/outputs/apk/qa/composeApp-qa.apk`. It appears as **Rabit QA**, uses package `app.habitlab.qa`, and has separate local app data. Keep it offline or connect it only to a disposable test account. Existing Maestro flows target the regular `app.habitlab` package and must be adapted before using them with QA.

Install Maestro CLI 2.12.1 from its official Windows release and extract it to `ui-qa/tools/maestro`, or place `maestro` on `PATH`. Then run:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12.1'
$env:MAESTRO_CLI_NO_ANALYTICS = '1'
ui-qa\tools\maestro\bin\maestro.bat test ui-qa\flows\quicklog-review.yaml
```

The flow checks Runs → Quick Log navigation, opens and closes the comment field, and captures each state without clearing app data or recording a check-in.

## Webapp end-to-end (`webapp-check.mjs`)

For an isolated desktop browser check with a disposable in-memory mirror and no server account, run `npm ci --prefix ui-qa` and `node ui-qa/offline-runs-check.mjs`. It covers scratch and YAML creation, edit and YAML download, copying, single-active-run repair, read-only stopped history and Quick Log, and optional logging on an interval rest day. It does not test real authentication or server synchronization.

Desktop Playwright checks against the live server: static bundle, login + 401 path, then (with a test account) scratch run creation, YAML run creation, run editing, swipe logging, and a wipe-and-redownload persistence proof.

```powershell
$env:HABITLAB_TEST_USER = 'webtest'
$env:HABITLAB_TEST_PASS = '<password from TEST-CREDS.md, gitignored>'
node ui-qa/webapp-check.mjs
```

The authed flow assumes a clean slate for deterministic "latest run" picks. Reset the throwaway account's database before a run (server stopped, owner's database untouched):

```powershell
python send_tool/ship/send.py 192.168.0.8 --timeout 120 --run 'cd ~/HabitLab-sync; kill $(ps -o pid= -C java); sleep 4; rm data/2cae3fde0b88cf1274fe58ec039302cced1b36287d57df0dab4c033a84da09f6.sqlite; (set -a; . ./habitlab.env; set +a; setsid nohup java -jar build/libs/HabitLabSyncServer-all.jar >> server.log 2>&1 < /dev/null &); sleep 12; curl -s http://127.0.0.1:8788/health; echo'
```

`yaml-test.mjs` covers the run-file parser with Node's built-in runner: `node --test ui-qa/yaml-test.mjs`. `desktop-shots.mjs` captures the desktop mockup views.
