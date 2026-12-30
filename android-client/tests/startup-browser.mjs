import assert from 'node:assert/strict';
import {once} from 'node:events';
import {createServer} from 'node:http';
import {readFile,realpath} from 'node:fs/promises';
import {join,sep,extname} from 'node:path';
import {chromium} from 'playwright';
import {mockBackend} from './fixtures/mobile-api.mjs';
const root=await realpath(process.env.BUILD_ROOT || 'www-qa');
const types={'.html':'text/html','.js':'text/javascript','.css':'text/css','.json':'application/json','.woff2':'font/woff2','.ttf':'font/ttf','.webp':'image/webp','.png':'image/png','.svg':'image/svg+xml'};
const server=createServer(async(req,res)=>{try{const path=new URL(req.url,'http://127.0.0.1').pathname;const file=await realpath(join(root,decodeURIComponent(path),path.endsWith('/')?'index.html':''));if(!file.startsWith(root+sep))throw Error();res.writeHead(200,{'Content-Type':types[extname(file)]||'application/octet-stream'});res.end(await readFile(file));}catch{res.writeHead(404).end()}});
server.listen(0,'127.0.0.1');await once(server,'listening');const origin='http://127.0.0.1:'+server.address().port;
const browser=await chromium.launch({executablePath:process.env.CHROME||undefined});
const expectNew=!process.env.BASELINE;
try{
 const context=await browser.newContext({viewport:{width:393,height:851},isMobile:true,hasTouch:true,reducedMotion:'reduce',serviceWorkers:'block'});
 await mockBackend(context,origin);const page=await context.newPage();page.setDefaultTimeout(15000);
 const seen=[];page.on('request',r=>seen.push(new URL(r.url()).pathname));
 let release; const held=new Promise(resolve=>{release=resolve});
 await page.route('**/app/lunar/theme.css*', async route=>{await held; await route.continue()});
 await page.goto(origin,{waitUntil:'domcontentloaded'});
 const home=page.locator('.home-primary');let beforeRelease;
 try {await home.click({trial:true,timeout:4000});beforeRelease=true;}catch{beforeRelease=false;}
 release();await home.waitFor({state:'visible'});
 console.log('HOME_INTERACTIVE_WHILE_OPTIONAL_CSS_HELD='+beforeRelease);
 if(expectNew){assert.equal(beforeRelease,true); assert.equal(seen.includes('/app/lunar/theme.css'),false); assert.equal(seen.includes('/app/eclipse/scene.css'),false); assert.equal(seen.includes('/app/cosmic-cup.js'),false);}
 const homeTargets=await page.locator('.home-signin,.home-pause').evaluateAll(nodes=>nodes.map(el=>({name:el.className,w:Math.round(el.getBoundingClientRect().width),h:Math.round(el.getBoundingClientRect().height)})));
 console.log('HOME_TARGETS='+JSON.stringify(homeTargets)); if(expectNew)for(const x of homeTargets){assert.ok(x.w>=48&&x.h>=48,JSON.stringify(x));}
 await page.goto(origin+'/?startup-test=1#login');await page.locator('#login-username').fill('sinov');await page.locator('#login-password').fill('Sinov2026');await page.locator('#btn-auth-submit').tap();await page.locator('.list[data-col="w1-todo"]').waitFor();
 const targets=await page.locator('#app-shell .col-btn:visible,#main-filters .chip:visible').evaluateAll(nodes=>nodes.slice(0,10).map(el=>({name:el.className,w:Math.round(el.getBoundingClientRect().width),h:Math.round(el.getBoundingClientRect().height)})));
 console.log('BOARD_TARGETS='+JSON.stringify(targets));if(expectNew)for(const x of targets){assert.ok(x.w>=48&&x.h>=48,JSON.stringify(x))}
 await page.locator('#mobile-tab-profile').tap();await page.locator('[data-theme-val="lunar"]').tap();await page.locator('html[data-theme="lunar"]').waitFor();assert.ok(seen.includes('/app/lunar/theme.css'));await page.locator('[data-theme-val="light"]').tap();await page.locator('html[data-theme="light"]').waitFor();
 console.log('THEME_SWITCH_READY PASS');await context.close();
}finally{await browser.close();server.close();}
