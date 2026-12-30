import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {apiPath,allowExternal,route,ORIGIN} from '../src/policy.ts';

const read = path => JSON.parse(readFileSync(new URL(path, import.meta.url), 'utf8'));
const contract = read('./fixtures/backend-contract-1a21e17.json');
const uuid = 'b787af1d-7378-40bb-b01a-7028c2843679';
const telegramRoot = '/api/v2/auth/telegram/';

test('Android API targets use supported source-pinned paths and keep the embedded-web pin separate', () => {
  assert.equal(contract.backendRevision, '1a21e17cbfd18dee6046e1ead142af546cac4e2f');
  assert.equal(contract.embeddedWebRevision, read('../upstream.json').revision);
  assert.notEqual(contract.backendRevision, contract.embeddedWebRevision);
  assert.match(contract.savedOpenApiSha256, /^[0-9a-f]{64}$/);
  for (const [path,{methods,evidence}] of Object.entries(contract.operations)) {
    const concrete = path.replace(/\{[^}]+}/g, uuid);
    assert.equal(apiPath(concrete), concrete);
    assert.ok(methods.length && ['saved-openapi','controller'].includes(evidence));
  }
  assert.deepEqual(contract.operations[telegramRoot + 'android/exchange'], {methods:['post'],evidence:'controller'});
});

test('Android handoff keeps browser flow optional and exchanges code/verifier before account selection', () => {
  const t = contract.telegram;
  assert.equal(t.challengeRequired, false);
  assert.deepEqual(t.exchangeBodyRequired, ['code','verifier']);
  assert.equal(t.codeLifetimeSeconds, 60);
  assert.equal(t.choiceCookieLifetimeSeconds, 300);
  const code = 'A'.repeat(43);
  assert.match(code, new RegExp('^' + t.encodingPattern + '$'));
  assert.ok(allowExternal(ORIGIN + telegramRoot + 'authorize'));
  assert.ok(allowExternal(ORIGIN + telegramRoot + 'authorize?' + t.challengeQuery + '=' + code));
  assert.deepEqual(route(t.callback + code),{code});
  assert.deepEqual(contract.fields.BrowserChoice.sort(), ['accounts','flowId']);
  assert.deepEqual(contract.fields.Account.sort(), ['accountNumber','id','name']);
  assert.equal(t.invalidExchange, 401);
});

test('Attachment streaming preserves authenticated binary GET and multipart file POST', () => {
  assert.equal(contract.attachment.multipartField, 'file');
  assert.equal(contract.attachment.maxFileBytes, 10 * 1024 * 1024);
  assert.equal(contract.attachment.uploadSuccess, 201);
  assert.equal(contract.attachment.downloadBinary, true);
  assert.equal(contract.attachment.downloadRequiresBearerAuth, true);
  for (const field of ['id','fileName','fileType','fileSize','downloadUrl']) assert.ok(contract.fields.AttachmentDto.includes(field));
});

test('Statistics summary and authentication DTOs retain the existing contract', () => {
  assert.deepEqual(contract.fields.WorkspaceReportDto.sort(), ['completionPercentage','doneTasks','inProgressTasks','todoTasks','totalTasks','workload']);
  assert.deepEqual(contract.fields.TokenRefreshResponse.sort(), ['accessToken','refreshToken']);
  assert.deepEqual(contract.fields.AuthResponse.sort(), ['refreshToken','token','user']);
});
