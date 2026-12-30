import test from 'node:test';
import assert from 'node:assert/strict';
import {createHash} from 'node:crypto';
import {createTelegramAttemptFlow} from '../src/telegram-handoff.ts';
import {route, ORIGIN} from '../src/policy.ts';

const root = '/api/v2/auth/telegram/';
const attempt = '12345678-1234-4234-8234-123456789abc';
const choice = {flowId: '00000000-0000-4000-8000-000000000001', accounts: []};

test('resumes verified Telegram after process death without a launch URL', async () => {
  let saved = null, challenge, verified = false, selected = 0;
  const store = {
    load: async () => saved,
    save: async value => { saved = {...value}; },
    clear: async () => { saved = null; }
  };
  function shell() {
    return createTelegramAttemptFlow({
      pendingStore: store, signedIn: () => false, available: () => true,
      onStatus: () => {}, choose: () => { selected++; },
      open: async url => {
        assert.equal(saved?.attempt, attempt);
        assert.equal(new URL(url).searchParams.get('android_attempt'), attempt);
        assert.ok(!url.includes(saved.verifier));
      },
      request: async (path, options) => {
        const body = JSON.parse(options.body);
        if (path === root + 'android/attempts') {
          challenge = body.challenge;
          return Response.json({data: {attempt}});
        }
        assert.equal(path, root + 'android/redeem');
        assert.equal(body.attempt, attempt);
        assert.equal(createHash('sha256').update(body.verifier).digest('base64url'), challenge);
        return Response.json({data: verified ? {status: 'VERIFIED', choice} : {status: 'PENDING'}});
      }
    });
  }
  await shell().start();
  verified = true;
  const restored = shell();
  await Promise.all([restored.check(), restored.check()]);
  assert.equal(selected, 1);
  assert.equal(saved, null);
});

test('only the exact code-free App Link wakes the same Telegram flow', () => {
  assert.deepEqual(route(ORIGIN + '/auth/telegram-android'), {telegram: true});
  for (const suffix of ['/auth/telegram-android/', '/auth/telegram-android?code=test', '/auth/telegram-android#x', '/auth/telegram-android?', '/auth/x/../telegram-android']) {
    assert.equal(route(ORIGIN + suffix), null);
  }
});

function attemptHarness(responder, initial = null) {
  let saved = initial;
  let available = true;
  let opens = 0;
  let selections = 0;
  let time = 1000;
  const statuses = [];
  const calls = [];
  const flow = createTelegramAttemptFlow({
    pendingStore: {
      load: async () => saved,
      save: async value => { saved = value; },
      clear: async () => { saved = null; }
    },
    signedIn: () => false,
    available: () => available,
    onStatus: value => statuses.push(value),
    open: async () => { opens++; },
    choose: async () => { selections++; },
    request: async (path, options) => {
      const action = path.split('/').at(-1);
      calls.push(action);
      return responder(action, JSON.parse(options.body));
    }
  }, () => time);
  return {flow, statuses, calls, saved:()=>saved, opens:()=>opens, selections:()=>selections,
    online: value => { available=value; }, advance: value => { time+=value; }};
}

const pending = {attempt, verifier:'A'.repeat(43), expires:301000};

test('foreground restores an expired pending flow without making a network request', async () => {
  const h=attemptHarness(() => {throw Error('unexpected request');}, pending);
  h.advance(300001);
  await h.flow.foreground(true);
  assert.equal(h.statuses.at(-1),'EXPIRED');
  assert.equal(h.saved(),null);
  assert.deepEqual(h.calls,[]);
});

test('offline start recovers when the app reconnects', async () => {
  const h=attemptHarness(() => Response.json({data:{attempt}}));
  h.online(false);
  await h.flow.start();
  assert.equal(h.statuses.at(-1),'OFFLINE');
  assert.deepEqual(h.calls,[]);
  h.online(true);
  await h.flow.foreground(true);
  assert.equal(h.statuses.at(-1),'READY');
  await h.flow.start();
  assert.equal(h.opens(),1);
  assert.equal(h.saved()?.attempt,attempt);
  await h.flow.foreground(false);
});

test('cancel clears local proof during a slow HTTP request and suppresses its late response', async () => {
  let complete;
  let requested;
  const sent = new Promise(ready => { requested = ready; });
  const h=attemptHarness(action => {
    if(action==='cancel')return Response.json({data:{status:'CANCELED'}});
    requested();
    return new Promise(resolve => {complete=resolve;});
  },pending);
  const running=h.flow.check();
  await sent;
  await h.flow.cancel();
  assert.equal(h.saved(),null);
  assert.equal(h.statuses.at(-1),'CANCELED');
  assert.deepEqual(h.calls,['redeem','cancel']);
  complete(Response.json({data:{status:'VERIFIED',choice}}));
  await running;
  assert.equal(h.selections(),0);
});

test('respect Retry-After on both attempt creation and redemption', async () => {
  const h=attemptHarness(() => new Response(null,{status:429,headers:{'Retry-After':'60'}}));
  await h.flow.start();
  await h.flow.start();
  assert.equal(h.statuses.at(-1),'THROTTLED');
  assert.deepEqual(h.calls,['attempts']);
  h.advance(60000);
  await h.flow.start();
  assert.deepEqual(h.calls,['attempts','attempts']);
  const r=attemptHarness(() => new Response(null,{status:429,headers:{'Retry-After':'12'}}),pending);
  await r.flow.check();
  r.advance(6000);
  await r.flow.check();
  assert.deepEqual(r.calls,['redeem']);
  r.advance(6000);
  await r.flow.check();
  assert.deepEqual(r.calls,['redeem','redeem']);
});

test('a lost redemption response safely restarts when the server reports consumed', async () => {
  let first=true;
  const h=attemptHarness(() => {
    if(first){first=false;throw Error('lost response');}
    return Response.json({data:{status:'CONSUMED'}});
  },pending);
  await h.flow.check();
  assert.equal(h.statuses.at(-1),'ERROR');
  assert.equal(h.saved()?.attempt,attempt);
  h.advance(5000);
  await h.flow.check();
  assert.equal(h.statuses.at(-1),'RESTART');
  assert.equal(h.saved(),null);
  assert.equal(h.selections(),0);
});

test('cancel prevents a delayed retry from starting a fresh Telegram attempt', async () => {
  let finishFirstLoad;
  let saved = null;
  let loads = 0;
  let launches = 0;
  const statuses = [];
  const calls = [];
  const flow = createTelegramAttemptFlow({
    pendingStore: {
      load: () => ++loads === 1 ? new Promise(resolve => { finishFirstLoad = resolve; }) : Promise.resolve(saved),
      save: async value => { saved = value; },
      clear: async () => { saved = null; }
    },
    signedIn: () => false,
    available: () => true,
    onStatus: status => statuses.push(status),
    open: async () => { launches++; },
    choose: async () => {},
    request: async path => {
      calls.push(path);
      return Response.json({data:{attempt}});
    }
  });
  const retry = flow.retry();
  await flow.cancel();
  finishFirstLoad(null);
  await retry;
  assert.equal(launches, 0);
  assert.deepEqual(calls, []);
  assert.deepEqual(statuses, ['CANCELED']);

  await flow.start();
  assert.equal(launches, 1);
  assert.deepEqual(calls, [root + 'android/attempts']);
});
