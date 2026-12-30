import assert from 'node:assert/strict';
import test from 'node:test';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';
const source=readFileSync(new URL('../src/startup.js',import.meta.url),'utf8');
function fakeLink(theme) {return {theme,sheet:null,media:'print',dataset:{},onload:null,onerror:null,href:theme? '': '/critical.css',getAttribute:n=>n==='data-entry-theme'?theme:n==='data-href'?`/${theme}.css`:null};}
async function boot({theme=null}={}) {
  const critical=fakeLink(null), lunar=fakeLink('lunar'), eclipse=fakeLink('eclipse');
  const loader={dataset:{},style:{},toggleAttribute(){}};
  const retry={classList:{remove(){}},hidden:false};
  let started=false, firstScript=false, nativeDone;
  const native=new Promise(resolve=>{nativeDone=resolve});
  const doc={hidden:false,readyState:'complete',getElementById:id=>id==='loader'?loader:id==='loader-retry'?retry:{},addEventListener(){},querySelectorAll:s=>s==='[data-entry-style]'?[critical]:s==='[data-entry-theme]'?[lunar,eclipse]:s==='[data-entry]'?[{href:'/entry.js'}]:[],createElement:()=>({}),head:{append(script){firstScript=true;script.onload()}},documentElement:{classList:{remove(){}}}};
  const context={document:doc,window:{},matchMedia:()=>({matches:false,addEventListener(){}}),localStorage:{getItem:key=>key==='tc_theme'?theme:null},Mobile:{prepare(){started=true;return native}},setTimeout:()=>1,clearTimeout(){},location:{reload(){}}};
  vm.runInNewContext(source,context); const flush=()=>new Promise(resolve=>setImmediate(resolve)); await flush();
  return {critical,lunar,eclipse,context,flush,nativeDone,started:()=>started,firstScript:()=>firstScript};
}
test('native preparation overlaps pending critical stylesheet after DOM parse',async()=>{
  const b=await boot(); assert.equal(b.started(),true); assert.equal(b.firstScript(),false);
  b.nativeDone(); await b.flush(); assert.equal(b.firstScript(),false);
  b.critical.onload(); await b.flush(); assert.equal(b.firstScript(),true);
});
test('unselected optional theme sheets do not gate first screen; theme selection loads on demand',async()=>{
  const b=await boot(); b.nativeDone(); b.critical.onload(); await b.flush(); assert.equal(b.firstScript(),true);
  assert.equal(b.lunar.href,''); assert.equal(b.eclipse.href,'');
  let ready=false; const p=b.context.window.cupLoader.theme('lunar').then(()=>{ready=true});
  assert.equal(b.lunar.href,'/lunar.css'); assert.equal(ready,false); b.lunar.onload(); await p; assert.equal(ready,true);
  assert.equal(b.eclipse.href,'');
});
test('persisted optional theme is ready before entry scripts execute',async()=>{
  const b=await boot({theme:'eclipse'}); b.nativeDone();b.critical.onload();await b.flush();
  assert.equal(b.eclipse.href,'/eclipse.css'); assert.equal(b.firstScript(),false); b.eclipse.onload();await b.flush(); assert.equal(b.firstScript(),true);
});
