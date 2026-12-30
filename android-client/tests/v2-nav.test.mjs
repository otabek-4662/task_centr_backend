import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import {adaptIndex,adaptApp} from '../scripts/v2-adapter.mjs';
const source=p=>fs.readFileSync(new URL('../upstream-v2/'+p,import.meta.url),'utf8');
test('mobile navigation has four daily destinations plus More and retains secondary destinations in the dialog',()=>{
 const html=adaptIndex(source('index.html'),true,false),nav=html.match(/<nav class="bottom-tab-bar[^"]*"[^>]*>([\s\S]*?)<\/nav>/)?.[1],menu=html.match(/<dialog[^>]+id="mobile-more-menu"[\s\S]*?<\/dialog>/)?.[0];
 assert.ok(nav&&menu);
 assert.deepEqual([...nav.matchAll(/data-tab="([^"]+)"/g)].map(m=>m[1]),['board','mytasks','chat','profile']);
 assert.match(nav,/id="mobile-more-button"/);
 assert.deepEqual([...menu.matchAll(/data-tab="([^"]+)"/g)].map(m=>m[1]),['sprints','stats','workspace','settings','games','admin']);
 assert.match(adaptApp(source('app.js')),/closeAppNavigation\(\);/);
});
