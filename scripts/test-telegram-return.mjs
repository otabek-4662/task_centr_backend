// Disposable static fixture only; never invokes a real Telegram identity or server.
import assert from 'node:assert/strict';
import http from 'node:http';
import fs from 'node:fs/promises';
import {pathToFileURL} from 'node:url';
const pw=await import(process.env.PLAYWRIGHT_MODULE?pathToFileURL(process.env.PLAYWRIGHT_MODULE).href:'playwright');
const {chromium}=pw.default||pw;
const code='A'.repeat(43), path='/app/telegram-return.html';
const hits=[];
const server=http.createServer(async(req,res)=>{
  hits.push(req.url);
  if(req.url==='/callback'){res.writeHead(303,{Location:path+'#code='+code});return res.end();}
  const name=new URL(req.url,'http://localhost').pathname.split('/').pop();
  if(!['telegram-return.html','telegram-return.js'].includes(name)){res.writeHead(404);return res.end();}
  try{const data=await fs.readFile(new URL('../src/main/resources/static/app/'+name,import.meta.url));res.writeHead(200,{'Content-Type':name.endsWith('.js')?'text/javascript':'text/html','Content-Security-Policy':"default-src 'self'; script-src 'self'; style-src 'unsafe-inline'",'Referrer-Policy':'no-referrer','Cache-Control':'no-store'});res.end(data);}catch{res.writeHead(404);res.end();}
});
await new Promise(r=>server.listen(0,'127.0.0.1',r));
const origin='http://127.0.0.1:'+server.address().port;
const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',headless:true,args:['--no-sandbox']});
try{
 const context=await browser.newContext({viewport:{width:360,height:800},isMobile:true,hasTouch:true});
 const page=await context.newPage();let response=await page.goto(origin+'/callback');assert.equal(response.status(),200,'OAuth redirect must land on a same-origin page');
 const primary=page.locator('#return-app'),alternate=page.locator('#return-alternate');
 assert.equal(await primary.isVisible(),true);assert.equal(await alternate.isVisible(),true);
 assert.equal(await primary.getAttribute('href'),'intent://telegram?code='+code+'#Intent;scheme=choylashamiz;package=uz.choylashamiz.app;end');
 assert.equal(await alternate.getAttribute('href'),'choylashamiz://telegram?code='+code);
 assert.equal(page.url(),origin+path,'remove transient code from address bar');
 assert.ok(hits.every(x=>!x.includes(code)),'code must never reach server URLs');
 assert.equal(await page.evaluate(()=>localStorage.length+sessionStorage.length),0);
 console.log('PASS: HTTPS return, visible package-targeted and scheme links, no auto-navigation or storage.');
 for(const hash of ['', '?unexpected=1#code='+code, '#code='+code+'&next=attacker','#code='+'B'.repeat(43),'#code=%3Cscript%3E']){
   await page.goto('about:blank');await page.goto(origin+path+hash);assert.equal(await primary.isVisible(),false);assert.equal(await alternate.isVisible(),false);assert.equal(await primary.getAttribute('href'),null);
 }
 console.log('PASS: missing, duplicate/extra, noncanonical and injected codes fail closed.');
}finally{await browser.close();server.close();}
