// The mobile Pixel layout reuses the shared workspace, filters and Kanban actions.
const compactPixelMedia = matchMedia('(max-width: 480px), (max-width: 960px) and (max-height: 480px)');
let compactPixelBoard;

function installCompactPixelBoard() {
  const tab = document.getElementById('tab-board');
  const board = document.getElementById('board-container');
  const header = document.getElementById('main-header');
  const shell = document.getElementById('app-shell');
  const pageActions = tab.querySelector('.board-page-actions');
  const newTask = pageActions.querySelector('[data-action="new-task"]');
  const newTaskLabel = newTask.querySelector('span');
  const originalTaskLabel = newTaskLabel.textContent;
  const toolbar = document.getElementById('main-filters');
  const more = toolbar.querySelector('.filter-more');
  const extra = document.getElementById('extra-filters');
  const chips = toolbar.querySelector('.filter-chips');
  const jump = document.getElementById('pixel-jump');
  const search = document.getElementById('search-input');

  const nav = document.createElement('nav');
  nav.className = 'pixel-column-nav';
  nav.setAttribute('aria-label', 'Doska ustunlari');
  nav.hidden = true;
  const rail = document.createElement('div');
  rail.className = 'pixel-column-rail';
  nav.append(rail);
  board.before(nav);

  const status = document.createElement('p');
  status.className = 'pixel-board-message';
  status.setAttribute('role', 'status');
  status.hidden = true;
  board.before(status);

  const activeFilters = document.createElement('div');
  activeFilters.className = 'board-active-filters';
  activeFilters.hidden = true;
  activeFilters.setAttribute('aria-label','Faol filtrlar');
  nav.before(activeFilters);
  activeFilters.addEventListener('click',event=>{
    const id=event.target.closest('button')?.dataset.clear;
    if (!id) return;
    if (id==='chip') window.setFilter(chips.querySelector('[data-filter="all"]'));
    else { document.getElementById(id).value=''; window.applyFilters(); }
  });

  const filters = document.createElement('dialog');
  filters.className = 'app-nav-menu pixel-filter-dialog';
  filters.setAttribute('aria-labelledby', 'pixel-filter-title');
  filters.innerHTML = `
    <div class="app-nav-menu-heading">
      <h2 id="pixel-filter-title">Doska filtrlari</h2>
      <button type="button" class="icon-btn" data-pixel-close aria-label="Yopish">×</button>
    </div>
    <div class="pixel-filter-options"></div>
    <div class="pixel-filter-actions">
      <button type="button" class="btn-chip-action" data-pixel-clear>Tozalash</button>
      <button type="button" class="btn-chip-action primary" data-pixel-close>Tayyor</button>
    </div>
  `;
  const options = filters.querySelector('.pixel-filter-options');
  filters.id = 'pixel-filter-dialog';
  toolbar.append(filters);

  const destinations = [
    [pageActions.querySelector('h2'), header.querySelector('.header-left'), 'prepend'],
    [newTask, header.querySelector('.header-right'), 'prepend'],
    [jump, nav, 'append'],
    [chips, options, 'append'],
    [extra, options, 'append'],
    [toolbar.querySelector('[data-action="add-column"]'), options, 'append'],
    [document.getElementById('btn-refresh'), options, 'append'],
    [tab.querySelector('.pixel-actions [data-action="toggle-hero"]'), options, 'append']
  ].map(([element, parent, method]) => {
    const anchor = document.createComment('Pixel board control');
    element.before(anchor);
    return {element, parent, method, anchor};
  });
  compactPixelBoard = {active:false, tab, board, nav, rail, status, activeFilters, more, extra, jump, search, filters, columns:new Map()};

  function syncLayout() {
    const state = compactPixelBoard;
    const active = compactPixelMedia.matches && document.documentElement.dataset.theme === 'pixel'
      && (!shell.dataset.activeTab || shell.dataset.activeTab === 'board');
    if (active) extra.append(document.getElementById('filter-direction'));
    if (active === state.active) return;
    state.active = active;
    if (!active) {
      closeCompactPixelFilters();
      arrangeBoardFilters();
    }
    for (const {element, parent, method, anchor} of destinations) {
      if (active) parent[method](element);
      else anchor.after(element);
    }
    shell.classList.toggle('compact-pixel-board', active);
    newTaskLabel.textContent = active ? 'Vazifa' : originalTaskLabel;
    nav.hidden = !active || !state.columns.size;
    extra.hidden = true;
    more.setAttribute('aria-expanded', 'false');
    more.setAttribute('aria-controls', active ? 'pixel-filter-dialog' : 'extra-filters');
    if (active) more.setAttribute('aria-haspopup', 'dialog');
    else more.removeAttribute('aria-haspopup');
    search.placeholder = active ? 'Vazifa qidirish' : 'Vazifa qidirish (nomi, kodi)...';
    if (!active) {
      status.hidden = shell.dataset.activeTab !== 'board' || !status.textContent;
      more.removeAttribute('data-filter-count');
      more.removeAttribute('aria-label');
      return;
    }
    extra.hidden = false;
    updateCompactPixelBoard();
  }

  more.addEventListener('click', event => {
    if (!compactPixelBoard.active) return;
    event.stopPropagation();
    if (!filters.open) {
      more.setAttribute('aria-expanded', 'true');
      filters.showModal();
    }
  });
  filters.addEventListener('close', () => {
    more.setAttribute('aria-expanded', 'false');
  });
  filters.addEventListener('click', event => {
    if (event.target.closest('[data-pixel-close]')) filters.close();
    if (event.target.closest('[data-pixel-clear]')) {
      search.value = '';
      for (const id of ['board-sprint-select', 'filter-direction', 'filter-label']) {
        document.getElementById(id).value = '';
      }
      window.setFilter(chips.querySelector('[data-filter="all"]'));
    }
    if (event.target.closest('[data-action="add-column"], [data-action="refresh-board"], [data-action="toggle-hero"]')) {
      filters.close();
    }
  });

  rail.addEventListener('click', event => {
    const button = event.target.closest('button[data-column]');
    if (!button) return;
    jump.value = button.dataset.column;
    jump.dispatchEvent(new Event('change'));
  });
  board.addEventListener('scroll', syncCompactPixelColumn, {passive:true});
  board.addEventListener('click', event => {
    const button = event.target.closest('.pixel-quick-submit');
    if (!button || !compactPixelBoard.active) return;
    const column = button.closest('.col');
    const input = column.querySelector('.composer-input');
    if (!input.value.trim()) {
      input.focus();
      return;
    }
    const list = column.querySelector('.list[data-col]');
    if (list) void quickAddTask(input, list.dataset.col);
  });
  // WebView text zoom can change without a viewport resize.
  if (window.ResizeObserver) {
    const title=pageActions.querySelector('h2') || header.querySelector('h2');
    const scale=new ResizeObserver(()=>{
      if (compactPixelBoard.active && title.offsetHeight) {
        shell.classList.toggle('pixel-large-type',title.offsetHeight>40);
      }
    });
    scale.observe(title);
  }
  compactBoard.addEventListener('change', syncLayout);
  compactPixelMedia.addEventListener('change', syncLayout);
  const layout = new MutationObserver(syncLayout);
  layout.observe(document.documentElement, {attributes:true, attributeFilter:['data-theme']});
  layout.observe(shell, {attributes:true, attributeFilter:['data-active-tab']});
  syncLayout();
}

function closeCompactPixelFilters() {
  const filters = compactPixelBoard?.filters;
  if (!filters?.open) return false;
  filters.close();
  return true;
}

function resetCompactPixelBoard() {
  if (!compactPixelBoard) return;
  const {tab, board, nav, rail, status, jump, columns, activeFilters} = compactPixelBoard;
  activeFilters.replaceChildren();
  activeFilters.hidden=true;
  board.scrollLeft = 0;
  rail.scrollLeft = 0;
  tab.scrollTop = 0;
  jump.selectedIndex = 0;
  rail.replaceChildren();
  nav.hidden = true;
  columns.clear();
  status.hidden = true;
}

function resetWorkspaceFilters() {
  closeCompactPixelFilters();
  currentFilter='all';
  searchQuery=selectedSprintFilter=selectedDirectionFilter=selectedLabelFilter='';
  ++archiveLoadVersion;
  boardColumnPages.clear();
  for (const id of ['search-input','board-sprint-select','filter-direction','filter-label']) {
    document.getElementById(id).value='';
  }
  for (const chip of document.querySelectorAll('#main-filters .chip')) {
    const selected=chip.dataset.filter==='all';
    chip.classList.toggle('active',selected);
    chip.setAttribute('aria-pressed',String(selected));
  }
}

function syncActiveFilters(container) {
  const entries=[];
  const selected=document.querySelector('#main-filters .chip.active');
  if (currentFilter!=='all' && selected) entries.push(['chip',selected.textContent]);
  for (const id of ['board-sprint-select','filter-direction','filter-label']) {
    const select=document.getElementById(id);
    if (select.value) entries.push([id,select.selectedOptions[0].textContent]);
  }
  const key=JSON.stringify(entries);
  if (container.dataset.filters===key && container.childElementCount===entries.length)return;
  container.dataset.filters=key;
  container.hidden=!entries.length;
  container.replaceChildren(...entries.map(([id,label])=>{
    const button=document.createElement('button');
    button.type='button';
    button.className='btn-chip-action';
    button.dataset.clear=id;
    button.textContent=label+' ×';
    button.setAttribute('aria-label',label+' filtrini olib tashlash');
    return button;
  }));
}

function updateCompactPixelBoard() {
  if (!compactPixelBoard) return;
  syncActiveFilters(compactPixelBoard.activeFilters);
  const {board, nav, rail, status, more, columns} = compactPixelBoard;
  const filterCount = [currentFilter !== 'all', selectedSprintFilter, selectedDirectionFilter, selectedLabelFilter]
    .filter(Boolean).length;
  more.dataset.filterCount = String(filterCount);
  more.setAttribute('aria-label', filterCount ? `Filtrlar, ${filterCount} ta faol` : 'Filtrlar');

  const lists = [...board.querySelectorAll('.list[data-col]')];
  nav.hidden = !compactPixelBoard.active || !lists.length;
  const buttons = [];
  let totalMatches = 0;
  for (const list of lists) {
    const column = list.closest('.col');
    const id = list.dataset.col;
    const heading = column.querySelector('.col-title-text').textContent;
    const badge = column.querySelector('.col-count');
    const count = Number(badge.dataset.visibleCount || 0);
    totalMatches += count;
    if (filterCount || searchQuery) list.dataset.pixelFilteredEmpty = String(!count);
    else delete list.dataset.pixelFilteredEmpty;

    let button = columns.get(id);
    if (!button) {
      button = document.createElement('button');
      button.type = 'button';
      button.className = 'btn-chip-action';
      button.dataset.column = id;
      columns.set(id, button);
    }
    const label = `${heading} ${count}`;
    if (button.textContent !== label) button.textContent = label;
    buttons.push(button);
  }
  if (buttons.length !== rail.children.length || buttons.some((button, index) => button !== rail.children[index])) {
    rail.replaceChildren(...buttons);
  }
  const currentIds = new Set(lists.map(list => list.dataset.col));
  for (const id of columns.keys()) if (!currentIds.has(id)) columns.delete(id);

  const message = !totalMatches && (lists.length || window.profileBoardKnown())
    ? (filterCount || searchQuery ? 'Qidiruv yoki filtrga mos vazifa yo‘q' : 'Bu doskada hali vazifa yo‘q')
    : '';
  if (status.textContent !== message) status.textContent = message;
  status.hidden = !message;
  syncCompactPixelColumn();
}

function syncCompactPixelColumn() {
  if (!compactPixelBoard?.active) return;
  const {board, rail, columns} = compactPixelBoard;
  const left = board.getBoundingClientRect().left;
  let nearest = null;
  let distance = Infinity;
  for (const list of board.querySelectorAll('.list[data-col]')) {
    const next = Math.abs(list.closest('.col').getBoundingClientRect().left - left);
    if (next < distance) {
      distance = next;
      nearest = list.dataset.col;
    }
  }
  for (const [id, button] of columns) {
    if (id === nearest) {
      if (!button.hasAttribute('aria-current')) button.setAttribute('aria-current', 'true');
    } else if (button.hasAttribute('aria-current')) {
      button.removeAttribute('aria-current');
    }
  }
  const active = columns.get(nearest);
  if (!active) return;
  const viewport = rail.getBoundingClientRect();
  const bounds = active.getBoundingClientRect();
  if (bounds.left < viewport.left) rail.scrollLeft += bounds.left - viewport.left;
  if (bounds.right > viewport.right) rail.scrollLeft += bounds.right - viewport.right;
}
