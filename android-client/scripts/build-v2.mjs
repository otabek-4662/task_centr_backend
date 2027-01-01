import {execFileSync} from 'node:child_process';
import {build} from 'esbuild';
import {adaptApp,adaptAuth,adaptIndex} from './v2-adapter.mjs';
import {createHash} from 'node:crypto';
import {readFileSync as read,writeFileSync as write,cpSync,mkdirSync,rmSync} from 'node:fs';
import {dirname} from 'node:path';
const qa=process.argv.includes('--qa');
const git=(...args)=>execFileSync('git',args,{encoding:'utf8'}).trim();
const androidSourceRevision=git('rev-parse','HEAD');
const dirty=Boolean(git('status','--porcelain','--untracked-files=all','--','.'));
const handoff=process.env.ANDROID_TELEGRAM_HANDOFF!=='0';
const backendContractRevision=process.env.CHOY_RC3_BACKEND_REVISION || null;
if(backendContractRevision&&!/^[a-f0-9]{40}$/.test(backendContractRevision))throw Error('Invalid backend revision');
const dir=qa?'www-qa':'www',app=dir+'/app/';
const pin=JSON.parse(read('upstream-v2.json'));
rmSync(dir,{recursive:true,force:true});mkdirSync(app,{recursive:true});
for(const [path,hash] of Object.entries(pin.files)){
  if(!/^[a-zA-Z0-9_./-]+$/.test(path)||path.includes('..'))throw Error('Invalid snapshot path');
  const from='upstream-v2/'+path;
  if(createHash('sha256').update(read(from)).digest('hex')!==hash)throw Error('Unpinned web asset '+path);
  if(path!=='index.html'){mkdirSync(dirname(app+path),{recursive:true});cpSync(from,app+path);}
}
let index=adaptIndex(read('upstream-v2/index.html','utf8'),handoff,qa);
if(!qa)index=index.replace('<input type="file" id="attachment-file-input">','<input type="file" id="attachment-file-input" hidden style="display:none" aria-hidden="true">');
write(dir+'/index.html',index);
write(app+'app.js',adaptApp(read('upstream-v2/app.js','utf8'),{qa}));
write(app+'auth-flow.js',adaptAuth(read('upstream-v2/auth-flow.js','utf8')));
cpSync('src/startup.js',app+'startup.js');
const authCss=read(app+'auth-flow.css','utf8').replace(/((?:min-)?height:\s*[^;{}]*100dvh[^;{}]*);?/g,(_,d)=>d.replaceAll('100dvh','100vh')+';'+d+';');
write(app+'auth-flow.css',authCss);
cpSync('src/mobile.css',app+'mobile.css');
write(app+'fonts.css','@font-face{font-family:Inter;src:url(manrope.woff2);font-weight:400 800;font-display:swap}@font-face{font-family:"Plus Jakarta Sans";src:url(manrope.woff2);font-weight:400 800;font-display:swap}');
cpSync('node_modules/sortablejs/Sortable.min.js',app+'Sortable.min.js');
cpSync('node_modules/sortablejs/LICENSE',app+'Sortable-LICENSE.txt');
await build({entryPoints:['src/mobile.ts'],outfile:app+'mobile.js',format:'iife',bundle:true,platform:'browser',target:'chrome96',define:{__QA__:String(qa),__HANDOFF__:String(handoff),__INDEPENDENT__:String(handoff)},minify:true,legalComments:'eof'});
if(!qa&&/qa-session|qa-drafts-/.test(read(app+'mobile.js','utf8')))throw Error('QA fixture in release');
write(app+'build-profile.json',JSON.stringify({schema:2,qa,androidSourceRevision,dirty,telegramNativeHandoff:handoff,telegramIndependentAttempt:handoff,embeddedWebRevision:pin.revision,backendContractRevision,releaseCandidate:true},null,2));
console.log('Built Android V2 '+dir+' at '+pin.revision.slice(0,8));
