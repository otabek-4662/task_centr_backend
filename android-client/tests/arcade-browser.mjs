// Smoke the web catalog against exactly the files allowed for one game. No external network.
import {readFileSync as read} from 'node:fs';
import {chromium} from 'playwright';
import {strict as assert} from 'node:assert';
import {arcadeIndex} from '../scripts/arcade-index.mjs';

const index=JSON.parse(arcadeIndex());
const java=read('android/app/src/main/java/uz/choylashamiz/app/net/ArcadeActivity.java','utf8');
const csp=[...java.match(/String POLICY=([\s\S]+?)";\n/)[1].concat('"').matchAll(/"([^"]*)"/g)].map(m=>m[1]).join('');
assert.ok(csp.includes("frame-src 'none'"));
assert.doesNotMatch(java,/addJavascriptInterface|BridgeActivity extends|evaluateJavascript|setWebViewClient\(new Bridge/);
assert.match(java,/setBlockNetworkLoads\(true\)/);
assert.match(java,/view\.destroy\(\)/);
const browser=await chromium.launch({executablePath:process.env.CHROME,args:['--mute-audio','--enable-unsafe-swiftshader']});
const types={js:'application/javascript',mjs:'application/javascript',css:'text/css',html:'text/html',wasm:'application/wasm',json:'application/json',jpg:'image/jpeg',png:'image/png',ogg:'audio/ogg'};
try{
  for(const game of index.games){
    if(process.env.GAME_IDS && !process.env.GAME_IDS.split(',').includes(game.id))continue;
    if(!process.env.ALL_GAMES && ['island','tidewater'].includes(game.id))continue;
    const origin='https://'+game.id+'.arcade.invalid';
    const page=await browser.newPage({viewport:{width:360,height:672},isMobile:true,hasTouch:true,serviceWorkers:'block'});
    const issues=[];
    page.on('pageerror',e=>issues.push(e.message));
    page.on('console',m=>{if(m.text().includes('Content Security Policy'))issues.push(m.text().slice(0,135))});
    const classic=game.entry==='games.js';
    const entry=classic?'start.html':game.entry;
    await page.route('**/*',route=>{
      const url=new URL(route.request().url()),path=url.pathname.slice(1);
      if(url.origin!==origin || !(game.assets.includes(path)||classic && ['style.css','start.html'].includes(path))){
        issues.push('Denied '+path);
        return route.abort();
      }
      const file=path==='start.html'?'android/app/src/main/res/raw/arcade_shell.html':'../src/main/resources/static/app/'+path;
      return route.fulfill({body:read(file),contentType:types[path.split('.').at(-1)]||'application/octet-stream',
        headers:{'Content-Security-Policy':classic?csp.replace("'wasm-unsafe-eval'","'unsafe-inline'"):csp}});
    });
    try{
      await page.goto(origin+'/'+entry+(game.id==='island'?'?quality=low&fps=30':''),{timeout:15000,waitUntil:'domcontentloaded'});
      await page.waitForTimeout(['island','tidewater'].includes(game.id)?2600:180);
      if(['island','tidewater'].includes(game.id))console.log('3D',game.id,await page.evaluate(()=>document.body.innerText.slice(0,145)));
      if(game.id==='tidewater' && (await page.locator('body').innerText()).includes('No WebGPU adapter')){
        console.log('SKIP tidewater: WebGPU adapter unavailable');
        continue;
      }
      assert.ok(await page.evaluate(()=>!window.Capacitor && !window.Mobile && !window.androidBridge && document.body.childElementCount>0));
      if(classic){
        assert.ok(await page.locator('#game-viewport').evaluate(el=>el.childElementCount>0));
        const ctrl=page.locator('#game-controls .dpad-right');
        if(await ctrl.isVisible())await ctrl.tap({timeout:1500});
        await page.locator('.game-stage-header [data-action=restart-game]').tap({timeout:1500});
      }
      if(game.id==='pong')await page.tap('#restartBtn',{timeout:2000});
      if(process.env.SHOTS && ['snake','g2048','pong','tictactoe'].includes(game.id))
        await page.screenshot({path:process.env.SHOTS+'/'+game.id+'.png',scale:'css'});
      assert.deepEqual(issues,[]);
      console.log('PASS',game.id);
    }catch(e){
      console.log('FAIL',game.id,e.message.slice(0,110),issues.slice(0,3));process.exitCode=1;
    }finally{await page.close()}
  }
}finally{await browser.close()}
