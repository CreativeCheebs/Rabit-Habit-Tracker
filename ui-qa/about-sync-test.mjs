// About lists stay in step: docs/DECISIONS.md is the source, Android AboutInfo.kt
// and web app.js mirror it. Run: node --test ui-qa/about-sync-test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const doc = readFileSync(new URL('../docs/DECISIONS.md', import.meta.url), 'utf8');
const android = readFileSync(
  new URL('../composeApp/src/commonMain/kotlin/app/habitlab/ui/AboutInfo.kt', import.meta.url),
  'utf8',
);
const web = readFileSync(new URL('../sync-server/src/main/resources/webapp/app.js', import.meta.url), 'utf8');

const waiting = doc.substring(doc.indexOf('## Waiting on you'), doc.indexOf('## Decided'));
const docTitles = [...waiting.matchAll(/^\d+\.\s+\*\*(.+?)\.\*\*/gm)].map((m) => m[1]);
const androidDecisions = android.substring(
  android.indexOf('internal val PENDING_DECISIONS'),
  android.indexOf('internal val CHANGELOG_ENTRIES'),
);
const androidTitles = [...androidDecisions.matchAll(/"([^"]+)"\s+to\s+"/g)].map((m) => m[1]);
const waitingBlock = web.substring(web.indexOf('const WAITING_ON_OWNER'), web.indexOf('const RECENTLY_DECIDED'));
const webTitles = [...waitingBlock.matchAll(/\['([^']+)',/g)].map((m) => m[1]);

test('decision docs list nineteen waiting items', () => {
  assert.equal(docTitles.length, 19);
});

test('Android About titles mirror the decisions doc', () => {
  assert.deepEqual(androidTitles, docTitles);
});

test('web About titles mirror the decisions doc', () => {
  assert.deepEqual(webTitles, docTitles);
});

const changelog = readFileSync(new URL('../CHANGELOG.md', import.meta.url), 'utf8');

test('changelog versions match across Android, web and CHANGELOG.md', () => {
  const androidBlock = android.substring(
    android.indexOf('internal val CHANGELOG_ENTRIES'),
    android.indexOf('/** Mirrors "Decided"'),
  );
  const androidVersions = [...androidBlock.matchAll(/"(\d+\.\d+\.\d+)"\s+to/g)].map((m) => m[1]);
  const changesBlock = web.substring(web.indexOf('const CHANGES'), web.indexOf('const RECENTLY_DECIDED'));
  const webVersions = [...changesBlock.matchAll(/\['([0-9.]+)',/g)].map((m) => m[1]);
  assert.deepEqual(webVersions, androidVersions);
  assert.ok(androidVersions.length > 0, 'About lists at least one release');
  for (const v of androidVersions) assert.ok(changelog.includes(v), `CHANGELOG.md mentions ${v}`);
});
