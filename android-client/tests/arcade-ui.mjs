import assert from 'node:assert/strict';

export async function arcade(page,shot) {
  await page.evaluate(()=>{
    setTheme('pixel');
    Object.defineProperty(navigator,'gpu',{value:undefined,configurable:true});
    const games=[{id:'pong',title:'Stol tennisi',icon:'🎮',tag:'Retro',bytes:15000,missing:15000},
      {id:'tidewater',title:'Tidewater',tag:'3D sayohat',icon:'🎣',desc:'WebGPU',missing:56200000},
      {id:'island',title:'Island',icon:'🏝️',tag:'3D sayohat',bytes:162000000,missing:162000000}];
    const state=window.fixtureArcade={calls:[],metered:true};
    let progress,reject;
    Mobile.arcade={
      async catalog(){return {games,used:15000-games[0].missing}},
      async addListener(_,fn){progress=fn;return {remove(){progress=null}}},
      async download({id,metered,op}){
        state.calls.push([id,metered]);
        if(!metered && state.metered)throw {code:'METERED'};
        progress({op,done:7500,total:15000});
        if(state.hold)return new Promise((_,fail)=>reject=fail);
        games[0].missing=0;
      },
      async cancel(){reject?.({code:'CANCELLED'})},
      async play({id}){state.calls.push(['play',id])},
      async clear(){games[0].missing=15000}
    };
  });
  const toggle=async()=>{
    await page.tap('#mobile-tab-profile');
    await page.tap('#tab-profile [data-tab=settings]');
    await page.tap('[data-section=advanced]');
    await page.locator('#profile-games-menu-toggle').tap({timeout:2200});
  };
  const menu=page.locator('#mobile-tab-games');
  await toggle();
  await page.tap('#mobile-more-button');
  assert.equal(await menu.innerText(),'Tanaffus (O‘yinlar)');
  await menu.tap();
  const item=page.locator('[data-arcade-id=pong]');
  await item.waitFor({timeout:2500});
  assert.equal(await page.locator('#arcade-cancel').isVisible(),false);
  assert.equal(await page.locator('#games-container progress').isVisible(),false);
  await shot('arcade');
  await page.tap('[data-arcade-id=tidewater]');
  await page.getByText(/Tidewater uchun WebGPU kerak/).waitFor();
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth+1),true);
  assert.deepEqual(await page.evaluate(()=>fixtureArcade.calls),[]);
  await page.tap('[data-arcade-id=island]');
  await page.tap('#arcade-decline');
  assert.deepEqual(await page.evaluate(()=>fixtureArcade.calls),[]);
  await item.tap();
  await page.locator('#arcade-accept').waitFor();
  await page.tap('#arcade-decline');
  await page.evaluate(()=>fixtureArcade.hold=true);
  await item.tap();
  await page.tap('#arcade-accept');
  await page.locator('#games-container progress[value="50"]').waitFor();
  await shot('arcade-progress');
  await page.tap('#arcade-cancel');
  await page.getByText(/Yuklash bekor qilindi/).waitFor();
  await page.evaluate(()=>{fixtureArcade.hold=false;fixtureArcade.metered=false});
  await item.tap();
  await page.getByRole('button',{name:/O‘ynash.*Stol tennisi/}).waitFor();
  await page.context().setOffline(true);
  await item.tap();
  await page.waitForFunction(()=>fixtureArcade.calls.at(-1)[0]==='play');
  assert.deepEqual(await page.evaluate(()=>fixtureArcade.calls),[['pong',false],['pong',false],['pong',true],['pong',false],['play','pong']]);
  await page.context().setOffline(false);
  await page.tap('#arcade-clear');
  await page.tap('#arcade-accept');
  await page.getByText(/Kesh tozalandi/).waitFor();
  await page.evaluate(()=>fixtureArcade.hold=true);
  await item.tap();
  await page.locator('#games-container progress[value="50"]').waitFor();
  await page.evaluate(()=>Mobile.back());
  await page.locator('#tab-board:visible').waitFor();
  await page.tap('#mobile-more-button');
  await menu.tap();
  await item.waitFor();
  assert.equal(await page.locator('#arcade-cancel').isVisible(),false);
  await toggle();
  await page.tap('#mobile-more-button');
  assert.equal(await menu.isVisible(),false);
  assert.equal(await page.evaluate(()=>localStorage.getItem('tc_games_enabled')),'0');
}
