// Event delegation binder compliant with Content-Security-Policy (no inline onclick/onchange)
(function () {
  'use strict';

  let boardSearchTimer;
  function call(name) {
    var fn = window[name];
    if (typeof fn !== 'function') {
      console.warn('ui-bind: missing function', name);
      return;
    }
    return fn.apply(null, Array.prototype.slice.call(arguments, 1));
  }

  document.addEventListener('submit', function (e) {
    if (e.target.id !== 'entry-form') return;
    e.preventDefault();
    call('handleLogin');
  });
  document.addEventListener('change',function(e){if(e.target.id==='chat-file-input')call('selectChatFiles',e.target);});
  document.addEventListener('input', function (e) {
    if (e.target.form?.id === 'entry-form') clearEntryError(e.target);
    if (e.target.id === 'chat-directory-query') call('searchChatDirectory',e.target.value);
  });
  document.addEventListener('click', function (e) {
    const telegramLink = e.target.closest('#telegram-web-login');
    if (telegramLink && (isTma || loginBusy)) {
      e.preventDefault();
      if (isTma) call('loginInTelegram');
      return;
    }
    const action = e.composedPath().find(node => node.dataset?.action === 'auth-flow');
    if (action) {
      e.preventDefault();
      window.authFlow.action(action.dataset.step, action.dataset.index);
      return;
    }
    var el = e.target.closest('[data-action]');
    if (!el) return;
    switch (el.dataset.action) {
      case 'home-pause':
        homeTour.toggle();
        break;
      case 'home-step':
        goHomeStep(Number(el.dataset.step));
        break;
      case 'home-auth':
        showHomeMethods(el.dataset.mode, el);
        break;
      case 'home-close':
        homeMethods.close();
        break;
      case 'home-method':
        selectHomeMethod(el.dataset.method);
        break;
      case 'back-home':
        if (history.state?.tcEntry) history.back();
        else showHome();
        break;
      case 'switch-auth-mode':
        call('switchAuthMode', el.dataset.mode);
        break;
      case 'toggle-password':
        setPasswordVisible(loginPassword.type === 'password');
        break;
      case 'toggle-theme':
        call('toggleTheme');
        break;
      case 'set-theme':
        call('setTheme', el.dataset.themeVal);
        break;
      case 'send-quick-dev-msg':
        call('sendQuickDevMsg', el.dataset.msg);
        break;
      case 'clear-local-cache':
        call('clearLocalCache');
        break;
      case 'chat-back': call('chatBack'); break;
      case 'chat-fold': call('toggleChatFold'); break;
      case 'chat-theme': call('toggleChatTone'); break;
      case 'chat-quick-toggle': call('toggleChatQuickStatus'); break;
      case 'chat-new-group': call('openChatGroupCreate'); break;
      case 'chat-find-user': call('openChatFindUser'); break;
      case 'chat-find-group': call('openChatFindGroup'); break;
      case 'chat-room-details': call('openChatRoomDetails'); break;
      case 'chat-unread': call('toggleChatListFilter','unread'); break;
      case 'chat-archive': call('toggleChatListFilter','archive'); break;
      case 'search-chat':
        call('openChatSearch');
        break;
      case 'chat-file-pick':
        call('pickChatFile');
        break;
      case 'chat-file-download':
        call('downloadChatAttachment',el.dataset.fileUrl);
        break;
      case 'copy-code':
        call('copyCodeSnippet', el);
        break;
      case 'open-task-by-key':
        call('openTaskByKey', el.dataset.taskKey);
        break;
      case 'add-telegram-account':
      case 'switch-telegram-account':
        call('changeTelegramAccount', el.dataset.action === 'add-telegram-account', el);
        break;
      case 'retry-profile':
        call('renderProfileTab');
        break;
      case 'profile-board-mine':
        call('openProfileMineBoard');
        break;
      case 'save-profile':
        call('saveProfileData');
        break;
      case 'unlink-telegram':
        call('unlinkTelegramAccount');
        break;
      case 'link-telegram':
        call('linkTelegramAccount');
        break;
      case 'toggle-tea-animation':
        call('toggleTeaAnimationPreference');
        break;
      case 'toggle-hero':
        call('toggleHeroShowcase');
        break;
      case 'piyola-interact':
        call('interactWithPiyola');
        break;
      case 'sakura-focus-task':
        call('sakuraFocusTask', el.dataset.taskId);
        break;
      case 'sakura-focus-active':
        call('sakuraFocusActive');
        break;
      case 'sakura-all-tasks':
        call('sakuraAllTasks');
        break;
      case 'play-game':
        call('playGame', el.dataset.game);
        break;
      case 'restart-game':
        call('restartCurrentGame');
        break;
      case 'close-game-stage':
        call('closeGameStage');
        break;
      case 'fullscreen-game':
        call('toggleGameFullscreen');
        break;
      case 'game-ctrl':
        call('handleGameCtrl', el.dataset.dir);
        break;
      case 'toggle-games-menu':
        call('toggleGamesMenu');
        break;
      case 'game-cell':
      case 'game-cell-click':
        call('handleGameCellClick', el);
        break;
      case 'game-mode-toggle':
        call('toggleGameMode');
        break;
      case 'game-num-select':
        call('handleGameNumSelect', el.dataset.num);
        break;
      case 'open-ws-modal':
        call('openWorkspaceModal');
        break;
      case 'open-notifications':
        call('openNotificationsModal');
        break;
      case 'refresh-board':
        call('refreshCurrentBoard');
        break;
      case 'refresh-sprints':
        call('loadSprintsTab');
        break;
      case 'open-sprint-modal':
        call('openSprintModal');
        break;
      case 'refresh-mytasks':
        call('loadMyTasks');
        break;
      case 'refresh-chat':
        call('loadChatTab');
        break;
      case 'open-add-contact-modal':
        call('openAddContactModal');
        break;
      case 'open-change-password':
        call('openChangePasswordModal');
        break;
      case 'logout':
      case 'logout-user':
        call('promptLogout');
        break;
      case 'chat-channel':
        call('switchChatChannel', el.dataset.channel);
        break;
      case 'send-chat-msg':
        call('sendChatMessage');
        break;
      case 'cancel-chat-reply':
        call('cancelChatReply');
        break;
      case 'export-csv':
        call('exportWorkspaceCsv');
        break;
      case 'export-pdf':
        call('exportWorkspacePdf');
        break;
      case 'start-focus-timer':
        call('startFocusTimerForCurrentTask');
        break;
      case 'stop-focus-timer':
        call('stopActiveFocusTimer');
        break;
      case 'add-dependency':
        call('addTaskDependency');
        break;
      case 'refresh-workspace-tab':
        call('loadWorkspaceSettingsTab');
        break;
      case 'admin-refresh':
        call('loadAdminDashboard');
        break;
      case 'admin-evict-cache':
        call('evictAdminCache');
        break;
      case 'admin-switch-subtab':
        call('switchAdminSubtab', el.dataset.subtab);
        break;
      case 'admin-user-search-btn':
        call('searchAdminUsers');
        break;
      case 'admin-ws-search-btn':
        call('searchAdminWorkspaces');
        break;
      case 'admin-audit-refresh':
        call('loadAdminAuditLogs');
        break;
      case 'admin-send-app-broadcast':
        call('sendAdminAppBroadcast');
        break;
      case 'admin-send-broadcast':
        call('sendAdminBroadcast');
        break;
      case 'filter':
        call('setFilter', el);
        break;
      case 'more-filters': {
        const panel = document.getElementById('extra-filters');
        panel.hidden = !panel.hidden;
        el.setAttribute('aria-expanded', String(!panel.hidden));
        break;
      }
      case 'add-column':
        call('promptAddColumn');
        break;
      case 'new-task':
        call('openSheet', 'create', null, el.dataset.colId || null);
        break;
      case 'save-task':
        call('saveTask');
        break;
      case 'tab':
        call('switchTab', el.dataset.tab, true);
        break;
      case 'nav-dialog': call('openAppNavigation', el); break;
      case 'close-nav-dialog': call('closeAppNavigation'); break;
      case 'settings-section': call('selectSettingsSection', el.dataset.section); break;
      case 'edit-own-profile': call('openOwnProfileEditor'); break;
      case 'profile-privacy': call('openOwnProfilePrivacy'); break;
      case 'detail-subtab':
        call('switchDetailSubtab', el.dataset.subtab);
        break;
      case 'close-sheet':
        call('closeSheet');
        break;
      case 'share-task':
        call('shareTask');
        break;
      case 'edit-task':
        call('editCurrentTask');
        break;
      case 'delete-task':
        call('deleteTask');
        break;
      case 'toggle-watch':
        call('toggleWatchTask');
        break;
      case 'toggle-archive':
        call('toggleArchiveTask');
        break;
      case 'add-checklist':
        call('addChecklist');
        break;
      case 'add-subtask':
        call('addSubtask');
        break;
      case 'add-worklog':
        call('addWorklog');
        break;
      case 'add-comment':
        call('addComment');
        break;
      case 'upload-attachment':
        call('uploadTaskAttachment');
        break;
      case 'qa-edit':
        call('closeSheet');
        setTimeout(function () {
          call('editCurrentTask');
        }, 300);
        break;
    }
  });

  document.addEventListener('keydown', function (e) {
    if (e.isComposing || e.keyCode === 229) return;
    if (e.composedPath()[0]?.matches?.('[data-auth-field]')) {
      if (e.key === 'Enter' && !e.isComposing) {
        e.preventDefault();
        window.authFlow.action('submit');
      }
      return;
    }
    if ((e.key === 'Enter' || e.key === ' ') && e.target.matches('#eclipse-piyola, #sidebar-user')) {
      e.preventDefault();
      e.target.click();
    }
    if ((e.key === 'Enter' || e.key === ' ') && e.target.matches('.tab-btn:not(button)')) {
      e.preventDefault();
      call('switchTab', e.target.dataset.tab, true);
    }
    if (e.key === 'Escape') {
      var overlay = document.getElementById('sheet-overlay');
      if (overlay && overlay.classList.contains('active')) {
        call('closeSheet');
      }
    }
    if (e.key === 'Enter') {
      if (e.target.id === 'chat-msg-input') {
        e.preventDefault();
        call('sendChatMessage');
      } else if (e.target.id === 'checklist-input') {
        e.preventDefault();
        call('addChecklist');
      } else if (e.target.id === 'subtask-input') {
        e.preventDefault();
        call('addSubtask');
      } else if (e.target.id === 'dependency-input') {
        e.preventDefault();
        call('addTaskDependency');
      } else if (e.target.id === 'worklog-desc-input' || e.target.id === 'worklog-hours-input') {
        e.preventDefault();
        call('addWorklog');
      } else if (e.target.id === 'comment-input') {
        e.preventDefault();
        call('addComment');
      } else if (e.target.id === 'admin-user-search') {
        e.preventDefault();
        call('searchAdminUsers');
      } else if (e.target.id === 'admin-ws-search') {
        e.preventDefault();
        call('searchAdminWorkspaces');
      }
    }
  });

  document.addEventListener('input', function (e) {
    if (e.target.id === 'search-input') {clearTimeout(boardSearchTimer);boardSearchTimer=setTimeout(()=>call('applyFilters'),105);}
  });

  // This is a jump command, not a saved filter. Keep arrow-key navigation native.
  const pixelJump = document.querySelector('[data-action="pixel-jump"]');
  function resetJump() { pixelJump.selectedIndex = 0; }
  pixelJump?.addEventListener('blur', resetJump);
  pixelJump?.addEventListener('pointerdown', resetJump);
  pixelJump?.addEventListener('change', () => {
    if (document.documentElement.dataset.theme !== 'pixel' || !pixelJump.value) return;
    const id = CSS.escape(pixelJump.value);
    const column = document.querySelector(`#board-container .list[data-col="${id}"]`)?.closest('.col');
    if (!column) return;
    const still = document.documentElement.classList.contains('no-animations')
      || matchMedia('(prefers-reduced-motion: reduce)').matches;
    column.scrollIntoView({ behavior: still ? 'instant' : 'smooth', block: 'nearest', inline: 'start' });
    if (!still) {
      column.querySelector('.col-header')?.animate?.(
        [{ boxShadow: 'inset 0 -4px #ffce59' }, { boxShadow: 'inset 0 0 transparent' }],
        { duration: 950, easing: 'steps(5, end)' }
      );
    }
  });

  document.addEventListener('change', function (e) {
    var t = e.target;
    if (t.matches('[data-eclipse-option]')) {
      call('setEclipseOption', t.dataset.eclipseOption, t.checked);
      return;
    }
    if (t.id === 'ws') call('chooseWorkspace', t);
    else if (t.id === 'stats-ws') call('loadStats');
    else if (t.id === 'board-sprint-select' || t.id === 'filter-direction' || t.id === 'filter-label') {
      call('applyFilters');
    } else if (t.id === 'd-col-select') {
      call('moveTaskFromSelect', t.value);
    } else if (t.id === 'qa-col-select') {
      Promise.resolve(call('moveTaskFromSelect', t.value)).then(function () { call('closeSheet'); });
    }
  });
})();
