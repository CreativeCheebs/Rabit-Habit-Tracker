'use strict';
/* Progress and streak rules shared with the Android app through testdata/streak-cases.json; kept free of DOM and storage so they can be tested in Node. */

/** ISO day (YYYY-MM-DD) shifted by n days, in local time. */
export function shiftIso(iso, n) {
  const d = new Date(iso + 'T12:00:00');
  d.setDate(d.getDate() + n);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** A day has progress when something was due and at least one due habit was done or partial. */
export function hasProgress(status) {
  return !!status && status.due > 0 && status.done + status.partial > 0;
}

/**
 * Consecutive days with progress ending today, or yesterday while today has no
 * progress yet. statusOn(day) returns { due, done, partial } where `due` excludes
 * resting and skipped habits; null or due 0 means nothing was due, and such days
 * neither break nor extend the streak. The walk stops at `floor` (the earliest
 * day that can have anything due).
 */
export function streakLength(today, floor, statusOn) {
  let streak = 0;
  for (let day = today; day >= floor; day = shiftIso(day, -1)) {
    const status = statusOn(day);
    if (!status || !status.due) continue;
    if (hasProgress(status)) streak++;
    else if (day !== today) break;
  }
  return streak;
}

/**
 * "X of Y days with progress" for days from `floor` to `today`.
 * progressDays: days with progress. countedDays: days with something due, except
 * that today only counts once it has progress, because today is still open.
 */
export function progressCounts(today, floor, statusOn) {
  let progressDays = 0, countedDays = 0;
  for (let day = floor; day <= today; day = shiftIso(day, 1)) {
    const status = statusOn(day);
    if (!status || !status.due) continue;
    if (hasProgress(status)) { progressDays++; countedDays++; }
    else if (day !== today) countedDays++;
  }
  return { progressDays, countedDays };
}
