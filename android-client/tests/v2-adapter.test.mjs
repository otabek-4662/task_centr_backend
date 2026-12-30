import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import { adaptApp, adaptIndex, adaptAuth } from '../scripts/v2-adapter.mjs';
const source=p=>fs.readFileSync(new URL('../upstream-v2/'+p,import.meta.url),'utf8');
test('V2 transports only through native request/socket, and retains shared Muloqot/profile/XP paths',()=>{
 const out=adaptApp(source('app.js'));
 assert.match(out,/const API = Mobile.origin/);
 assert.match(out,/await Mobile.request\(API \+ path/);
 assert.match(out,/const socket = Mobile.socket\(\)/);
 assert.match(out,/chatRoomSubscriptions/);
 assert.match(out,/ChoySocialProfile/);
 assert.match(out,/sakuraMotionAllowed\(\) \{\s*return !Mobile.lite/);
 assert.doesNotMatch(out,/const urlToken/);
 assert.doesNotMatch(out,/api\/v1\/config\/public/,'optional bot configuration must not stall the native board');
 assert.match(out,/Mobile.files.download/);
 assert.doesNotMatch(out,/fetch\(API/);
});
test('V2 startup keeps native CSP/loader and the social script, without eager GPU',()=>{
 const html=adaptIndex(source('index.html'),true,false);
 assert.match(html,/Content-Security-Policy/);
 assert.match(html,/src="\/app\/mobile.js"/);
 assert.match(html,/\/app\/profile-social.js\?v=4" data-entry/);
 assert.doesNotMatch(html,/browser-session.js|fonts.googleapis.com|modulepreload/);
 assert.match(html,/href="#telegram" data-telegram="true"/);
});
test('native Gmail verification stays within trusted backend and root URL',()=>{
 const a=adaptAuth(source('auth-flow.js'));
 assert.match(a,/await Mobile.request\(/);
 assert.match(a,/url\?\.origin !== Mobile.origin/);
 assert.doesNotMatch(a,/location.replace\('\/app\/'\)/);
});

function loadWorkspaceCode(env) {
  const app = adaptApp(source('app.js'));
  const latestRead = app.slice(app.indexOf('function latestRead('), app.indexOf('function pageButtons('));
  const loadWorkspaces = app.slice(app.indexOf('async function loadWorkspacesList('), app.indexOf('function selectWorkspace('));
  vm.createContext(env);
  vm.runInContext('const reads=new Map();\n' + latestRead + loadWorkspaces, env);
}

test('a late starter workspace response cannot overwrite the workspace list of a new session', async () => {
  let notifyCreated, finishCreate;
  const created = new Promise(resolve => { notifyCreated = resolve; });
  const pending = new Promise(resolve => { finishCreate = resolve; });
  const statsPicker = {innerHTML:'current session', appendChild() {}};
  const env = {
    sessionEpoch:1,
    interactiveReadTimeout:10000,
    allWorkspaces:[],
    endpoints:{workspaces:'/api/workspaces'},
    document:{
      getElementById:() => statsPicker,
      createElement:() => ({})
    },
    window:{cupLoader:{advance(){}}},
    storageGet:(_key, done) => done(null, null),
    api:(_url, options) => {
      if (options?.method === 'POST') {
        notifyCreated();
        return pending;
      }
      return Promise.resolve({data:{content:[],totalPages:0}});
    }
  };
  loadWorkspaceCode(env);

  const oldSession = env.loadWorkspacesList();
  await created;
  env.sessionEpoch++;
  const currentWorkspaces = [{id:'current-workspace'}];
  env.allWorkspaces = currentWorkspaces;
  finishCreate({data:{id:'old-workspace'}});
  await oldSession;

  assert.equal(env.allWorkspaces, currentWorkspaces);
  assert.equal(statsPicker.innerHTML, 'current session');
});

test('a failed task link from an expired session preserves the current link and UI', async () => {
  let notifyRequested, failOldTask;
  const requested = new Promise(resolve => { notifyRequested = resolve; });
  const pending = new Promise((_resolve, reject) => { failOldTask = reject; });
  const alerts = [];
  const env = {
    sessionEpoch:1,
    interactiveReadTimeout:10000,
    allWorkspaces:[],
    initialTaskId:'old-task',
    endpoints:{workspaces:'/api/workspaces'},
    document:{getElementById:() => null},
    window:{cupLoader:{advance(){}}},
    storageGet:(_key, done) => done(null, null),
    tgAlert:message => alerts.push(message),
    api:path => {
      if (path === '/api/tasks/old-task') {
        notifyRequested();
        return pending;
      }
      return Promise.resolve({data:{content:[{id:'workspace'}],totalPages:1}});
    }
  };
  loadWorkspaceCode(env);

  const oldSession = env.loadWorkspacesList();
  await requested;
  env.sessionEpoch++;
  env.initialTaskId = 'current-task';
  failOldTask(new Error('Old task request failed'));
  await oldSession;

  assert.equal(env.initialTaskId, 'current-task');
  assert.deepEqual(alerts, []);
});
