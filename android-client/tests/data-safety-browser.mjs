import assert from 'node:assert/strict';

export async function dataSafety({scenario,origin,enter,boardReady,back}) {
  const run = (name, check) => scenario(name,360,740,async (p, api)=>{
    await p.addInitScript(()=>localStorage.tc_theme='pixel');
    await p.goto(origin+'/#login');
    await enter(p,'sinov');
    await boardReady(p);
    const tap = selector=>p.locator(selector).first().tap();
    await check(p, tap, api);
  });
  const first='.list .card:has-text("Haftalik")';
  const create='#main-header [data-action="new-task"]';
  const save='[data-action="save-task"]';
  const comments='[data-subtab="comments"]';
  await run('D06-delete',async(p,tap)=>{
    let deletes=0;
    await p.route('**/api/tasks/first/attachments',r=>r.fulfill({json:{data:deletes?[]:[{id:'f1',fileName:'Smeta.pdf'}]}}));
    await p.route('**/api/attachments/f1',r=>{
      if(r.request().method()==='DELETE')deletes++;
      return r.fulfill({json:{success:true}});
    });
    await tap(first);
    await tap('[data-subtab="attachments"]');
    await tap('#attachments-list .del-btn');
    assert.equal(deletes,0);
    assert.match(await p.locator('dialog[open]').innerText(),/Smeta\.pdf/);
    assert.equal(await p.evaluate(()=>document.activeElement.value),'cancel');
    const button = p.getByRole('button',{name:'Smeta.pdf faylini o‘chirish',includeHidden:true});
    const size = await button.boundingBox();
    assert.ok(size.width>=48 && size.height>=48);
    await tap('dialog [value=cancel]');
    await tap('#attachments-list .del-btn');
    await back(p);
    await p.locator('dialog[open]').waitFor({state:'detached'});
    assert.equal(deletes,0);
    await tap('#attachments-list .del-btn');
    await tap('dialog [value=delete]');
    await p.locator('#attachments-list .del-btn').waitFor({state:'detached'});
    assert.equal(deletes,1);
  });
  await run('D01-detail',async(p,tap)=>{
    await tap(create);
    await p.fill('#f-title','Ikkinchi');
    await tap(save);
    await tap(first);
    await p.fill('#checklist-input','Qadam A');
    await tap(comments);
    await p.fill('#comment-input','Izoh A');
    await back(p);
    await tap('.list .card:has-text("Ikkinchi")');
    assert.deepEqual(await Promise.all(['#checklist-input','#comment-input'].map(id=>p.inputValue(id))),['','']);
    await p.fill('#checklist-input','Qadam B');
    await back(p);
    await p.reload();
    await boardReady(p);
    await tap(first);
    await p.waitForFunction(()=>document.getElementById('checklist-input').value==='Qadam A');
    await tap(comments);
    await p.waitForFunction(()=>document.getElementById('comment-input').value==='Izoh A');
    for (let i=0;i<20;i++) {
      await back(p);
      await tap('.list .card:has-text("Ikkinchi")');
      await p.waitForFunction(()=>document.getElementById('checklist-input').value==='Qadam B');
      assert.equal(await p.inputValue('#comment-input'),'');
      await back(p);
      await tap(first);
      await tap(comments);
      await p.waitForFunction(()=>document.getElementById('comment-input').value==='Izoh A');
    }
  });
  for (const delay of [0,400,1550,5000]) await run('D02-save-'+delay,async(p,tap,api)=>{
    let release;
    const blocked=new Promise(resolve=>release=resolve);
    await p.route('**/api/workspaces/w1/tasks',async r=>{await blocked;await new Promise(ok=>setTimeout(ok,delay));await r.fallback()});
    await tap(create);
    await p.fill('#f-title','Bir');
    const posted=p.waitForRequest('**/api/workspaces/w1/tasks');
    await tap(save);
    await posted;
    await p.fill('#f-title','Bir va ikki');
    release();
    await p.waitForFunction(()=>!savingTask);
    assert.ok(await p.isVisible('#bottom-sheet.active #f-title'),'save closed newer edit');
    assert.equal(await p.inputValue('#f-title'),'Bir va ikki');
    await tap(save);
    await p.locator('.card:has-text("Bir va ikki")').waitFor();
    assert.equal(api.calls.filter(c=>c==='POST /api/workspaces/w1/tasks').length,1);
    assert.ok(api.calls.some(c=>c.startsWith('PATCH /api/workspaces/w1/tasks/')));
  });
  await run('D03-form',async(p,tap)=>{
    await tap(create);
    await p.fill('#f-title','Yangi reja');
    await p.fill('#f-desc','Maxfiy matn');
    await back(p);
    await tap(create);
    assert.equal(await p.inputValue('#f-title'),'Yangi reja');
    await p.reload();
    await boardReady(p);
    await tap(create);
    assert.equal(await p.inputValue('#f-desc'),'Maxfiy matn');
    await tap(save);
    await p.locator('.card:has-text("Yangi reja")').waitFor();
    await tap(create);
    assert.equal(await p.inputValue('#f-title'),'');
  });

  await run('D03-chat',async(p,tap)=>{
    const open=async()=>{
      await tap('.tab-btn[data-tab=chat]');
      if(!await p.isVisible('#chat-msg-input'))await tap('[data-chat-kind=PUBLIC] .chat-select-user');
    };
    await open();
    await p.fill('#chat-msg-input','Xabar loyihasi');
    await back(p);
    await p.reload();
    await boardReady(p);
    await open();
    await p.waitForFunction(()=>document.getElementById('chat-msg-input').value==='Xabar loyihasi');
    await tap('[data-action=send-chat-msg]');
    await p.locator('.chat-bubble.mine').waitFor();
    await p.reload();
    await boardReady(p);
    await open();
    await p.locator('.chat-bubble.mine').waitFor();
    assert.equal(await p.inputValue('#chat-msg-input'),'');
  });

  await run('D01-scope',async(p,tap)=>{
    await tap(first);
    await p.fill('#checklist-input','Maxfiy band');
    await back(p);
    await p.route('**/api/tasks/first/checklists',r=>r.fulfill({
      status:403,headers:{'x-qa-expected':'1'},json:{message:'Ruxsat yo‘q'}
    }),{times:1});
    await tap(first);
    await p.locator('#checklists-list .hint').waitFor();
    assert.equal(await p.inputValue('#checklist-input'),'');
    await back(p);
    await p.route('**/api/me',r=>r.fulfill({json:{data:{id:'u2',name:'sardor',role:'USER'}}}));
    await p.reload();
    await boardReady(p);
    await tap(first);
    await p.locator('#checklists-list .skeleton').waitFor({state:'detached'});
    assert.equal(await p.inputValue('#checklist-input'),'');
  });
  await run('D01-delayed-comment',async(p,tap)=>{
    let release;
    const gate=new Promise(done=>release=done);
    await p.route('**/api/tasks/first/comments',async r=>{
      await gate;
      await r.fulfill({json:{data:{id:'new'}}});
    });
    await tap(create);
    await p.fill('#f-title','B karta');
    await tap(save);
    await tap(first);
    await tap(comments);
    await p.fill('#comment-input','A izohi');
    const sent=p.waitForRequest('**/api/tasks/first/comments');
    await tap('[data-action=add-comment]');
    assert.equal((await sent).postDataJSON().content,'A izohi');
    await back(p);
    await tap('.card:has-text("B karta")');
    await tap(comments);
    await p.fill('#comment-input','B izohi');
    release();
    await p.waitForFunction(()=>!detailWrites.size);
    assert.equal(await p.inputValue('#comment-input'),'B izohi');
    await back(p);
    await tap(first);
    await tap(comments);
    await p.locator('#comments-list .hint').waitFor();
    assert.equal(await p.inputValue('#comment-input'),'');
  });
  await run('D02-edit-back',async(p,tap)=>{
    let release;
    const gate=new Promise(done=>release=done);
    await p.route('**/api/workspaces/w1/tasks/first',async r=>{await gate;await r.fallback()});
    await tap(first);
    await tap('[data-action=edit-task]');
    await p.fill('#f-title','Birinchi tahrir');
    const sent=p.waitForRequest('**/api/workspaces/w1/tasks/first');
    await tap(save);
    await sent;
    await p.fill('#f-desc','Yangi tahrir');
    await back(p);
    release();
    await p.waitForFunction(()=>!savingTask);
    await p.reload();
    await boardReady(p);
    await tap('.card:has-text("Birinchi tahrir")');
    await tap('[data-action=edit-task]');
    assert.equal(await p.inputValue('#f-desc'),'Yangi tahrir');
    await tap(save);
    await p.waitForFunction(()=>!savingTask);
    await tap('.card:has-text("Birinchi tahrir")');
    assert.equal(await p.innerText('#d-desc'),'Yangi tahrir');
  });
  await run('D03-workspace',async(p,tap)=>{
    await tap(create);
    await p.fill('#f-title','Birinchi jamoa');
    await back(p);
    await p.selectOption('#ws','new-workspace');
    await p.fill('#ws-modal-title','Yangi jamoa');
    await tap('#ws-modal-save');
    await boardReady(p,'w2');
    await tap(create);
    assert.equal(await p.inputValue('#f-title'),'');
    await back(p);
    await p.selectOption('#ws','w1');
    await boardReady(p);
    await tap(create);
    assert.equal(await p.inputValue('#f-title'),'Birinchi jamoa');
  });
  await run('D03-logout',async(p,tap)=>{
    await tap(create);
    await p.fill('#f-title','Yuborilmagan');
    await back(p);
    await tap('#mobile-tab-profile');
    await tap('#tab-profile [data-tab=settings]');
    await tap('[data-action=settings-section][data-section=account]');
    let message;
    p.once('dialog',d=>{message=d.message();return d.accept()});
    await tap('[data-action=logout]');
    await p.locator('#login-username').waitFor();
    assert.match(message,/1 ta qoralama/);
    assert.equal(await p.evaluate(()=>Object.keys(sessionStorage).some(k=>k.startsWith('qa-drafts-'))),false);
    await enter(p,'sinov');
    await boardReady(p);
    await tap(create);
    assert.equal(await p.inputValue('#f-title'),'');
  });

  await run('D03-quick',async(p,tap)=>{
    const quick=p.locator('.composer-input').first();
    await quick.fill('Tezkor qoralama');
    await p.reload();
    await boardReady(p);
    assert.equal(await quick.inputValue(),'Tezkor qoralama');
    await tap('.pixel-quick-submit');
    await p.locator('.card:has-text("Tezkor qoralama")').waitFor();
    await p.reload();
    await boardReady(p);
    assert.equal(await quick.inputValue(),'');
  });
  await run('D02-failed-save',async(p,tap)=>{
    await p.route('**/api/workspaces/w1/tasks',r=>r.fulfill({
      status:503,headers:{'x-qa-expected':'1'},json:{message:'Vaqtinchalik xato'}
    }),{times:1});
    await tap(create);
    await p.fill('#f-title','Saqlanmagan');
    await tap(save);
    await p.waitForFunction(()=>!savingTask);
    await p.reload();
    await boardReady(p);
    await tap(create);
    assert.equal(await p.inputValue('#f-title'),'Saqlanmagan');
  });
}
