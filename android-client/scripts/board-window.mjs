import {readFileSync} from 'node:fs';

export function adaptBoardWindow(source,replace){
  const swap=(key,value)=>{source=replace(source,key,value);};
  const code=readFileSync(new URL('../src/board-window.js',import.meta.url),'utf8');
  for(let i=0;i<3;i++) swap('window.Sortable?.get(list)?.destroy()', 'releaseBoardList(list)');
  swap('window.Sortable?.get(oldList)?.destroy()', 'releaseBoardList(oldList)');
  swap('const BOARD_PAGE_SIZE=100;', code+'\nconst BOARD_PAGE_SIZE=100;');
  swap('const matching=bounded?colTasks.filter(boardTaskMatches):colTasks;',
    'const windowed=colTasks.length>boardWindowLimit;\n    const matching=windowed?colTasks.filter(boardTaskMatches):colTasks;');
  swap(/const pageTasks=bounded\?matching.slice[\s\S]*?desiredCards.push\(card\);\s*\}/,
    `const pageTasks=bounded?matching.slice(page*BOARD_PAGE_SIZE,(page+1)*BOARD_PAGE_SIZE):matching;
    desiredCards.push(...boardWindowCards(listEl,pageTasks,taskIndex,cache,oldCards,page));`);
  swap("listEl.dataset.paged=String(bounded);","listEl.dataset.paged=String(bounded);listEl.dataset.windowed=String(windowed);");
  swap("bounded?'Filtrga mos vazifa yo‘q'", "boardHasFilter()?'Filtrga mos vazifa yo‘q'");
  swap('if(n>BOARD_PAGE_SIZE)', 'if(n>boardWindowLimit)');
  swap('String(bounded?matching.length:', 'String(windowed?matching.length:');
  for(let i=0;i<2;i++)swap("list.dataset.paged==='true'?countBadge.dataset.matchedCount", "list.dataset.windowed==='true'?countBadge.dataset.matchedCount");
  swap("countBadge.setAttribute('aria-label',count+", "countBadge.setAttribute('aria-label',countBadge.dataset.visibleCount+");
  swap('cards[idx-1].dataset.id)?.lexoRank:null;', 'cards[idx-1].dataset.id)?.lexoRank:outsideBoardRank(ev.to,-1,taskId);');
  swap('cards[idx+1].dataset.id)?.lexoRank:null;', 'cards[idx+1].dataset.id)?.lexoRank:outsideBoardRank(ev.to,1,taskId);');
  swap('draggingWorkspace=null;', 'draggingWorkspace=null;\n        for(const list of [ev.from,ev.to])boardWindows.get(list)?.schedule();');
  return source;
}
