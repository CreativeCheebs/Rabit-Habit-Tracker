// Uses an isolated browser mirror and blocks all API requests.
import { chromium } from 'playwright';
import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';
import path from 'node:path';
import os from 'node:os';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../sync-server/src/main/resources/webapp');
const target = process.env.HABITLAB_WEB || 'http://rabit.test/';
const browser = await chromium.launch({ headless: true });
try {
  const page = await browser.newPage({ viewport: { width: 360, height: 800 } });
  const errors = [];
  page.on('pageerror', (error) => errors.push(String(error)));
  await page.route('**/*', async (route) => {
    const url = new URL(route.request().url());
    if (url.pathname.startsWith('/api/')) return route.abort();
    if (process.env.HABITLAB_WEB) return route.continue();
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
    const day = new Date();
    day.setDate(day.getDate() - 7);
    const start = [day.getFullYear(),String(day.getMonth()+1).padStart(2,'0'),String(day.getDate()).padStart(2,'0')].join('-');
    if (!localStorage.getItem('habitlab.db')) localStorage.setItem('habitlab.db', JSON.stringify({
      run: { r: wrap({ uid:'r', name:'Limit trial', start_date:start, duration_days:21, status:'active' }) },
      habit: {
        h: wrap({ uid:'h', title:'Smoking', group_name:'Health', recurrence_type:'limit_weekly', recurrence_value:1, impact_points:3, archived:0 }),
        p: wrap({ uid:'p', title:'Walk', group_name:'Health', recurrence_type:'interval', recurrence_value:1, impact_points:2, archived:0 }),
      },
      run_habit: { l:wrap({uid:'l',run_uid:'r',habit_uid:'h'}), k:wrap({uid:'k',run_uid:'r',habit_uid:'p'}) },
      check_in: {},
    }));
  });
  page.setDefaultTimeout(5000);
  await page.goto(target);
  const button = name => page.getByRole('button',{name});
  const click = name => button(name).first().click();
  await page.locator('[data-click="cycleCheck"][data-a="p"]').click();
  await click(/Log slip.*Smoking/);
  await click(/Log slip.*Smoking/);
  assert.match(await page.locator('.limit-row').innerText(), /2 of 1 · Over limit/);
  assert.match(await page.locator('.limit-total').innerText(), /Good \+2 · Bad −6/);
  assert.ok(await page.locator('.limit-total').isVisible());
  await click(/^Undo/);
  assert.match(await page.locator('.limit-row').innerText(), /1 of 1 · Pending/);
  await page.reload();
  await button(/Log slip.*Smoking/).waitFor();
  assert.match(await page.locator('.limit-row').innerText(), /Within limit · 1\/1 weeks/);
  await page.evaluate(() => {
    document.getAnimations().forEach(a => a.finish());
    window.scrollTo({top:0,behavior:'instant'});
  });
  await page.screenshot({path:path.join(os.tmpdir(),'limits-mobile.png'),fullPage:false});
  await click(/Remove one.*Smoking/);
  assert.match(await page.locator('.limit-total').innerText(), /Good \+2 · Bad 0/);
  await click(/New standalone habit/);
  await page.locator('#habitEditName').fill('Takeout');
  await click(/^Negative$/);
  assert.equal(await page.getByLabel('Maximum per day').inputValue(),'1');
  await page.screenshot({path:path.join(os.tmpdir(),'limits-editor.png')});
  await page.locator('dialog button[type=submit]').click();
  await click(/Log slip.*Takeout/);
  assert.match(await page.locator('.limit-row').last().innerText(), /1 of 1 · Pending/);
  await page.setViewportSize({width:1280,height:900});
  await click(/Edit Smoking/);
  assert.equal(await button(/^Positive$/).count(),0);
  assert.equal(await page.getByLabel('Maximum per week').inputValue(),'1');
  await page.keyboard.press('Escape');
  await page.screenshot({path:path.join(os.tmpdir(),'limits-desktop.png')});
  await click(/^Edit run$/);
  await click(/^New habit$/);
  await page.locator('#habitEditName').fill('Late coffee');
  await click(/^Negative$/);
  await click(/^Weekly$/);
  await page.getByLabel('Maximum per week').fill('2');
  await page.locator('dialog button[type=submit]').click();
  await click(/^Save changes$/);
  await page.emulateMedia({colorScheme:'dark',reducedMotion:'reduce'});
  await page.reload();
  await click(/Log slip.*Late coffee/);
  await click(/Log slip.*Late coffee/);
  const coffee = page.locator('.limit-row').filter({hasText:'Late coffee'});
  assert.match(await coffee.innerText(), /2 of 2 · Pending/);
  await click(/Log slip.*Late coffee/);
  assert.match(await coffee.innerText(), /3 of 2 · Over limit/);
  await page.evaluate(() => window.scrollTo({top:0,behavior:'instant'}));
  await page.screenshot({path:path.join(os.tmpdir(),'limits-dark.png')});
  await click(/^Export for AI$/);
  const [download] = await Promise.all([page.waitForEvent('download'),click(/^Download/)]);
  const report = await readFile(await download.path(),'utf8');
  assert.match(report,/Late coffee · Limit 2 per week · Bad points: −3/);
  assert.match(report,/0 slips · 100% within limit/);
  const nextWeek = new Date();
  nextWeek.setDate(nextWeek.getDate() + 7);
  await page.clock.setFixedTime(nextWeek);
  await page.reload();
  await coffee.waitFor();
  assert.match(await coffee.innerText(), /0 of 2 · Pending/);
  assert.match(await coffee.innerText(), /Within limit · 1\/2 weeks/);
  assert.match(await page.locator('.limit-row').filter({hasText:'Smoking'}).innerText(), /Within limit · 2\/2 weeks/);
  assert.deepEqual(errors,[]);
  console.log('Daily, weekly, points, undo, persistence and layout checks passed');
} finally { await browser.close(); }
