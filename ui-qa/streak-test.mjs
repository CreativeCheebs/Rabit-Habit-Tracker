// Progress and streak rules used by the browser app: node --test ui-qa/streak-test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { streakLength, progressCounts, hasProgress, shiftIso } from '../sync-server/src/main/resources/webapp/streak.js';

const shared = JSON.parse(readFileSync(new URL('../testdata/streak-cases.json', import.meta.url), 'utf8'));
const statuses = (map) => (day) => map[day] || null;

for (const c of shared.cases) {
  test(`shared case: ${c.name}`, () => {
    const statusOn = statuses(c.days);
    assert.equal(streakLength(c.today, c.firstDay, statusOn), c.expectStreak, 'streak');
    const counts = progressCounts(c.today, c.firstDay, statusOn);
    assert.equal(counts.progressDays, c.expectProgressDays, 'progressDays');
    assert.equal(counts.countedDays, c.expectCountedDays, 'countedDays');
  });
}

test('shared cases file is not empty', () => {
  assert.ok(shared.cases.length >= 8);
});

test('hasProgress needs something due and something done or partial', () => {
  assert.equal(hasProgress({ due: 2, done: 0, partial: 1 }), true);
  assert.equal(hasProgress({ due: 2, done: 0, partial: 0 }), false);
  assert.equal(hasProgress({ due: 0, done: 0, partial: 0 }), false);
  assert.equal(hasProgress(null), false);
});

test('stops at the floor and returns 0 without data', () => {
  assert.equal(streakLength('2026-11-20', '2026-11-15', () => ({ due: 1, done: 1, partial: 0 })), 6);
  assert.equal(streakLength('2026-11-20', '2026-11-01', () => null), 0);
});

test('shiftIso crosses month and year boundaries', () => {
  assert.equal(shiftIso('2026-03-01', -1), '2026-02-28');
  assert.equal(shiftIso('2026-12-31', 1), '2027-01-01');
});
