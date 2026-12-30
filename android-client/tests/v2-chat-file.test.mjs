import test from 'node:test';
import assert from 'node:assert/strict';
import {apiPath,ORIGIN} from '../src/policy.ts';
import {chatFileReceipt,chatDownloadPath} from '../src/chat-file.ts';
test('Unicode and space filename allows only authenticated chat file path',()=>{
 const p='/api/files/chat-attachments/id_hisobot%20%C3%B6z.pdf';
 assert.equal(apiPath(p),p);
 assert.deepEqual(chatDownloadPath('/api/files/chat-attachments/id_hisobot öz.pdf'),{path:p,name:'id_hisobot öz.pdf'});
 assert.deepEqual(chatDownloadPath(ORIGIN+p),{path:p,name:'id_hisobot öz.pdf'});
});
test('Chat file paths reject cross-origin, encoded traversal, query, slash and newline',()=>{
 for(const p of ['/api/files/chat-attachments/%2E%2E','/api/files/chat-attachments/a%2Fb','/api/files/chat-attachments/a%5Cb','/api/files/chat-attachments/a%0Ab','/api/files/chat-attachments/a?x=1','https://outside.invalid/api/files/chat-attachments/x']){
  assert.equal(chatDownloadPath(p),null,p);
  // General API query support is preserved, but encoded malicious paths are not.
  if(p.includes('%'))assert.throws(()=>apiPath(p));
 }
});
test('Native successful upload receipt must be bounded, valid and match canonical server attachment route',()=>{
 const data={fileUrl:'/api/files/chat-attachments/uuid_test.pdf',fileSize:42,fileType:'application/pdf',thumbnailUrl:null};
 const result=chatFileReceipt(JSON.stringify({success:true,data}),'test.pdf');
 assert.deepEqual(result,{file:{name:'test.pdf',size:42},uploaded:data});
 for(const value of [{...data,fileSize:0},{...data,fileSize:10485761},{...data,fileUrl:'https://outside.invalid/a'},{...data,fileUrl:'/api/tasks/uuid'},{...data,thumbnailUrl:'https://outside.invalid/a'}]){
  assert.throws(()=>chatFileReceipt(JSON.stringify({success:true,data:value}),'test.pdf'));
 }
});
