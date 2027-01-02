import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import test from 'node:test';
import vm from 'node:vm';

const source = readFileSync(new URL('../src/session-recovery.js', import.meta.url), 'utf8');
test('503 honors Retry-After, stops after three retries and cancels on logout', async () => {
  let now = 0, calls = 0, id = 0;
  const timers = new Map();
  const mobile = {awake:true};
  const flow = vm.runInNewContext(source + '\n' + [
    'sessionRetryNotice = () => {};',
    "const unavailable = () => ({code:'SESSION_UNAVAILABLE', data:{retryAfterSeconds:7}});",
    'function start() { showAndroidSessionRecovery(unavailable(), false); }',
    'async function refreshAuthToken() { onRetry(); start(); }',
    '({start, retryAndroidSession, clearAndroidSessionRecovery});',
  ].join('\n'), {
    sessionEpoch: 1, Mobile: mobile, Date: {now:() => now},
    Math: Object.assign(Object.create(Math), {random:() => 0}),
    setTimeout: (callback, delay) => (timers.set(++id, {callback, delay}), id),
    clearTimeout: handle => timers.delete(handle),
    onRetry: () => calls++,
  });
  async function tick() {
    const [[handle, {callback, delay}]] = timers;
    timers.delete(handle);
    now += delay;
    callback();
    await Promise.resolve();
    await Promise.resolve();
  }
  flow.start();
  assert.equal([...timers.values()][0].delay, 7000);
  await flow.retryAndroidSession();
  assert.equal(calls, 0);
  mobile.awake = false;
  await tick();
  assert.equal(calls, 0);
  mobile.awake = true;
  await flow.retryAndroidSession(true);
  await tick();
  await tick();
  assert.equal(calls, 3);
  assert.equal(timers.size, 0);
  await flow.retryAndroidSession(true);
  assert.equal(timers.size, 1);
  flow.clearAndroidSessionRecovery();
  assert.equal(timers.size, 0);
});
