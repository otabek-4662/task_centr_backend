import {readFileSync} from 'node:fs';
import {createHash} from 'node:crypto';
import {runInNewContext} from 'node:vm';

// Only signed metadata travels with Android. No game scripts, images or audio.
export function arcadeIndex() {
  const root=new URL('../../src/main/resources/',import.meta.url);
  const read=path=>readFileSync(new URL('static/app/'+path,root));
  const web=read('games.js').toString();
  const declarations=web.match(/const GAMES_CATALOG = [\s\S]+?const allGames = \[.*?\];/)?.[0];
  if(!declarations)throw Error('Web Arcade catalog changed');
  const games=runInNewContext(declarations+'\nallGames',Object.create(null),{
    timeout:500,contextCodeGeneration:{strings:false,wasm:false}
  });
  const paths=readFileSync(new URL('arcade-collection-paths.txt',root),'utf8').trim().split(/\r?\n/);
  const files=Object.create(null);
  const entries=games.map(({id,title,icon,tag,desc,file,collection})=>{
    const entry=file?'arcade/'+file+'.html':'games.js';
    const assets=!file?[entry]:collection?
      paths.filter(p=>p.startsWith(id+'/')&&!p.endsWith('.zip')).map(p=>'arcade/collection/'+p):
      [entry,'arcade/'+file+'.js','arcade/LICENSE'];
    if(!assets.includes(entry)||!/^[a-z0-9-]+$/.test(id))throw Error('Invalid arcade entry '+id);
    if(file && read(entry).includes('score-bridge.js'))assets.push('arcade/score-bridge.js');
    for(const path of assets){
      if(!/^(games\.js|arcade\/[A-Za-z0-9_./-]+)$/.test(path)||path.includes('..'))throw Error(path);
      if(files[path])continue;
      const bytes=read(path);
      files[path]={size:bytes.length,sha:createHash('sha256').update(bytes).digest('hex')};
    }
    return {id,title,icon,tag,desc,entry,assets};
  });
  if(new Set(entries.map(g=>g.id)).size!==entries.length)throw Error('Duplicate arcade ID');
  return JSON.stringify({games:entries,files});
}
