// The shared pager owns 100-item pages. Only mount the viewport plus a small buffer
// within each page. Keep IDs, sort order, filters and ranks in the data model.
const boardWindows = new WeakMap();
const boardOverscan = 4;
const boardWindowLimit = 16;
function releaseBoardList(list) {
  const state=boardWindows.get(list);
  if(state) {
    cancelAnimationFrame(state.frame);
    state.observer?.disconnect();
    list.removeEventListener('scroll',state.schedule);
    boardWindows.delete(list);
  }
  window.Sortable?.get(list)?.destroy();
}

function windowSpacer() {
  const el=document.createElement('div');
  el.setAttribute('aria-hidden','true');
  el.style.pointerEvents='none';
  return el;
}

function boardWindowCards(list,items,taskIndex,cache,oldCards,page) {
  let state=boardWindows.get(list);
  if(!state) {
    state={list,top:windowSpacer(),bottom:windowSpacer(),sizes:new Map(),start:0,end:0};
    boardWindows.set(list,state);
    const schedule=()=>{
      if(state.frame) return;
      state.frame=requestAnimationFrame(()=>{
        state.frame=0;
        if(!list.isConnected || !state.active || (draggingWorkspace && !window.Sortable?.dragged) || !list.clientHeight)return;
        updateBoardWindow(state);
      });
    };
    state.schedule=schedule;
    list.addEventListener('scroll',schedule,{passive:true});
    if(window.ResizeObserver) {
      state.observer=new ResizeObserver(schedule);
      state.observer.observe(list);
    }
  }
  const scope=JSON.stringify([boardFilterPageScope,page,sortPrefs[list.dataset.col]]);
  if(state.scope!==scope) {
    list.scrollTop=0;
    state.start=0;
    state.scope=scope;
  }
  state.items=items;
  state.taskIndex=taskIndex;
  state.cache=cache;
  state.active=items.length>boardWindowLimit;
  state.start=state.active ? Math.min(state.start,items.length-1) : 0;
  state.end=state.active ? Math.min(items.length,state.start+boardWindowLimit) : items.length;
  state.sizes=new Map(items.map(t=>[t.id,state.sizes.get(t.id)||112]));
  list.style.overflowAnchor=state.active?'none':'';
  if(state.active) state.schedule();
  return mountBoardRange(state,oldCards);
}

function mountBoardRange(state,oldCards,draggedId) {
  const {items,taskIndex,cache,top,bottom,start,end,sizes}=state;
  const cards=[];
  let before=0,after=0;
  for(let i=0;i<items.length;i++){
    const task=items[i];
    if(i<start){before+=sizes.get(task.id);continue;}
    if(i>=end){after+=sizes.get(task.id);continue;}
    if(String(task.id)===draggedId)continue;
    const key=boardCardSignature(task,taskIndex);
    let card=oldCards.get(String(task.id));
    if(!card || cache.cards.get(card)!==key){
      card=createCard(task,taskIndex);
      cache.cards.set(card,key);
    }
    cards.push(card);
  }
  top.style.height=before+'px';
  bottom.style.height=after+'px';
  if(before)cards.unshift(top);
  if(after)cards.push(bottom);
  return cards;
}

function updateBoardWindow(state) {
  const {items,list,sizes,start,end}=state;
  const draggedId=window.Sortable?.dragged?.dataset.id;
  const mounted=new Map();
  let resized=false;
  const atBottom=list.scrollTop+list.clientHeight>=list.scrollHeight-1;
  for(const card of list.querySelectorAll('.card[data-id]')){
    const id=card.dataset.id;
    if(id===draggedId)continue;
    mounted.set(id,card);
    const height=card.offsetHeight+parseFloat(getComputedStyle(card).marginBottom);
    if(height>0 && sizes.has(id) && sizes.get(id)!==height){
      sizes.set(id,height);
      resized=true;
    }
  }
  let first=0,last=0,offset=0;
  const y=list.scrollTop,limit=y+list.clientHeight;
  while(last<items.length && offset<limit){
    offset+=sizes.get(items[last++].id);
    if(offset<y)first=last;
  }
  const from=Math.max(0,first-boardOverscan);
  const to=Math.min(items.length,last+boardOverscan);
  if(!resized && from===start && to===end)return;
  state.start=from;
  state.end=to;
  const cards=mountBoardRange(state,mounted,draggedId);
  // Preserve Sortable's live item, fallback image and hidden clone. Anchor them
  // to their surviving neighbour when the window slides under a held pointer.
  if(draggedId){
    for(const node of [...list.children].reverse()){
      if(node.dataset.id!==draggedId)continue;
      const next=cards.indexOf(node.nextElementSibling);
      const prev=cards.indexOf(node.previousElementSibling);
      const edge=from>start ? Number(cards[0]===state.top) : cards.length-Number(cards.at(-1)===state.bottom);
      cards.splice(next>=0 ? next : prev>=0 ? prev+1 : edge,0,node);
    }
  }
  const pager=list.querySelector('.board-more');
  if(pager)cards.push(pager);
  reconcileBoardChildren(list,cards);
  if(atBottom && to===items.length)list.scrollTop=list.scrollHeight;
  if(from!==start || to!==end)state.schedule();
}

// Sortable sees mounted siblings only. At either edge use the adjacent model rank.
function outsideBoardRank(list,step,movingId){
  const state=boardWindows.get(list);
  if(!state?.active)return null;
  let index=step<0 ? state.start-1 : state.end;
  if(state.items[index]?.id===movingId)index+=step;
  return state.items[index]?.lexoRank || null;
}
