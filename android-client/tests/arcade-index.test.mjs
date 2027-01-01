import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync as read} from 'node:fs';
import {createHash} from 'node:crypto';
import {arcadeIndex} from '../scripts/arcade-index.mjs';

const resources=new URL('../../src/main/resources/',import.meta.url);
const index=JSON.parse(arcadeIndex());
test('catalog is complete, classic games reuse one file, collections stay separate',()=>{
  assert.equal(index.games.length,31);
  const classics=index.games.filter(game=>game.entry==='games.js');
  assert.equal(classics.length,12);
  for(const game of classics)assert.deepEqual(game.assets,['games.js']);
  for(const game of index.games){
    assert.ok(game.assets.includes(game.entry));
    for(const p of game.assets){
      assert.ok(index.files[p]);
      if(p.startsWith('arcade/collection/'))assert.ok(p.startsWith('arcade/collection/'+game.id+'/'));
      assert.ok(!p.endsWith('.zip'));
    }
  }
});
test('every downloadable file is public on the web route and hash pinned',()=>{
  const config=read(new URL('../java/com/taskcenter/config/WebMvcConfig.java',resources),'utf8');
  const paths=new Set(read(new URL('arcade-collection-paths.txt',resources),'utf8').trim().split(/\r?\n/));
  for(const [name,meta] of Object.entries(index.files)){
    if(name.startsWith('arcade/collection/'))assert.ok(paths.has(name.slice('arcade/collection/'.length)));
    else assert.ok(config.includes('"/'+name+'"'));
    const bytes=read(new URL('static/app/'+name,resources));
    assert.deepEqual(meta,{size:bytes.length,sha:createHash('sha256').update(bytes).digest('hex')});
  }
});
test('game view is private and has no Capacitor, file or native JS interface',()=>{
  const root=new URL('../android/app/src/main/',import.meta.url);
  assert.match(read(new URL('AndroidManifest.xml',root),'utf8'),/android:name=".net.ArcadeActivity" android:exported="false"/);
  const player=read(new URL('java/uz/choylashamiz/app/net/ArcadeActivity.java',root),'utf8');
  assert.match(player,/class ArcadeActivity extends Activity/);
  assert.doesNotMatch(player,/addJavascriptInterface|registerPlugin|com\.getcapacitor|SessionHttp|SecretFiles/);
  for(const rule of ['setAllowFileAccess(false)','setAllowContentAccess(false)','setDomStorageEnabled(false)','setBlockNetworkLoads(true)'])
    assert.ok(player.includes(rule));
  assert.match(player,/void onPause\(\)\{\s*release\(\)/);
});
