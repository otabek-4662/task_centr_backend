import {ORIGIN} from './policy.ts';
const prefix='/api/files/chat-attachments/';
const limit=10*1024*1024;
export function chatDownloadPath(raw:unknown){
  if(typeof raw!=='string'||raw.length>2048)return null;
  const path=raw.startsWith(ORIGIN+'/')?raw.slice(ORIGIN.length):raw;
  const match=/^\/api\/files\/(?:chat-attachments\/)?([^/?#]+)$/.exec(path);
  if(!match)return null;
  try{
    const name=decodeURIComponent(match[1]);
    if(!name||name==='.'||name==='..'||/[\\/%?#\x00-\x1f\x7f]/.test(name)||name.length>255)return null;
    const encoded=encodeURIComponent(name).replace(/[!'()*]/g,c=>'%'+c.charCodeAt(0).toString(16).toUpperCase());
    return {path:path.slice(0,path.length-match[1].length)+encoded,name};
  }catch{return null;}
}
export function chatFileReceipt(json:unknown,name:unknown){
  const bad=()=>Error('Faylni biriktirib bo‘lmadi. Qayta urinib ko‘ring.');
  if(typeof json!=='string'||json.length>16384)throw bad();
  let data;
  try{const value=JSON.parse(json);if(value.success!==true)throw bad();data=value.data;}catch{throw bad();}
  if(!data||typeof data.fileUrl!=='string'||!data.fileUrl.startsWith(prefix)||!chatDownloadPath(data.fileUrl)||
     !Number.isSafeInteger(data.fileSize)||data.fileSize<=0||data.fileSize>limit||
     typeof data.fileType!=='string'||data.fileType.length>100||
     (data.thumbnailUrl!=null&&(typeof data.thumbnailUrl!=='string'||!data.thumbnailUrl.startsWith(prefix)||!chatDownloadPath(data.thumbnailUrl))))throw bad();
  const fileName=typeof name==='string'&&name.trim()&&name.length<=180?name:chatDownloadPath(data.fileUrl)!.name;
  return {file:{name:fileName,size:data.fileSize},uploaded:{fileUrl:data.fileUrl,fileSize:data.fileSize,fileType:data.fileType,thumbnailUrl:data.thumbnailUrl??null}};
}
