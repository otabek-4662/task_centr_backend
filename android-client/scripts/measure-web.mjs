import {createServer} from 'node:http';
import {readFile} from 'node:fs/promises';
import {resolve,extname} from 'node:path';
import {chromium} from 'playwright';
const dir=resolve('www-qa');
const types={'.html':'text/html','.js':'text/javascript','.css':'text/css','.webp':'image/webp','.png':'image/png','.woff2':'font/woff2'};
const server=createServer(async(req,res)=>{
  const path=resolve(dir,'.'+new URL(req.url,'http://localhost').pathname.replace(/^\/$/,'/index.html'));
  if(!path.startsWith(dir+'/')){res.writeHead(404).end();return}
  try {const data=await readFile(path);res.setHeader('Content-Type',types[extname(path)]||'application/octet-stream');res.end(data)}
  catch {res.writeHead(404).end()}
});
await new Promise(ok=>server.listen(0,'127.0.0.1',ok));
const origin='http://127.0.0.1:'+server.address().port;
const browser=await chromium.launch({executablePath:process.env.CHROME||undefined});
const results=[];
try {
  for(let i=0;i<9;i++){
    const context=await browser.newContext({viewport:{width:393,height:851},reducedMotion:'reduce',isMobile:true,hasTouch:true});
    await context.route('**/*',r=>r.request().url().startsWith(origin+'/')?r.continue():r.abort());
    const page=await context.newPage();
    await page.goto(origin);
    await page.locator('.home-primary').waitFor({state:'visible'});
    const ready=await page.evaluate(()=>Math.round(performance.now()));
    await page.reload();
    await page.locator('.home-primary').waitFor({state:'visible'});
    const warm=await page.evaluate(()=>Math.round(performance.now()));
    results.push({ready,warm});
    await context.close();
  }
  const median=key=>results.map(row=>row[key]).sort((a,b)=>a-b)[4];
  console.log(JSON.stringify({browser:browser.version(),resolution:'393x851',runs:results,medianMs:{freshContext:median('ready'),reload:median('warm')}},null,2));
} finally {await browser.close();server.close()}
