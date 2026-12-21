import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { parseRunYaml, serializeRunYaml, YAML_GUIDE_PROMPT } from '../sync-server/src/main/resources/webapp/yaml.js';

describe('parseRunYaml', () => {
  it('round-trips exported run settings and habits with punctuation', () => {
    const src = serializeRunYaml({ name: 'My "new" run', days: 14, start: '2026-11-06' }, [
      { name: 'Read: books', group: 'Mind & focus', points: 2, interval: false, count: 5 },
      { name: 'Walk', group: 'Health', points: 0, interval: true, count: 2 },
    ]);
    const result = parseRunYaml(src);
    assert.equal(result.ok, true, result.errors.join(';'));
    assert.equal(result.run.name, 'My "new" run');
    assert.deepEqual(result.habits.map(({ name, group, points, weekly, interval }) => ({ name, group, points, weekly, interval })), [
      { name: 'Read: books', group: 'Mind & focus', points: 2, weekly: 5, interval: 0 },
      { name: 'Walk', group: 'Health', points: 0, weekly: 0, interval: 2 },
    ]);
  });
  it('accepts the Android-only icon key', () => {
    const r = parseRunYaml(['habits:', '  - name: Run', '    icon: run', '    every: 1 day'].join('\n'));
    assert.equal(r.ok, true, r.errors.join(';'));
    assert.equal(r.habits[0].icon, 'run');
  });

  it('parses a full run file', () => {
    const r = parseRunYaml([
      '# comment',
      'name: Reset week',
      'days: 14',
      'start: 2026-11-06',
      'habits:',
      '  - name: Morning light',
      '    group: Wellbeing',
      '    points: 2',
      '    every: 1 day',
      '  - name: Plan the day',
      '    days_per_week: 5',
    ].join('\n'));
    assert.equal(r.ok, true);
    assert.deepEqual(r.run, { name: 'Reset week', days: 14, start: '2026-11-06' });
    assert.equal(r.habits.length, 2);
    assert.deepEqual(r.habits[0], { name: 'Morning light', group: 'Wellbeing', points: 2, weekly: 0, interval: 1, line: 6 });
    assert.equal(r.habits[1].weekly, 5);
  });

  it('applies defaults and inline dash items', () => {
    const r = parseRunYaml('habits:\n  - name: Drink water\n  -\n    name: Stretch\n    points: 3\n');
    assert.equal(r.ok, true);
    assert.deepEqual(r.run, { name: '', days: 21, start: '' });
    assert.equal(r.habits[0].group, 'General');
    assert.equal(r.habits[0].interval, 1);
    assert.equal(r.habits[1].points, 3);
  });

  it('rejects both schedules, bad days, missing names', () => {
    const r = parseRunYaml('days: 400\nhabits:\n  - group: X\n    days_per_week: 5\n    every: 2 days\n  - name: Ok\n    points: -1\n');
    assert.equal(r.ok, false);
    assert.match(r.errors.join('|'), /days must be 1\.\.365/);
    assert.match(r.errors.join('|'), /missing name/);
    assert.match(r.errors.join('|'), /not both/);
    assert.match(r.errors.join('|'), /points must be/);
  });

  it('rejects unknown keys and bad dates', () => {
    const r = parseRunYaml('frob: 1\nhabits:\n  - name: A\n    every: sometimes\nstart: 06-11-2026\n');
    assert.equal(r.ok, false);
    assert.match(r.errors.join('|'), /unknown run key/);
    assert.match(r.errors.join('|'), /every must look like/);
    assert.match(r.errors.join('|'), /start must be/);
  });

  it('guide prompt documents the format', () => {
    for (const s of ['days_per_week', 'every:', 'habits:', 'ONLY']) {
      assert.ok(YAML_GUIDE_PROMPT.includes(s), s);
    }
    assert.match(YAML_GUIDE_PROMPT, /1-10 impact points per habit/);
    assert.doesNotMatch(YAML_GUIDE_PROMPT, /2-6 habits|1-4 points/);
    const run = parseRunYaml('habits:\n' + Array.from({ length: 7 }, (_, i) => `  - name: Habit ${i + 1}\n    points: 10`).join('\n'));
    assert.equal(run.ok, true, run.errors.join(';'));
    assert.equal(run.habits.length, 7);
    assert.equal(run.habits[0].points, 10);
  });
});
