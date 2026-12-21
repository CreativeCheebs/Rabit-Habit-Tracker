// Uses an isolated browser mirror and blocks all API requests.
import { chromium } from 'playwright';
import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';
import path from 'node:path';
import os from 'node:os';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../sync-server/src/main/resources/webapp');
const target = process.env.HABITLAB_REPORT_URL || 'http://rabit.test/';
const browser = await chromium.launch({ headless: true });
try {
  const page = await browser.newPage({ viewport: { width: 360, height: 800 } });
  const errors = [];
  page.on('pageerror', (error) => errors.push(String(error)));
  await page.route('**/*', async (route) => {
    const url = new URL(route.request().url());
    if (url.pathname.startsWith('/api/')) return route.abort();
    if (process.env.HABITLAB_REPORT_URL) return route.continue();
    const name = url.pathname === '/' ? 'index.html' : path.normalize(decodeURIComponent(url.pathname)).replace(/^[\\/]+/, '');
    if (name.startsWith('..')) return route.fulfill({ status: 404 });
    try {
      const body = await readFile(path.join(root, name));
      const type = name.endsWith('.js') ? 'text/javascript' : name.endsWith('.css') ? 'text/css' : name.endsWith('.html') ? 'text/html' : 'image/png';
      await route.fulfill({ status: 200, contentType: type, body });
    } catch { await route.fulfill({ status: 404 }); }
  });
  await page.addInitScript(() => {
    localStorage.setItem('habitlab.key', 'disposable');
    localStorage.setItem('habitlab.account', 'test');
    localStorage.setItem('habitlab.welcome.test', '1');
    const wrap = (v) => ({ v, s: {} });
    if (!localStorage.getItem('habitlab.db')) localStorage.setItem('habitlab.db', JSON.stringify({
      run: { r: wrap({ uid: 'r', name: 'Report trial', start_date: '2026-01-01', duration_days: 14, status: 'active' }) },
      habit: {
        h: wrap({ uid: 'h', title: 'Walk', group_name: 'Health', recurrence_type: 'weekly', recurrence_value: 3, impact_points: 1, archived: 1 }),
        s: wrap({ uid: 's', title: 'Standalone', group_name: 'Health', recurrence_type: 'interval', recurrence_value: 2, impact_points: 1, archived: 1 }),
      },
      run_habit: { l: wrap({ uid: 'l', run_uid: 'r', habit_uid: 'h' }) },
      check_in: {
        c: wrap({ uid: 'c', habit_uid: 'h', day: '2026-01-02', state: 'done', comment: 'private note' }),
        d: wrap({ uid: 'd', habit_uid: 's', day: '2026-01-02', state: 'partial' }),
      },
    }));
  });
  await page.goto(target);
  await page.getByRole('button', { name: 'Export for AI' }).click();
  assert.equal(await page.getByLabel('Include notes').isChecked(), true);
  await page.screenshot({ path: path.join(os.tmpdir(), 'habitlab-run-report-mobile.png') });
  await page.getByLabel('Include notes').uncheck();
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download' }).click(),
  ]);
  const report = await readFile(await download.path(), 'utf8');
  assert.match(report, /## Walk/);
  assert.match(report, /## Standalone/);
  assert.match(report, /Week 1: 1 of 3 done; 2 missed/);
  assert.doesNotMatch(report, /private note/);
  await page.evaluate(() => {
    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText: async (text) => { window.copiedReport = text; } } });
  });
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.getByRole('button', { name: 'Export for AI' }).focus();
  await page.keyboard.press('Enter');
  assert.equal(await page.getByRole('dialog').count(), 1);
  await page.screenshot({ path: path.join(os.tmpdir(), 'habitlab-run-report-desktop.png') });
  await page.getByRole('button', { name: 'Copy', exact: true }).click();
  await page.waitForFunction(() => window.copiedReport);
  assert.match(await page.evaluate(() => window.copiedReport), /private note/);
  await page.getByRole('button', { name: 'Export for AI' }).focus();
  await page.keyboard.press('Enter');
  await page.keyboard.press('Escape');
  assert.equal(await page.getByRole('dialog').count(), 0);
  assert.equal(await page.evaluate(() => document.activeElement.textContent.trim()), 'Export for AI');
  await page.evaluate(() => {
    const db = JSON.parse(localStorage.getItem('habitlab.db'));
    db.run.r2 = { v: { uid: 'r2', name: 'Conflicting run', start_date: '2026-01-10', duration_days: 7, status: 'active' }, s: {} };
    localStorage.setItem('habitlab.db', JSON.stringify(db));
  });
  await page.reload();
  assert.equal(await page.getByText('Run dates overlap').count(), 1);
  assert.equal(await page.evaluate(() => Object.values(JSON.parse(localStorage.getItem('habitlab.db')).run).filter((r) => r.v.status === 'active').length), 2);
  await page.getByRole('button', { name: 'Review runs' }).click();
  await page.locator('.run-management-row').filter({ hasText: 'Conflicting run' }).getByRole('button', { name: 'Edit', exact: true }).click();
  await page.locator('#runStart').fill('2026-01-14');
  await page.getByRole('button', { name: 'Save changes' }).click();
  assert.match(await page.locator('#runError').textContent(), /overlap/i);
  await page.locator('#runStart').fill('2026-01-15');
  await page.getByRole('button', { name: 'Save changes' }).click();
  assert.equal(await page.getByText('Run dates overlap').count(), 0);
  assert.deepEqual(errors, []);
  console.log('Run report browser check passed');
} finally { await browser.close(); }
