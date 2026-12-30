import test from 'node:test';
import assert from 'node:assert/strict';
import {build} from 'esbuild';

const calls = [];
const fixture = {
  request(options) {
    return new Promise(resolve => calls.push({options, resolve}));
  }
};
globalThis.nativeTransportAbortTestFixture = fixture;
Object.defineProperty(globalThis.navigator, 'onLine', {value:true, configurable:true});
const bundle = await build({
  entryPoints:['src/transport.ts'],
  write:false, bundle:true, platform:'browser', format:'esm',
  define:{__QA__:'false'},
  plugins:[{
    name:'native-transport-test',
    setup(build) {
      build.onResolve({filter:/^@capacitor\/core$/}, args => ({path:args.path, namespace:'native-test'}));
      build.onLoad({filter:/.*/,namespace:'native-test'}, () => ({
        contents:'export const registerPlugin = () => globalThis.nativeTransportAbortTestFixture;'
      }));
    }
  }]
});
const {request} = await import('data:text/javascript;base64,' + Buffer.from(bundle.outputFiles[0].text).toString('base64'));
const ok = {status:200,body:'{"done":true}',contentType:'application/json',binary:false};
const nextTurn = () => new Promise(resolve => setImmediate(() => resolve('pending')));

test('an aborted GET settles before the native reply and keeps other readers of that reply', async () => {
  const controller = new AbortController();
  const count = calls.length;
  const expired = request('/api/workspaces', {signal:controller.signal});
  const remaining = request('/api/workspaces');
  const outcome = expired.then(() => 'resolved', error => error.name);
  try {
    assert.equal(calls.length, count + 1);
    controller.abort();
    assert.equal(await Promise.race([outcome, nextTurn()]), 'AbortError');
  } finally {
    calls.at(-1).resolve(ok);
  }
  assert.deepEqual(await (await remaining).json(), {done:true});
});

test('abort after a mutation is submitted keeps its actual response', async () => {
  const controller = new AbortController();
  const response = request('/api/tasks', {method:'POST', body:'{}', signal:controller.signal});
  const result = response.then(() => 'resolved', error => error.name);
  try {
    controller.abort();
    assert.equal(await Promise.race([result, nextTurn()]), 'pending');
  } finally {
    calls.at(-1).resolve(ok);
  }
  assert.deepEqual(await (await response).json(), {done:true});
});
