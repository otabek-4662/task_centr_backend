import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const main = readFileSync(new URL('../android/app/src/main/java/uz/choylashamiz/app/MainActivity.java', import.meta.url), 'utf8');

test('Release activity permits foreground screenshots on every screen', () => {
  assert.doesNotMatch(main, /\bFLAG_SECURE\b/);
});

test('Android 13+ retains separate Recents thumbnail protection', () => {
  assert.match(main, /if\s*\(Build\.VERSION\.SDK_INT\s*>=\s*33\)\s*setRecentsScreenshotEnabled\(false\)/);
});
