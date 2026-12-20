// Offline checks for the ADHD-friendly changes: progress line, undo, not-logged styling, settings and About.
// Serves the bundled web app from disk and aborts every /api/ call, so no server or data is touched.
import { chromium } from 'playwright';
import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../sync-server/src/main/resources/webapp');
const browser = await chromium.launch({ headless: true });
try {
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });
  const errors = [];
  page.on('pageerror', (error) => errors.push(String(error)));
  await page.route('**/*', async (route) => {
    const url = new URL(route.request().url());
    if (url.pathname.startsWith('/api/')) return route.abort();
    const name = url.pathname === '/' ? 'index.html' : path.normalize(decodeURIComponent(url.pathname)).replace(/^[\\/]+/, '');
    if (name.startsWith('..')) return route.fulfill({ status: 404 });
    try {
      const body = await readFile(path.join(root, name));
      const type = name.endsWith('.js') ? 'text/javascript' : name.endsWith('.css') ? 'text/css' : name.endsWith('.html') ? 'text/html' : name.endsWith('.ttf') ? 'font/ttf' : 'image/png';
      await route.fulfill({ status: 200, contentType: type, body });
    } catch { await route.fulfill({ status: 404 }); }
  });
  await page.addInitScript(() => {
    localStorage.setItem('habitlab.key', 'disposable');
    localStorage.setItem('habitlab.account', 'test');
    localStorage.setItem('habitlab.welcome.test', '1');
  });
  await page.goto('http://rabit.test/');
  await page.getByRole('button', { name: 'Build a run' }).click();
  await page.locator('#runName').fill('Scratch run');
  for (const name of ['First habit', 'Second habit']) {
    await page.getByRole('button', { name: 'New habit' }).click();
    await page.locator('#habitEditName').fill(name);
    await page.getByRole('button', { name: 'Done', exact: true }).click();
    await page.locator('dialog.sheet').waitFor({ state: 'detached' });
  }
  await page.getByRole('button', { name: 'Create run' }).click();

  // Nothing logged yet: warm first-day wording, no streak.
  assert.match(await page.locator('.hero-progress').textContent(), /Day one is yours to start/);
  const circle = () => page.locator('#runsBody button.check').first();
  const stateOf = async () => (await circle().getAttribute('class')).split(' ').find((c) => ['done', 'partial', 'skipped'].includes(c)) || 'none';

  // One habit done out of two still counts as a day with progress.
  await circle().click();
  assert.equal(await stateOf(), 'done');
  assert.match(await page.locator('.hero-progress').textContent(), /^1 of 1 day with progress$/);
  assert.match(await page.locator('#topActions').textContent(), /1-day streak/);
  assert.match(await page.locator('#snack.show').textContent(), /^First habit: done/);
  assert.equal(await page.locator('#snackLive').getAttribute('aria-live'), 'polite');
  await page.waitForFunction(() => /First habit: done\. Press (Ctrl\+Z|⌘Z) to undo\./.test(document.getElementById('snackLive').textContent));

  // Undo button restores the previous state; the 44px minimum holds.
  const box = await page.locator('.snack-undo').boundingBox();
  assert.ok(box.height >= 44 && box.width >= 44, `undo target ${box.width}x${box.height}`);
  await page.locator('.snack-undo').click();
  assert.equal(await stateOf(), 'none');
  assert.equal(await page.locator('#topActions').textContent(), '');
  assert.match(await page.locator('.hero-progress').textContent(), /Day one is yours to start/);

  // Ctrl+Z does the same, and the toast disappears on its own after 5 seconds.
  await circle().click();
  await circle().click();
  assert.equal(await stateOf(), 'partial');
  await page.keyboard.press('Control+z');
  assert.equal(await stateOf(), 'done');
  await circle().click();
  await page.waitForTimeout(5300);
  assert.equal(await page.locator('#snack.show').count(), 0);
  assert.equal(await stateOf(), 'partial');

  // Undo of a cleared check-in restores it through the fresh-uid branch (the row was deleted).
  await circle().click();
  assert.equal(await stateOf(), 'skipped');
  await circle().click();
  assert.equal(await stateOf(), 'none');
  assert.match(await page.locator('#snack.show').textContent(), /^First habit: cleared/);
  await page.keyboard.press('Control+z');
  assert.equal(await stateOf(), 'skipped');

  // A second undo has nothing left to undo: the state must not change.
  await page.keyboard.press('Control+z');
  assert.equal(await stateOf(), 'skipped');
  assert.equal(await page.locator('.snack-undo').count(), 0);

  // Ctrl+Z while typing in the Quick Log note must not undo the last check-in.
  await circle().click();
  assert.equal(await stateOf(), 'none');
  await page.getByRole('button', { name: 'Quick Log', exact: true }).click();
  await page.locator('.comment-btn').click();
  await page.locator('#quickNoteText').focus();
  await page.keyboard.type('typing a note');
  await page.keyboard.press('Control+z');
  assert.equal(await page.locator('#snack.show .snack-undo').count(), 1);
  await page.evaluate(() => window.showView('runs'));
  assert.equal(await stateOf(), 'none');
  await page.evaluate(() => document.activeElement.blur());
  await page.keyboard.press('Control+z');
  assert.equal(await stateOf(), 'skipped');
  await circle().click();
  await circle().click();
  await circle().click();
  assert.equal(await stateOf(), 'partial');

  // Past days that were never logged use neutral wording, never the error colour.
  // The week strip starts on Monday, so on a Monday it shows no past days: go
  // back one full week (nine days guarantees it is in range) for these checks.
  await page.evaluate(() => {
    const db = JSON.parse(localStorage.getItem('habitlab.db'));
    const run = Object.values(db.run)[0].v;
    const d = new Date(); d.setDate(d.getDate() - 9);
    run.start_date = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
    localStorage.setItem('habitlab.db', JSON.stringify(db));
  });
  await page.reload();
  assert.ok(await page.locator('.rday.unlogged').count() >= 2);
  assert.equal(await page.locator('.rday.missed, .wday.missed').count(), 0);
  await page.getByRole('button', { name: 'Previous week' }).click();
  const label = await page.locator('.wday.unlogged').first().getAttribute('aria-label');
  assert.match(label, /not logged/);
  assert.doesNotMatch(label, /missed/i);
  const outline = await page.locator('.rday.unlogged').first().evaluate((el) => getComputedStyle(el).outlineColor);
  const errorRgb = await page.evaluate(() => {
    const e = document.createElement('i');
    e.style.color = getComputedStyle(document.documentElement).getPropertyValue('--error').trim();
    document.body.append(e);
    const c = getComputedStyle(e).color;
    e.remove();
    return c;
  });
  assert.notEqual(outline, errorRgb);
  const mutedRgb = await page.evaluate(() => {
    const e = document.createElement('i');
    e.style.color = getComputedStyle(document.documentElement).getPropertyValue('--muted').trim();
    document.body.append(e);
    const c = getComputedStyle(e).color;
    e.remove();
    return c;
  });
  assert.equal(outline, mutedRgb);
  const outlineBox = await page.locator('.rday.unlogged').first().evaluate((el) => {
    const cs = getComputedStyle(el);
    return [cs.outlineStyle, cs.outlineWidth];
  });
  assert.deepEqual(outlineBox, ['dashed', '2px']);
  await page.getByRole('button', { name: 'Back to today' }).click();

  // Check the real navigation at tablet width, even when button text is visually hidden.
  await page.setViewportSize({ width: 768, height: 800 });
  for (const name of ['Today', 'Quick Log', 'Goals', 'Settings']) {
    assert.ok(await page.locator('.sidenav').getByRole('button', { name, exact: true }).isVisible());
  }
  // Quick Log: undo brings the card back; Simple mode hides points.
  await page.getByRole('button', { name: 'Quick Log', exact: true }).click();
  assert.equal(await page.locator('.quick-impact').isVisible(), true);
  const first = await page.locator('.quick-habit-name').textContent();
  await page.setViewportSize({ width: 360, height: 800 });
  assert.equal(await page.locator('.quick-strip .current').count(), 1);
  assert.equal(await page.locator('.quick-strip .logged').count(), 0);
  const note = page.getByLabel('Comment for today');
  await page.locator('.comment-btn').click();
  assert.equal(await page.evaluate(() => document.activeElement.id), 'quickNoteText');
  await note.fill('A small start');
  await page.locator('.comment-btn').click();
  await page.locator('.comment-btn').click();
  assert.equal(await note.inputValue(), 'A small start');
  await page.locator('.quick-action.partial').click();
  assert.equal(await page.locator('.quick-strip .logged').count(), 1);
  assert.equal(await page.locator('#quickNoteText').inputValue(), '');
  // Compare in one browser turn, since sync replaces the whole card and restores focus by id.
  assert.equal(await page.evaluate(() => document.activeElement.id), 'quickTitle');
  assert.match(await page.locator('#snack.show').textContent(), new RegExp(`^${first}: partly done`));
  assert.notEqual(await page.locator('.quick-habit-name').textContent(), first);
  await page.locator('.snack-undo').click();
  assert.equal(await page.locator('.quick-habit-name').textContent(), first);

  assert.equal(await note.inputValue(), 'A small start');
  assert.equal(await page.locator('.quick-strip .logged').count(), 0);
  // Cancellation never logs. A tap during the swipe animation must not log the next card.
  const swipe = async (cancel) => page.locator('#swipeCard').evaluate((el, cancel) => {
    for (const [type, clientX] of [['pointerdown', 20], ['pointermove', 160], [cancel ? 'pointercancel' : 'pointerup', 160]]) {
      el.dispatchEvent(new PointerEvent(type, { clientX, isPrimary: true, pointerId: 1 }));
    }
    if (!cancel) document.querySelector('.quick-action.done').click();
  }, cancel);
  await swipe(true);
  await page.waitForTimeout(250);
  assert.equal(await page.locator('.quick-habit-name').textContent(), first);
  await swipe(false);
  await page.waitForTimeout(250);
  assert.equal(await page.locator('.quick-strip .logged').count(), 1);
  await page.locator('.snack-undo').click();
  assert.equal(await page.locator('.quick-habit-name').textContent(), first);
  await page.setViewportSize({ width: 1440, height: 900 });

  // Settings: reduce motion, Simple Quick Log, About.
  await page.evaluate(() => window.showView('settings'));
  // A failed background sync re-renders settings at any moment and swaps the
  // switch node mid-measure, so retry until the fresh node reports its box.
  let switchBox = null;
  for (let i = 0; i < 50 && !switchBox; i++) {
    switchBox = await page.locator('#setMotion').boundingBox();
    if (!switchBox) await page.waitForTimeout(100);
  }
  assert.ok(switchBox && switchBox.height >= 44 && switchBox.width >= 44, 'switch target at least 44x44');
  const transition = () => page.locator('.switch i').first().evaluate((el) => getComputedStyle(el).transitionDuration);
  assert.notEqual(await transition(), '0s');
  await page.locator('label.set-row:has(#setMotion) b').click();
  assert.equal(await page.locator('#setMotion').isChecked(), true);
  assert.equal(await transition(), '0s');
  assert.equal(await page.evaluate(() => document.body.classList.contains('reduce-motion')), true);
  await page.locator('label.set-row:has(#setSimpleQuick)').click();
  await page.getByRole('button', { name: 'Quick Log', exact: true }).click();
  assert.equal(await page.locator('.quick-impact').isVisible(), false);
  for (const name of [/^Mark .* done$/, /^Skip /]) {
    const b = await page.getByRole('button', { name }).boundingBox();
    assert.ok(b.height >= 44 && b.width >= 44, `quick button ${b.width}x${b.height}`);
  }
  assert.match(await page.locator('.quick-progress').textContent(), /^\s*\d+ of \d+\s*$/);
  await page.evaluate(() => window.showView('settings'));
  const about = page.locator('details.about');
  assert.equal(await about.evaluate((el) => el.open), false);
  await about.locator('summary').click();
  assert.equal(await about.locator('ol li').count(), 19);
  assert.match(await about.textContent(), /waiting on the owner.s decision/i);
  assert.match(await about.textContent(), /Recently decided/);
  await page.reload();
  assert.equal(await page.evaluate(() => document.body.classList.contains('reduce-motion')), true);

  // Long titles at phone width must not clip the note, cause horizontal scrolling or push Undo offscreen.
  await page.setViewportSize({ width: 320, height: 568 });
  await page.emulateMedia({ colorScheme: 'dark' });
  await page.evaluate(() => {
    const db = JSON.parse(localStorage.getItem('habitlab.db'));
    for (const entry of Object.values(db.habit)) entry.v.title = 'H'.repeat(80);
    Object.values(db.run)[0].v.name = 'R'.repeat(80);
    localStorage.setItem('habitlab.db', JSON.stringify(db));
  });
  await page.reload();
  await page.locator('.hero-progress').waitFor();
  const fitsWidth = () => page.evaluate(() => document.documentElement.scrollWidth <= innerWidth);
  assert.ok(await fitsWidth(), 'Today fits the phone');
  await page.getByRole('button', { name: 'Quick Log', exact: true }).click();
  await page.locator('.comment-btn').click();
  await note.fill('A note on a narrow phone');
  assert.ok(await fitsWidth(), 'Quick Log fits the phone');
  assert.ok(await page.locator('#swipeCard').evaluate((el) => el.scrollHeight <= el.clientHeight));
  await page.locator('.quick-action.done').click();
  const undo = await page.locator('.snack-undo').boundingBox();
  assert.ok(undo.x >= 0 && undo.x + undo.width <= 320 && undo.y + undo.height <= 568);
  await page.locator('.snack-undo').click();
  await page.locator('#acctBtn').click();
  await page.locator('#acctSignOut').click();
  assert.equal(await page.locator('#quickNoteText').count(), 0);
  assert.deepEqual(errors, []);
  console.log('PASS offline ADHD checks: progress line, undo (button and Ctrl+Z), neutral not-logged, reduce motion, simple Quick Log, About');
} finally {
  await browser.close();
}
