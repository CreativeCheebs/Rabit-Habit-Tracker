// Exercise GitHub Pages URLs locally. No network, server or account is needed.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright';

const docs = new URL('../docs/', import.meta.url);
const root = 'https://creativecheebs.github.io/Rabit-Habit-Tracker/';
const pages = ['index.html', 'get-started.html', 'features/index.html', 'features/runs.html',
  'features/check-ins.html', 'features/progress.html', 'features/offline-sync.html'];
const repo = 'https://github.com/CreativeCheebs/Rabit-Habit-Tracker';
const setup = { android: repo + '/releases', web: repo + '/blob/main/docs/docker.md' };
const external = new Set([repo, ...Object.values(setup), repo + '/blob/main/LICENSE']);
const widths = [320, 390, 768, 901, 1024, 1440];
const titles = new Set();
const descriptions = new Set();
const targets = new Map();
const links = new Set();
const inbound = new Set();
const errors = [];

function localFile(url) {
  assert.ok(url.startsWith(root), 'Unexpected request ' + url);
  const file = new URL(url).pathname.slice(new URL(root).pathname.length);
  assert.match(file, /^[a-zA-Z0-9./_-]*$/);
  return new URL(file === '' || file.endsWith('/') ? file + 'index.html' : file, docs);
}

const browser = await chromium.launch();
try {
  const page = await browser.newPage({ reducedMotion: 'reduce' });
  page.on('pageerror', error => errors.push(error.message));
  page.on('console', message => {
    if (message.type() === 'error') errors.push(message.text());
  });
  await page.route('**/*', async route => {
    try {
      const file = localFile(route.request().url());
      await route.fulfill({ path: fileURLToPath(file) });
    } catch (error) {
      errors.push(error.message);
      await route.abort();
    }
  });

  for (const path of pages) {
    await page.goto(root + path);
    await page.keyboard.press('Tab');
    assert.ok(await page.locator('.skip:focus-visible').count(), path);
    await page.keyboard.press('Enter');
    assert.ok(await page.locator('main:focus').count(), path);
    const meta = await page.evaluate(async () => {
      await document.fonts.ready;
      await Promise.all([...document.images].map(img => {
        img.loading = 'eager';
        return img.decode();
      }));
      JSON.parse(document.querySelector('[type="application/ld+json"]').textContent);
      return {
        ids: [...document.querySelectorAll('[id]')].map(el => el.id),
        links: [...document.links].map(link => link.href),
        title: document.title,
        description: document.querySelector('meta[name="description"]').content,
        canonical: document.querySelector('link[rel="canonical"]').href,
        image: document.querySelector('meta[property="og:image"]').content,
      };
    });
    assert.equal(await page.locator('h1').count(), 1, path);
    assert.equal(await page.locator('img:not([alt])').count(), 0, path);
    assert.equal(meta.canonical, root + path.replace(/index\.html$/, ''));
    await readFile(localFile(meta.image));
    assert.ok(meta.title && meta.description, path);
    titles.add(meta.title);
    descriptions.add(meta.description);
    assert.equal(new Set(meta.ids).size, meta.ids.length, 'Duplicate IDs on ' + path);
    targets.set(localFile(root + path).href, meta.ids);
    for (const href of meta.links) {
      if (external.has(href)) continue;
      links.add(href);
      const target = localFile(href).href;
      if (target !== localFile(root + path).href) inbound.add(target);
    }

    for (const width of widths) {
      await page.setViewportSize({ width, height: 800 });
      for (const size of ['100%', '200%']) {
        const overflow = await page.evaluate(fontSize => {
          document.documentElement.style.fontSize = fontSize;
          return document.documentElement.scrollWidth - innerWidth;
        }, size);
        assert.ok(overflow <= 0, path + ' overflows by ' + overflow + 'px at ' + width + ' with text at ' + size);
      }
    }
  }

  for (const url of targets.keys()) assert.ok(inbound.has(url), 'Orphan page ' + url);
  assert.equal(titles.size, pages.length);
  assert.equal(descriptions.size, pages.length);
  for (const href of links) {
    const file = localFile(href);
    if (!file.pathname.endsWith('.html')) {
      await readFile(file);
      continue;
    }
    assert.ok(targets.has(file.href), href);
    const { hash } = new URL(href);
    if (hash) assert.ok(targets.get(file.href).includes(hash.slice(1)), href);
  }
  for (const id of ['features', 'how', 'privacy']) {
    assert.ok(targets.get(localFile(root).href).includes(id), 'Old bookmark #' + id);
  }
  for (const [width, id] of [[390, 'android'], [1440, 'web']]) {
    await page.setViewportSize({ width, height: 800 });
    await page.goto(root);
    await page.locator('.hero a[href$="#' + id + '"]').click();
    await page.waitForURL(root + 'get-started.html#' + id);
    const destination = page.locator('#' + id + ' a.button');
    assert.equal(await destination.getAttribute('href'), setup[id]);
    assert.ok(await destination.isVisible());
  }
  await page.locator('summary').focus();
  await page.keyboard.press('Enter');
  assert.equal(await page.locator('details[open]').count(), 1);
  assert.deepEqual(errors, []);

  // Setup must stay usable when screenshots and the illustration are unavailable.
  await page.route('**/landing/img/**', route => route.abort());
  await page.setViewportSize({ width: 320, height: 680 });
  await page.goto(root);
  await page.locator('.hero a[href$="#web"]').click();
  await page.waitForURL(root + 'get-started.html#web');
  assert.ok(await page.locator('#web a.button').isVisible());
  console.log('Public site passed:', pages.length, 'pages,', widths.length, 'widths at 100% and 200% text,', links.size, 'internal destinations and keyboard navigation.');
} finally {
  await browser.close();
}
