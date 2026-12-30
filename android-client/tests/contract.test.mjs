import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {apiPath} from '../src/policy.ts';
const read = path => JSON.parse(readFileSync(new URL(path,import.meta.url),'utf8'));
const contract = read('./fixtures/api-contract.json');
test('Pinned backend contract covers workspace, task, chat and auth operations',()=>{
  assert.equal(contract.revision,read('../upstream.json').revision);
  for(const [path,verbs] of [
    ['/api/me',['get']],['/api/workspaces',['get','post']],
    ['/api/workspaces/{workspaceId}/tasks/{id}',['get','patch','delete']],
    ['/api/workspaces/{workspaceId}/tasks/{id}/reorder',['patch']],
    ['/api/chat/public',['get','post']],['/api/chat/direct',['post']],
    ...['/api/v2/auth/login','/api/v2/auth/register','/api/v2/auth/gmail/login',
      '/api/v2/auth/gmail/login/{flowId}/verify','/api/v2/auth/login/{flowId}/send','/api/v2/auth/login/{flowId}/verify',
      '/api/v2/auth/telegram/select-login','/api/auth/refresh','/api/auth/logout'].map(p=>[p,['post']])
  ]) {
    for(const v of verbs)assert.ok(contract.operations[path]?.includes(v), v+' '+path);
    const actual=path.replace(/\{[^}]+}/g,'b787af1d-7378-40bb-b01a-7028c2843679');
    assert.equal(apiPath(actual),actual);
  }
  assert.deepEqual(contract.fields.TokenRefreshResponse.sort(),['accessToken','refreshToken']);
  assert.deepEqual(contract.fields.AuthResponse.sort(),['refreshToken','token','user']);
});
