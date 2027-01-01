import assert from 'node:assert/strict';

export async function mobileBoard({repro,task,delay}){
  const pixel=async page=>{
    await page.evaluate(()=>setTheme('pixel'));
    await page.locator('#app-shell.compact-pixel-board').waitFor();
  };
  await repro('K01 five columns, full search, scroll and move',async f=>{
    const p=f.page;
    await pixel(p);
    const columns=Array.from({length:5},(_,c)=>({
      id:'c'+c,title:'Ustun '+c,order:c,isDone:false,
      tasks:Array.from({length:100},(_,i)=>{
        const n=c*100+i;
        return {...task('k'+n,'Vazifa '+n),columnId:'c'+c,directions:[],labels:[],lexoRank:String(i+1).padStart(10,'0')};
      })
    }));
    f.routes.unshift({match:(path,m)=>m==='GET'&&path==='/api/workspaces/w1/columns',run:({ok})=>ok(columns)});
    await p.evaluate(()=>refreshCurrentBoard());
    await p.locator('.card[data-id=k0]').waitFor();
    await delay(300);
    const client=await f.context.newCDPSession(p);
    const sample=async()=>{
      await client.send('HeapProfiler.collectGarbage');
      const {jsEventListeners}=await client.send('Memory.getDOMCounters');
      const counts=await p.evaluate(()=>({cards:document.querySelectorAll('#board-container .card').length,dom:document.querySelectorAll('*').length}));
      console.log('K01',counts,jsEventListeners);
      assert.ok(counts.dom<2500 && jsEventListeners<1300);
    };
    await sample();
    const list=p.locator('.list[data-col=c0]');
    await list.evaluate(el=>el.scrollTop=el.scrollHeight);
    await list.locator('[data-id=k99]').waitFor();
    await sample();
    await list.locator('[data-id=k99]').tap();
    await p.locator('#bottom-sheet.active').waitFor();
    await p.evaluate(()=>window.Mobile.back());
    await p.waitForFunction(()=>!document.querySelector('#bottom-sheet.active'));
    assert.ok(await list.evaluate(el=>el.scrollTop>1000));
    await p.evaluate(()=>{document.querySelector('#search-input').value='Vazifa 499';applyFilters()});
    assert.equal(await p.locator('#board-container .card:visible').count(),1);
    await p.locator('[data-id=k499]').waitFor();
    await p.evaluate(()=>{document.querySelector('#search-input').value='';applyFilters()});
    await p.locator('.card[data-id=k0]').waitFor();
    assert.equal(await p.evaluate(()=>tasksData.length),500);
    await p.setViewportSize({width:915,height:600});
    const source=p.locator('.card[data-id=k0]');
    const dest=p.locator('.card[data-id=k101]');
    await p.waitForFunction(()=>!!window.Sortable?.get(document.querySelector('.list[data-col=c1]')));
    const moves=[];
    f.routes.unshift({match:(path,m)=>m==='PATCH'&&path==='/api/workspaces/w1/tasks/k0/reorder',
      run:({route,ok})=>{
        const body=route.request().postDataJSON();
        moves.push(body);
        return ok({...columns[0].tasks[0],columnId:body.columnId,lexoRank:'00000000015'});
      }});
    await dest.scrollIntoViewIfNeeded();
    const [a,b]=await Promise.all([source.boundingBox(),dest.boundingBox()]);
    await p.mouse.move(a.x+a.width/2,a.y+15);
    await p.mouse.down();
    await p.mouse.move(a.x+a.width/2+10,a.y+15);
    await delay(180);
    await p.mouse.move(b.x+b.width/2,b.y+12,{steps:14});
    await delay(180);
    // A held card must not freeze rendering when the destination scrolls past its buffer.
    const other=p.locator('.list[data-col=c1]');
    await other.evaluate(el=>el.scrollTop=el.scrollHeight);
    await other.locator('[data-id=k199]').waitFor({timeout:2000});
    await p.waitForFunction(()=>document.querySelector('.list[data-col=c1] [data-id=k199]')?.getBoundingClientRect().top<innerHeight,null,{timeout:2000});
    assert.equal(await p.evaluate(()=>window.Sortable.dragged?.dataset.id),'k0');
    await other.evaluate(el=>el.scrollTop=0);
    await delay(150);
    await p.mouse.move(b.x+b.width/2,b.y+20,{steps:3});
    await p.mouse.up();
    await p.waitForFunction(()=>tasksData.find(t=>t.id==='k0').columnId==='c1',null,{timeout:3000});
    assert.equal(moves.length,1);
    assert.equal(moves[0].columnId,'c1');
    assert.equal(await p.locator('.list[data-col=c1] .card[data-id=k0]').count(),1);
  });
  await repro('U01 isolated workspace and visible filters',async f=>{
    const p=f.page;
    await pixel(p);
    await p.fill('#search-input','Birinchi');
    await p.locator('.filter-more').tap();
    await p.tap('#main-filters [data-filter=mine]');
    await p.selectOption('#filter-direction','dir1');
    await p.selectOption('#filter-label','label1');
    await p.selectOption('#board-sprint-select','sprint1');
    await p.tap('.pixel-filter-actions [data-pixel-close]');
    await p.locator('.pixel-column-rail [data-column=w1-done]').tap();
    await p.waitForFunction(()=>document.querySelector('.pixel-column-rail [aria-current]')?.dataset.column==='w1-done');
    const active=await p.locator('.board-active-filters').allTextContents();
    await p.selectOption('#ws','w2');
    await p.locator('.list[data-col=w2-todo]').waitFor();
    const state=await p.evaluate(()=>[currentFilter,searchQuery,selectedDirectionFilter,selectedLabelFilter,selectedSprintFilter,
      document.querySelector('#search-input').value,document.querySelector('.pixel-column-rail [aria-current]')?.dataset.column]);
    assert.deepEqual(state,['all','','','','','','w2-todo']);
    for(const label of ['Menga','Backend','Test','Sprint'])assert.ok(active.join().includes(label),label);
    await p.getByText('Bu doskada hali vazifa yo‘q',{exact:true}).waitFor();
    await p.fill('#search-input','Yo‘q');
    await p.getByText('Qidiruv yoki filtrga mos vazifa yo‘q',{exact:true}).waitFor();
    await p.selectOption('#ws','w1');
    await p.locator('.card[data-id=one]').waitFor();
  });
  await repro('U02 U03 Pixel targets, text, rotation and IME',async f=>{
    const p=f.page;
    await pixel(p);
    const problems=[];
    await p.waitForFunction(()=>Number(getComputedStyle(document.getElementById('toast')).opacity)<0.01);
    const inspect=async tag=>{
      await delay(170);
      const issues=await p.evaluate(()=>{
        const issues=[];
        for(const selector of ['#ws','#main-header [data-action=new-task]','.tab-btn','.filter-more','#search-input',
           '.pixel-column-rail button','#pixel-jump','.col-header-left','.ec-col-menu','.col-btn','.composer-input','.pixel-quick-submit']){
          const el=document.querySelector(selector);
          if(!el || !el.getClientRects().length)continue;
          const {width,height}=el.getBoundingClientRect();
          if(width<47.9||height<47.9)issues.push(selector+' '+Math.round(width)+'×'+Math.round(height));
        }
        for(const el of document.querySelectorAll('.bottom-tab-bar .tab-btn span:not(.badge-pill), .filter-more,.pixel-quick-submit')){
          if(!el.getClientRects().length)continue;
          if(el.scrollWidth>el.clientWidth+1 || el.scrollHeight>el.clientHeight+1)
            issues.push(['clipped',el.innerText.trim(),el.scrollWidth,el.clientWidth,el.scrollHeight,el.clientHeight]);
        }
        if(document.documentElement.scrollWidth>innerWidth+1)issues.push('overflow');
        const hit=el=>{
          const r=el.getBoundingClientRect();
          return el.contains(document.elementFromPoint(r.x+r.width/2,r.y+r.height/2));
        };
        if(!hit(document.querySelector('.card-title')))issues.push('card');
        if(document.querySelector('#search-input').clientWidth<70)issues.push('search too narrow');
        return issues;
      });
      if(issues.length)problems.push([tag,issues]);
      if(process.env.UX_SHOTS)await p.screenshot({path:process.env.UX_SHOTS+'/'+tag+'.png',scale:'css'});
    };
    for(const [width,height] of [[393,851],[430,932],[360,740],[740,360],[568,320],[851,393],[932,430],[320,568]]){
      await p.setViewportSize({width,height});
      await inspect(String(width));
    }
    const input=p.locator('.composer-input').first();
    await input.fill('Qoralama');
    await p.setViewportSize({width:320,height:304});
    await delay(400);
    if(process.env.UX_SHOTS)await p.screenshot({path:process.env.UX_SHOTS+'/ime.png',scale:'css'});
    if(!await input.evaluate(el=>{const b=el.getBoundingClientRect();return document.elementFromPoint(b.x+20,b.y+b.height/2)===el;}))problems.push('IME');
    await p.setViewportSize({width:320,height:568});
    await input.blur();
    await p.evaluate(()=>{
      const nodes=[...document.querySelectorAll('#main-header *, #tab-board *, .bottom-tab-bar *')];
      const sizes=nodes.map(node=>parseFloat(getComputedStyle(node).fontSize));
      nodes.forEach((node,i)=>{if(sizes[i])node.style.setProperty('font-size',sizes[i]*2+'px','important')});
    });
    await p.evaluate(()=>document.querySelector('#tab-board').scrollTop=0);
    await inspect('double');
    assert.equal(await input.inputValue(),'Qoralama');
    console.log('U02/U03',JSON.stringify(problems));
    assert.deepEqual(problems,[]);
  });
  await repro('N03 long attachment preserves visible extension and original confirmation',async f=>{
    const p=f.page;
    await p.setViewportSize({width:320,height:568});
    await pixel(p);
    const fileName='Ajoyib_ish_hisoboti_'.repeat(10)+'yakuniy.xlsx';
    f.routes.unshift({match:path=>path==='/api/tasks/one/attachments',run:({ok})=>ok([{id:'f1',fileName}])});
    await p.tap('.card[data-id=one]');
    await p.tap('[data-subtab=attachments]');
    const label=p.locator('#attachments-list .f-name');
    await label.scrollIntoViewIfNeeded();
    await p.waitForFunction(()=>Number(getComputedStyle(document.getElementById('toast')).opacity)<0.01);
    assert.equal(await label.textContent(),fileName);
    const visible=await label.evaluate(el=>{
      const node=el.lastChild;
      const range=document.createRange();
      range.setStart(node,node.textContent.length-5);
      range.setEnd(node,node.textContent.length);
      const r=range.getBoundingClientRect(),box=el.parentElement.getBoundingClientRect();
      return range.getClientRects().length===1 && r.width>0 && r.x>=box.x-1 && r.right<=box.right+1 && r.bottom<=box.bottom+1;
    });
    if(process.env.UX_SHOTS)await p.screenshot({path:process.env.UX_SHOTS+'/file.png',scale:'css'});
    assert.ok(visible,'file extension clipped');
    await p.tap('#attachments-list .del-btn');
    assert.ok((await p.locator('#attachment-confirm').textContent()).includes(fileName));
    await p.tap('#attachment-confirm [value=cancel]');
    assert.equal(f.calls.some(c=>c.method==='DELETE'),false);
  });
}
