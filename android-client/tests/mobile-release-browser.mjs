// Execute from extracted source root after npm ci and node scripts/build.mjs --qa.
// Usage: CHROME=/path/to/chromium node /absolute/path/chat-browser-regression.mjs
// Uses exact existing fixture; no live network or real account.
import assert from 'node:assert/strict';import {once} from 'node:events';import {createServer} from 'node:http';import {readFile,realpath} from 'node:fs/promises';import {join,sep,extname,resolve} from 'node:path';import {pathToFileURL} from 'node:url';
const {chromium}=await import(pathToFileURL(resolve('node_modules/playwright/index.mjs')));
const {mockBackend}=await import(pathToFileURL(resolve('tests/fixtures/mobile-api.mjs')));
const root=await realpath('www-qa'),types={'.html':'text/html','.js':'text/javascript','.css':'text/css','.json':'application/json','.woff2':'font/woff2','.webp':'image/webp','.png':'image/png','.svg':'image/svg+xml'};
const server=createServer(async(req,res)=>{try{const p=new URL(req.url,'http://127.0.0.1').pathname;const f=await realpath(join(root,decodeURIComponent(p),p.endsWith('/')?'index.html':''));if(!f.startsWith(root+sep))throw Error();res.writeHead(200,{'Content-Type':types[extname(f)]||'application/octet-stream'});res.end(await readFile(f));}catch{res.writeHead(404).end()}});
server.listen(0,'127.0.0.1');await once(server,'listening');const origin='http://127.0.0.1:'+server.address().port;
const browser=await chromium.launch({executablePath:process.env.CHROME||undefined});
try{
const context=await browser.newContext({viewport:{width:393,height:851},isMobile:true,hasTouch:true,deviceScaleFactor:2,reducedMotion:'reduce',serviceWorkers:'block',locale:'uz-UZ'});
const mock=await mockBackend(context,origin);const page=await context.newPage();page.setDefaultTimeout(25000);
await page.goto(origin+'/#login');await page.locator('#login-username').fill('sinov');await page.locator('#login-password').fill('Sinov2026');await page.locator('#btn-auth-submit').tap();await page.locator('.list[data-col="w1-todo"]').waitFor();await page.locator('#loader').waitFor({state:'hidden'});await page.locator('#live-indicator.connected').waitFor({state:'attached'});

await page.route('**/api/workspaces/*/reports/summary',route=>route.fulfill({status:503,json:{message:'mock reports unavailable'}}));
await page.route('**/api/workspaces/*/sprints/velocity',route=>route.fulfill({json:{success:true,data:{sprints:[]}}}));
await page.route('**/api/workspaces/*/activities?*',route=>route.fulfill({json:{success:true,data:{content:[]}}}));
await page.locator('.tab-btn[data-tab="stats"]').tap();
await page.locator('#stats-container .stats-grid').waitFor();
const partial=await page.locator('#stats-container').innerText();assert.match(partial,/Qisman ma’lumot/);assert.match(partial,/Jamoa hisoboti hozircha mavjud emas/);assert.doesNotMatch(partial,/a’zolarga vazifalar biriktirilmagan/);console.log('STATS_PARTIAL_REPORT_RECOVERY PASS');
await page.evaluate(()=>{allWorkspaces=[];currentWsId=null;document.getElementById('stats-ws').replaceChildren();void window.loadStats()});
const empty=await page.locator('#stats-container').innerText();assert.match(empty,/Ish maydoni/);assert.match(empty,/Qayta urinish/);assert.equal(await page.locator('#stats-container .stats-grid').count(),0);console.log('STATS_EMPTY_REPLACES_OLD_CONTENT PASS');
await context.close();
}finally{await browser.close();server.close()}
