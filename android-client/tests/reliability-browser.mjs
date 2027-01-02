import assert from 'node:assert/strict';

export async function reliability({scenario,origin,enter,boardReady,back}) {
  const run=(name,check,width=360,height=740)=>scenario(name,width,height,async(p,api)=>{
    await p.addInitScript(()=>localStorage.tc_theme='pixel');
    await p.goto(origin+'/#login');
    await enter(p,'sinov');
    await boardReady(p);
    await check(p,api,selector=>p.locator(selector).first().tap());
  });
  const hidden=(p,value)=>p.evaluate(value=>{
    Object.defineProperty(document,'hidden',{configurable:true,value});
    document.dispatchEvent(new Event('visibilitychange'));
  },value);
  for(const [logout,status] of [[false,429],[true,429],[false,503]])await run('N02-'+(logout?'logout':status===503?'overload':'resume'),async(p,api)=>{
    const attempts=[];
    let answer;
    const blocked=new Promise(done=>answer=done);
    await p.route('**/api/auth/refresh',async r=>{
      attempts.push(Date.now());
      if(attempts.length!==1)return r.fallback();
      await blocked;
      await r.fulfill({status,headers:{'x-qa-expected':'1','retry-after':'1'},json:{}});
    });
    await p.route('**/api/workspaces/w1/columns',r=>r.fulfill({
      status:401,headers:{'x-qa-expected':'1'},json:{}
    }),{times:1});
    const request=p.waitForRequest('**/api/auth/refresh');
    await p.locator('#btn-refresh').evaluate(b=>b.click());
    await request;
    await hidden(p,true);
    const start=Date.now();
    answer();
    await p.locator('#session-retry').waitFor();
    await hidden(p,false);
    await p.locator('#session-retry button').tap();
    if(logout){
      await p.evaluate(()=>window.logout());
      await p.locator('#login-username').waitFor();
      await p.waitForTimeout(1300);
      assert.equal(attempts.length,1);
    }else{
      await p.locator('#session-retry').waitFor({state:'detached',timeout:3500});
      await boardReady(p);
      assert.equal(attempts.length,2);
      assert.ok(attempts[1]-start>=990);
    }
  });

  await run('D04-lost', async (p,api,tap)=>{
    const ids=[];
    let writes=0;
    await p.route('**/api/workspaces/w1/tasks',async r=>{
      const body=r.request().postDataJSON();
      ids.push(body.operationId);
      if(!body.operationId||ids.indexOf(body.operationId)===ids.length-1)writes++;
      if(ids.length===1)return r.abort();
      await r.fallback();
    });
    const input=p.locator('.composer-input').first();
    await input.fill('Taqdimot');
    await tap('.pixel-quick-submit');
    await p.locator('.col-footer .write-state[data-state=waiting]').waitFor();
    await p.reload();
    await boardReady(p);
    assert.equal(await input.inputValue(),'Taqdimot');
    await tap('.pixel-quick-submit');
    await p.locator('.card:has-text("Taqdimot")').waitFor();
    assert.equal(writes,1);
    assert.match(ids[0],/^[a-f0-9-]{36}$/);
    assert.equal(ids[0],ids[1]);
    await input.fill('Taqdimot');
    await tap('.pixel-quick-submit');
    await p.waitForFunction(()=>!document.querySelector('.composer-input').disabled);
    assert.notEqual(ids[2],ids[0]);
    assert.equal(writes,2);
  });

  await run('D05-comment',async(p,api,tap)=>{
    const requests=[];
    let release;
    const gate=new Promise(done=>release=done);
    await p.route('**/api/tasks/first/comments',async r=>{
      requests.push(r.request().postDataJSON());
      await gate;
      if (requests.length===1)return r.fulfill({status:503,headers:{'x-qa-expected':'1'},json:{message:'503'}});
      return r.fulfill({json:{data:{id:'posted'}}});
    });
    const open=async()=>{
      await tap('.card:has-text("Haftalik")');
      await tap('[data-subtab=comments]');
      await p.locator('#comments-list .hint').waitFor();
    };
    await open();
    await p.fill('#comment-input','Bitta izoh');
    const button='[data-action=add-comment]';
    const first=p.waitForRequest('**/api/tasks/first/comments');
    await tap(button);
    await first;
    assert.ok(await p.isDisabled(button));
    await p.locator(button).evaluate(button=>{
      for(let i=0;i<10;i++)button.click();
      document.getElementById('comment-input').dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',bubbles:true}));
    });
    release();
    await p.waitForFunction(()=>!document.getElementById('comment-input').disabled);
    assert.equal(requests.length,1);
    await p.locator('#subtab-comments .write-state[data-state=waiting]').waitFor();
    assert.equal(await p.inputValue('#comment-input'),'Bitta izoh');
    await p.reload();
    await boardReady(p);
    await open();
    assert.equal(await p.inputValue('#comment-input'),'Bitta izoh');
    await tap(button);
    await p.waitForFunction(()=>!document.getElementById('comment-input').value);
    assert.equal(requests.length,2);
    assert.ok(requests[0].operationId);
    assert.deepEqual(requests[0],requests[1]);
  });
  await run('D05-small-error',async(p,api,tap)=>{
    await tap('.card');
    await tap('[data-subtab=comments]');
    await p.route('**/api/tasks/first/comments',r=>r.fulfill({
      status:403,headers:{'x-qa-expected':'1'},json:{message:'Ruxsat yo‘q'}
    }));
    await p.fill('#comment-input','Izoh');
    await tap('[data-action=add-comment]');
    const error=p.locator('#subtab-comments .write-state[data-state=error]');
    await error.waitFor();
    assert.ok(await error.evaluate(el=>el.getBoundingClientRect().bottom<=innerHeight));
    assert.equal(await p.inputValue('#comment-input'),'Izoh');
  },320,568);
  await run('D04-legacy-server',async(p,api,tap)=>{
    await p.route('**/api/me',r=>r.fulfill({json:{data:{id:'u1',name:'sinov',role:'USER'}}}));
    await p.reload();await boardReady(p);
    let posts=0;
    await p.route('**/api/workspaces/w1/tasks',r=>{posts++;return r.abort()});
    await p.locator('.composer-input').first().fill('Avval tekshirish');
    await tap('.pixel-quick-submit');
    await p.locator('.col-footer .write-state[data-state=waiting]').waitFor();
    await tap('.pixel-quick-submit');
    await p.locator('.col-footer .write-state[data-state=error]').waitFor();
    assert.equal(posts,1);
  });
  const timer={taskId:'first',taskTitle:'Reja',elapsedSeconds:7,targetMinutes:25};
  const active='**/api/timers/active';
  async function start(p,tap) {
    await p.route('**/api/timers/start',r=>r.fulfill({json:{data:timer}}));
    await tap('.card:has-text("Haftalik")');
    await tap('#btn-focus-timer');
    await p.waitForFunction(()=>!!activeFocusTimer);
    await back(p);
  }
  await run('F01-order',async(p,api,tap)=>{
    const stale=async(data)=>{
      let release;
      const gate=new Promise(resolve=>release=resolve);
      await p.route(active,async r=>{await gate;await r.fulfill({json:{data}})},{times:1});
      const started=p.waitForRequest(active);
      const read=p.evaluate(()=>loadActiveFocusTimer());
      await started;
      return async()=>{release();await read};
    };
    const finish=await stale(null);
    await start(p,tap);
    await finish();
    assert.ok(await p.isVisible('#active-timer-banner'));
    const stopped=await stale(timer);
    await p.route('**/api/timers/stop',r=>r.fulfill({json:{data:{loggedHoursAdded:0}}}));
    await tap('[data-action=stop-focus-timer]');
    await p.waitForFunction(()=>!activeFocusTimer);
    await stopped();
    assert.equal(await p.isVisible('#active-timer-banner'),false);
  });
  await run('F01-503',async(p,api,tap)=>{
    await start(p,tap);
    await hidden(p,true);
    const clock=p.locator('#active-timer-clock');
    const before=await clock.innerText();
    let reads=0;
    await p.route(active,r=>++reads===1?r.fulfill({
      status:503,headers:{'x-qa-expected':'1'},json:{message:'Vaqtinchalik'}
    }):r.fulfill({json:{data:{...timer,elapsedSeconds:45}}}));
    await hidden(p,false);
    await p.waitForTimeout(1400);
    assert.notEqual((await clock.innerText()).split('/')[0],before.split('/')[0]);
    assert.match(await clock.innerText(),/Taxminiy/);
    await clock.filter({hasText:'00:45'}).waitFor({timeout:5500});
    assert.doesNotMatch(await clock.innerText(),/Taxminiy/);
    assert.equal(reads,2);
  });
  const reconnect=p=>p.evaluate(()=>{
    dispatchEvent(new Event('offline'));
    dispatchEvent(new Event('online'));
  });
  await run('R01-reconnect',async(p,api)=>{
    const input=p.locator('.composer-input').first();
    await input.fill('Qoralama');
    for(let i=0;i<10;i++){
      const from=api.calls.length;
      await reconnect(p);
      await boardReady(p);
      await p.waitForTimeout(370);
      const calls=api.calls.slice(from);
      for(const name of ['columns','labels','members','directions','sprints'])
        assert.equal(calls.filter(c=>c==='GET /api/workspaces/w1/'+name).length,1,name);
      assert.equal(await input.inputValue(),'Qoralama');
    }
  });
  await run('R01-event',async(p,api)=>{
    let release;
    const blocked=new Promise(ok=>release=ok);
    const path='**/api/workspaces/w1/columns';
    await p.route(path,async r=>{
      await blocked;
      await r.fulfill({json:{data:[{id:'w1-todo',title:'Rejada',tasks:[]}]}});
    });
    const started=p.waitForRequest(path);
    await reconnect(p);
    await started;
    await boardReady(p);
    const task={id:'live',columnId:'w1-todo',title:'Yangi hodisa'};
    await api.publish('/topic/workspace/w1',{type:'TASK_CREATED',workspaceId:'w1',data:task});
    await p.locator('.card:has-text("Yangi hodisa")').waitFor();
    release();
    await p.waitForFunction(()=>!activeBoardRead);
    await p.waitForTimeout(300);
    assert.equal(await p.locator('.card:has-text("Yangi hodisa")').count(),1);
  });
}
