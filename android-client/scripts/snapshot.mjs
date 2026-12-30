// Explicit import from an audited local checkout. Builds never fetch web code.
import {createHash} from 'node:crypto';
import {execFileSync} from 'node:child_process';
import {readFileSync,writeFileSync,cpSync,mkdirSync,readdirSync,statSync} from 'node:fs';
import {join} from 'node:path';
const repo=process.argv[2];
if(!repo)throw Error('node scripts/snapshot.mjs /path/to/task_centr_backend');
const pin=JSON.parse(readFileSync('upstream.json'));
const base=join(repo,'src/main/resources/static/app');
if(!process.argv.includes('--initial-local-archive')){
  const revision=execFileSync('git',['-C',repo,'rev-parse','HEAD'],{encoding:'utf8'}).trim();
  if(revision!==pin.revision || execFileSync('git',['-C',repo,'status','--porcelain','--','src/main/resources/static/app']).length)throw Error('Check pinned SHA and clean source first');
}
const include=['index.html','startup.js','app.js','ui-bind.js','auth-flow.js','auth-flow.css','access.css','home.css','style.css','anime-timeline.js','home-orbit.js','cosmic-cup.js','piyola-3d.png','piyola-sm.webp','piyola.webp','serif.woff2','manrope.woff2','home-serif-italic.woff2','FONT-LICENSES.txt','eclipse','pixel','lunar'];
const files={};
function copy(path){
  const src=join(base,path);
  if(statSync(src).isDirectory())for(const name of readdirSync(src).sort())copy(path+'/'+name);
  else{
    cpSync(src,join('upstream',path));
    files[path]=createHash('sha256').update(readFileSync(src)).digest('hex');
  }
}
mkdirSync('upstream',{recursive:true});
include.forEach(copy);
writeFileSync('upstream.json',JSON.stringify({...pin,files},null,2)+'\n');
