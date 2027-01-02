import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import test from 'node:test';

for (const file of ['../upstream-v2/app.js', '../../src/main/resources/static/app/app.js']) {
  test(file + ' shares only pending reads for the current workspace and session', async () => {
    const source = readFileSync(new URL(file, import.meta.url), 'utf8');
    const helper = source.slice(source.indexOf('let pendingColumnsRead;'), source.indexOf('function beginBoardRead(ws)'));
    const requests = [];
    const api = () => new Promise(resolve => requests.push(resolve));
    const state = new Function('api', [
      'const endpoints={columns:ws=>ws}, interactiveReadTimeout=10000;',
      "let sessionEpoch=1, boardWorkspaceGeneration=1, token='first';",
      helper,
      'return {readBoardColumns, move:()=>boardWorkspaceGeneration++, login:()=>sessionEpoch++, invalidate:()=>pendingColumnsRead=undefined};'
    ].join('\n'))(api);
    const first = state.readBoardColumns('w0');
    assert.equal(state.readBoardColumns('w0'), first);
    const other = state.readBoardColumns('w1');
    state.move();
    const afterMove = state.readBoardColumns('w1');
    state.login();
    const newSession = state.readBoardColumns('w1');
    state.invalidate();
    const afterWrite = state.readBoardColumns('w1');
    assert.equal(requests.length, 5);
    requests.forEach(resolve => resolve({}));
    await Promise.all([first, other, afterMove, newSession, afterWrite]);
    state.readBoardColumns('w1');
    assert.equal(requests.length, 6);
  });
}
