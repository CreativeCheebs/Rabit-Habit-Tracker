// Reads the served app with an isolated browser mirror; all API calls are blocked.
import { chromium } from 'playwright';
import assert from 'node:assert/strict';

const target = process.env.HABITLAB_WEB;
if (!target) throw new Error('Set HABITLAB_WEB to the authorized server under test.');
const browser = await chromium.launch({ headless: true });
try {
  const page = await browser.newPage();
  await page.route('**/api/**', (route) => route.abort());
  await page.addInitScript(() => {
    localStorage.setItem('habitlab.key', 'disposable');
    localStorage.setItem('habitlab.account', 'yaml-test');
    localStorage.setItem('habitlab.welcome.yaml-test', '1');
    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText: async (value) => { window.copiedPrompt = value; } },
    });
  });
  await page.goto(target);
  await page.getByRole('button', { name: 'Build a run' }).click();
  await page.getByRole('button', { name: 'Paste YAML' }).click();
  await page.getByRole('button', { name: 'Copy AI prompt' }).click();
  await page.waitForFunction(() => window.copiedPrompt);
  const prompt = await page.evaluate(() => window.copiedPrompt);
  assert.match(prompt, /1-10 impact points per habit/);
  assert.doesNotMatch(prompt, /2-6 habits|1-4 points/);
  console.log('YAML prompt browser check passed');
} finally { await browser.close(); }
