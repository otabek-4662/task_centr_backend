import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync, mkdirSync, writeFileSync, rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {verifyAssets} from '../scripts/verify-assets.mjs';

test('N01 rejects stale, absent and extra files even if the profile matches',t=>{
  const dir=mkdtempSync(join(tmpdir(),'asset-check-'));
  t.after(()=>rmSync(dir,{recursive:true,force:true}));
  for(const root of ['www','public']){
    mkdirSync(join(dir,root,'app'),{recursive:true});
    for(const name of ['app.js','mobile.js','build-profile.json'])writeFileSync(join(dir,root,'app',name),'current');
  }
  const check=()=>verifyAssets(join(dir,'www'),join(dir,'public'));
  writeFileSync(join(dir,'public/cordova.js'),'');
  writeFileSync(join(dir,'public/cordova_plugins.js'),'');
  check();
  for(const name of ['app/app.js','app/mobile.js','cordova.js','old.js']){
    const path=join(dir,'public',name);
    writeFileSync(path,'stale');
    assert.throws(check,/mismatch/);
    rmSync(path);
    if(name.startsWith('app/'))assert.throws(check,/mismatch/);
    if(name!=='old.js')writeFileSync(path,name.startsWith('app/')?'current':'');
  }
});
