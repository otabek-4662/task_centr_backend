// One disposable backend per browser context. Unmatched requests must fail the test.
import assert from 'node:assert/strict';
import { createHash, randomUUID } from 'node:crypto';
import { EventEmitter, once } from 'node:events';

const user = { id: 'u1', name: 'sinov', fullName: 'Aziza Karimova', role: 'USER', accountNumber: 42 };
const contact = { id: 'u2', name: 'sardor', fullName: 'Sardor Aliyev', online: true };
const pageOf = content => ({ content, number: 0, totalElements: content.length, totalPages: 1 });
const board = id => [
  { id: id + '-todo', title: 'Rejada', isDone: false },
  { id: id + '-done', title: 'Bajarildi', isDone: true }
];

export async function mockBackend(context, origin) {
  const failures = [];
  const calls = [];
  const flowId = randomUUID();
  const claim = Buffer.from(JSON.stringify({ exp: Math.floor(Date.now() / 1000) + 3600 })).toString('base64url');
  const session = { token: 'qa.' + claim + '.qa', refreshToken: randomUUID() };
  const workspaces = [{ id: 'w1', title: 'Jamoa', role: 'OWNER' }];
  const columns = { w1: board('w1') };
  const tasks = [{ id: 'first', workspaceId: 'w1', columnId: 'w1-todo', publicId: 'CH-1',
    title: 'Haftalik rejani tuzish', priority: 'HIGH', assignees: [user] }];
  const messages = { public: [], direct: [] };
  const checks = [];
  const auth = '/api/v2/auth';
  let signedIn = false;
  let androidAttempt, androidChallenge, androidVerified=false, androidChoice=false;
  const login = () => {
    signedIn = true;
    return { session };
  };

  function api(method, path, body, headers) {
    const key = method + ' ' + path;
    calls.push(key);
    if (key === 'POST ' + auth + '/telegram/android/attempts') {
      assert.match(body.challenge,/^[A-Za-z0-9_-]{43}$/);
      androidAttempt=randomUUID();androidChallenge=body.challenge;
      return {attempt:androidAttempt};
    }
    if (key === 'POST ' + auth + '/telegram/android/redeem' || key === 'POST ' + auth + '/telegram/android/cancel') {
      assert.equal(body.attempt,androidAttempt);
      assert.equal(createHash('sha256').update(body.verifier).digest('base64url'),androidChallenge);
      if(key.endsWith('/cancel')){androidAttempt=null;return {status:'CANCELED'};}
      if(!androidVerified)return {status:'PENDING'};
      if(androidChoice)return {status:'CONSUMED'};
      androidChoice=true;
      return {status:'VERIFIED',choice:{flowId,accounts:[user]}};
    }
    if (key === 'POST ' + auth + '/telegram/select-login') {
      assert.equal(androidChoice,true);
      assert.deepEqual(body,{flowId,userId:user.id});
      return {nextAction:'VERIFY_DEVICE',flowId,channels:['TELEGRAM']};
    }
    if (key === 'POST ' + auth + '/login') {
      assert.ok(body.name && body.password);
      if (body.name === 'telefon') return { nextAction: 'VERIFY_DEVICE', flowId, channels: ['GMAIL', 'TELEGRAM'] };
      return login();
    }
    if (key === 'POST ' + auth + '/register') {
      assert.equal(body.name, 'yangi');
      assert.ok(body.password.length >= 8);
      return login();
    }
    if (key === 'POST ' + auth + '/gmail/login') {
      assert.deepEqual(body, { gmail: 'choy.qa@gmail.com', method: 'CODE' });
      return { flowId };
    }
    if (key === 'POST ' + auth + '/gmail/login/' + flowId + '/verify') {
      assert.equal(body.proof, '123456');
      return { accounts: [{ userId: user.id, name: user.name, accountNumber: 42, selectionToken: flowId }] };
    }
    if (key === 'POST ' + auth + '/gmail/login/' + flowId + '/complete') {
      assert.deepEqual(body, { userId: user.id, selectionToken: flowId });
      return login();
    }
    if (key === 'POST ' + auth + '/login/' + flowId + '/send') {
      assert.deepEqual(body, { channel: 'TELEGRAM', method: 'CODE' });
      return { flowId };
    }
    if (key === 'POST ' + auth + '/login/' + flowId + '/verify') {
      assert.equal(body.proof, '654321');
      return login();
    }
    assert.ok(signedIn, 'Request before sign-in or after logout: ' + key);
    if (key === 'POST /api/auth/refresh') return { accessToken: session.token, refreshToken: session.refreshToken };
    if (key === 'POST /api/auth/logout') {
      signedIn = false;
      return null;
    }
    assert.ok(headers.authorization === 'Bearer ' + session.token, 'Missing bearer on ' + key);
    switch (key) {
      case 'GET /api/me': return {...user,writeOperations:true};
      case 'GET /api/profiles/me': return {...user,owner:true,bio:'Sinov profili',statistics:{assigned:1,done:0,focusSessions:0},visibility:{}};
      case 'GET /api/xp/me': return {enabled:false,lifetimeXp:0,availableXp:0,adminBonusXp:0,level:0,achievements:[]};
      case 'GET /api/xp/me/shop': return {availableXp:0,items:[],inventory:[]};
      case 'GET /api/chat/blocks': return pageOf([]);
      case 'GET /api/chat/capabilities': return {canModeratePublic:false};
      case 'GET /api/chat/conversations/unified': return {items:[{kind:'PUBLIC',key:'global',title:'Umumiy xona',unread:0,pinned:false,archived:false,notificationMode:'ALL'},{kind:'DIRECT',key:'u2',title:contact.fullName,unread:0,pinned:false,archived:false,notificationMode:'ALL'}],hasMore:false,nextOffset:2};
      case 'GET /api/v1/config/public': return { botUsername: 'qa_bot' };
      case 'GET /api/notifications': return pageOf([]);
      case 'GET /api/timers/active': return null;
      case 'GET /api/workspaces': return pageOf(workspaces);
      case 'POST /api/workspaces': {
        assert.equal(body.initDefaultColumns, true);
        const created = { ...body, id: 'w2', role: 'OWNER' };
        workspaces.push(created);
        columns.w2 = board('w2');
        return created;
      }
      case 'GET /api/contacts': return [contact];
      case 'GET /api/chat/conversations': return [];
      case 'POST /api/chat/direct/u2/read-all': return null;
      case 'GET /api/chat/public': return pageOf(messages.public);
      case 'GET /api/chat/direct/u2': return pageOf(messages.direct);
      case 'POST /api/chat/public':
      case 'POST /api/chat/direct': {
        const channel = path.split('/').at(-1);
        if (channel === 'direct') assert.equal(body.recipientId, contact.id);
        const message = { ...body, senderId: user.id, id: randomUUID() };
        messages[channel].unshift(message);
        return message;
      }
    }
    if(/^\/api\/chat\/state\/(PUBLIC|DIRECT)\/[^/]+(?:\/read)?$/.test(path))return {preferences:{notificationMode:'ALL',pinned:false,archived:false},lastReadId:body?.messageId||null};
    if(/^\/api\/chat\/tools\/(PUBLIC|DIRECT)\/[^/]+\/pin$/.test(path))return null;
    if(path==='/api/chat/users')return pageOf([contact]);
    const [, , resource, id, sub, item, action] = path.split('/');
    if (resource === 'workspaces' && columns[id]) {
      if (method === 'GET') {
        if (sub === 'columns') return columns[id].map(c => ({ ...c, tasks: tasks.filter(t => t.columnId === c.id) }));
        if (sub === 'members') return [user];
        if (['labels', 'directions', 'sprints'].includes(sub)) return [];
        if (sub === 'tasks' && ['subtasks', 'worklogs'].includes(action)) return [];
      }
      if (sub === 'columns') {
        if (method === 'POST' && !item) {
          const column = { ...body, id: randomUUID() };
          columns[id].push(column);
          return column;
        }
        const index = columns[id].findIndex(c => c.id === item);
        assert.notEqual(index, -1, key);
        if (method === 'PATCH') return Object.assign(columns[id][index], body);
        if (method === 'DELETE') {
          assert.ok(!tasks.some(t => t.columnId === item));
          return columns[id].splice(index, 1)[0];
        }
      }
      if (sub === 'tasks') {
        if (method === 'POST' && !item) {
          assert.ok(columns[id].some(c => c.id === body.columnId));
          const created = { ...body, workspaceId: id, id: randomUUID(), publicId: 'CH-2' };
          tasks.push(created);
          return created;
        }
        const index = tasks.findIndex(t => t.id === item && t.workspaceId === id);
        assert.notEqual(index, -1, key);
        if (method === 'PATCH' && (!action || action === 'reorder')) {
          if(action==='reorder'||Object.hasOwn(body,'columnId'))assert.ok(columns[id].some(c => c.id === body.columnId));
          return Object.assign(tasks[index], body);
        }
        if (method === 'DELETE' && !action) return tasks.splice(index, 1)[0];
      }
    }
    if (resource === 'tasks' && tasks.some(t => t.id === id)) {
      if (sub === 'checklists') {
        if (method === 'GET') return checks;
        if (method === 'POST') {
          const check = { ...body, id: randomUUID(), isCompleted: false };
          checks.push(check);
          return check;
        }
        if (method === 'PUT') return Object.assign(checks.find(c => c.id === item), body);
      }
      if (method === 'GET' && ['comments', 'activities'].includes(sub)) return pageOf([]);
      if (method === 'GET' && sub === 'dependencies') return { blocking: [], blockedBy: [] };
      if (method === 'GET' && sub === 'attachments') return [];
    }
    throw Error('Unmocked endpoint: ' + key);
  }

  await context.route('**/*', async route => {
    const request = route.request();
    const url = new URL(request.url());
    if (url.origin !== origin) {
      failures.push('External request: ' + url.origin);
      return route.abort('blockedbyclient');
    }
    if (!url.pathname.startsWith('/api/')) return route.continue();
    let data;
    try {
      data = api(request.method(), url.pathname, request.postDataJSON(), request.headers());
    } catch (error) {
      failures.push(error.message);
      return route.fulfill({ status: 500, json: { success: false, message: 'QA' } });
    }
    return route.fulfill({ json: { success: true, message: 'ok', data } });
  });

  const subscriptions = new Map();
  const events = new EventEmitter();
  await context.routeWebSocket(/.*/, socket => {
    // Never call connectToServer(), even for an unexpected URL.
    if (socket.url() !== origin.replace('http:', 'ws:') + '/ws') {
      failures.push('Unexpected WebSocket destination');
      return socket.close();
    }
    socket.onMessage(frame => {
      if (frame === '\n') return;
      const [command, ...lines] = frame.split('\n');
      const header = name => lines.find(line => line.startsWith(name + ':'))?.slice(name.length + 1);
      if (command === 'CONNECT') {
        if (!signedIn || header('Authorization') !== 'Bearer ' + session.token) {
          failures.push('STOMP connection without a valid QA session');
          return socket.close();
        }
        subscriptions.clear();
        socket.send('CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
      } else if (command === 'SUBSCRIBE') {
        const destination = header('destination');
        subscriptions.set(destination, { socket, id: header('id') });
        events.emit(destination);
      } else if (command === 'UNSUBSCRIBE') {
        for (const [key, sub] of subscriptions) if (sub.id === header('id')) subscriptions.delete(key);
      } else failures.push('Unexpected STOMP command: ' + command);
    });
  });
  async function publish(destination, body) {
    if (!subscriptions.has(destination)) await once(events, destination, { signal: AbortSignal.timeout(5000) });
    const { socket, id } = subscriptions.get(destination);
    socket.send(`MESSAGE\ndestination:${destination}\nsubscription:${id}\nmessage-id:${randomUUID()}\n\n${JSON.stringify(body)}\0`);
  }
  return { failures, calls, messages, publish, subscriptions, confirmAndroid:()=>{androidVerified=true;} };
}
