import assert from 'node:assert/strict';

export async function premiumEvolution({scenario, origin, enter, boardReady, back}) {
  for (const theme of ['light', 'pixel']) {
    await scenario('evolution-' + theme, 320, 568, async (page, api, shot) => {
      await page.addInitScript(t => { localStorage.tc_theme = t; }, theme);
      await page.goto(origin + '/#login');
      await enter(page, 'sinov');
      await boardReady(page);
      const targets = async selector => {
        const problems = await page.locator(selector).evaluateAll(nodes => nodes.flatMap(node => {
          const {width, height} = node.getBoundingClientRect();
          return width && height && (width < 47.9 || height < 47.9)
            ? [node.id || node.dataset.action || node.className] : [];
        }));
        assert.deepEqual(problems, []);
      };
      const layout = async selector => {
        const el = page.locator(selector).first();
        await el.scrollIntoViewIfNeeded();
        // Wait for nested viewport scrolling and the sheet close to settle.
        await page.waitForFunction(selector => {
          const node = document.querySelector(selector);
          if (!node) return false;
          const box = node.getBoundingClientRect();
          return document.documentElement.scrollWidth <= innerWidth + 1 &&
            box.left >= -1 && box.right <= innerWidth + 1 &&
            node.contains(document.elementFromPoint(box.x + box.width/2, box.y + box.height/2));
        }, selector, {timeout:3000});
      };
      await targets('#hero-mini-dock button, #main-filters button, .pixel-quick-submit, .bottom-tab-bar button');
      await layout('#board-container .card-title');
      const quick = page.locator('.composer-input').first();
      await quick.fill('Qisqa vazifa');
      await page.locator('.pixel-quick-submit').first().tap();
      await page.locator('.card-title').filter({hasText:'Qisqa vazifa'}).waitFor({timeout:3000});
      assert.equal(api.calls.filter(c => c === 'POST /api/workspaces/w1/tasks').length, 1);
      const dock = page.locator('#hero-mini-dock button[data-action=piyola-interact]:visible').first();
      const count = api.calls.length;
      await dock.tap();
      await page.locator('#board-focus [data-task-id=first]').tap();
      await page.locator('#btn-focus-timer').waitFor();
      assert.equal(api.calls.slice(count).filter(c => /timers|columns|\/api\/me$/.test(c)).length, 0);
      await page.route('**/api/timers/start', r => r.fulfill({json:{data:{
        taskId:'first', taskTitle:'Haftalik rejani tuzish', elapsedSeconds:61, targetMinutes:25
      }}}));
      await page.tap('#btn-focus-timer');
      await page.waitForFunction(() => !!activeFocusTimer);
      await back(page);
      await targets('#active-timer-banner button');
      await dock.tap();
      await page.locator('#board-focus [role=timer]').waitFor();
      assert.match(await page.innerText('#board-focus [role=timer]'), /01:0\d/);
      await shot(theme + '-focus');
      let stops = 0;
      await page.route('**/api/timers/stop', route => {
        stops++;
        return route.fulfill({json:{data:{loggedHoursAdded:0}}});
      });
      await page.tap('#board-focus [data-action=stop-focus-timer]');
      await page.locator('#bottom-sheet.active').waitFor({state:'hidden'});
      assert.equal(stops, 1);
      assert.equal(await page.isVisible('#active-timer-banner'), false);
      await page.tap('.tab-btn[data-tab=chat]');
      await page.locator('[data-chat-kind=PUBLIC] .chat-select-user').waitFor();
      await targets('#tab-chat button, #chat-directory-query');
      await page.tap('[data-chat-kind=PUBLIC] .chat-select-user');
      await targets('#tab-chat .chat-composer button, #tab-chat .chat-room-header button');
      await page.fill('#chat-msg-input', 'Qoralama');
      await page.addStyleTag({content:'html{font-size:200% !important}'});
      await page.waitForFunction(() => getComputedStyle(document.documentElement).fontSize === '32px');
      for (const width of [320, 430]) {
        await page.setViewportSize({width, height:740});
        await layout('#chat-msg-input');
        await layout('[data-action=send-chat-msg]');
      }
      assert.equal(await page.inputValue('#chat-msg-input'), 'Qoralama');
      await page.tap('[data-action=chat-back]');
      await page.setViewportSize({width:320, height:568});
      await layout('[data-chat-kind=PUBLIC] .chat-select-user');
      await page.tap('#mobile-tab-profile');
      await page.locator('.sp-name h2').waitFor();
      await targets('#tab-profile button');
      await layout('.sp-actions .sp-primary');
      await layout('.sp-stat');
      await page.tap('.tab-btn[data-tab=board]');
      await layout('#board-container .card-title');
      await dock.tap();
      await layout('#board-focus [data-task-id=first]');
      assert.equal(await page.locator('#board-focus [role=timer]').evaluate(node =>
        getComputedStyle(node).animationName), 'none');
      await back(page);
    });
  }
}
