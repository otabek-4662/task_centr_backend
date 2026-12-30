// Android-only adapter after the existing upstream/shared safety transformations.
// The backend, browser and Telegram Mini App sources are unchanged.
function replaceBlock(source,start,end,replacement){
 const first=source.indexOf(start);
 const last=source.indexOf(end,first+start.length);
 if(first<0||last<0)throw Error('Native file adapter anchor missing: '+start);
 return source.slice(0,first)+replacement+'\n\n'+source.slice(last);
}
export function repairNativeFileUI(source){
 let s=source;
 s=replaceBlock(s,'async function downloadTaskAttachment(','window.uploadTaskAttachment =',`
async function downloadTaskAttachment(attachmentId,fileName){
  const current=taskScopeGuard();
  try{
    await Mobile.files.download('/api/attachments/'+encodeURIComponent(attachmentId)+'/download',fileName||'attachment',
      ()=>token,refreshAuthToken,current);
    if(current())showToast('Fayl saqlandi');
  }catch(e){
    if(current()&&e.code!=='CANCELLED')tgAlert(e.message==='AUTH'?'Sessiya tugadi. Qayta kiring.':e.message||'Fayl yuklanmadi.');
  }
}`);
 s=replaceBlock(s,'window.uploadTaskAttachment =','async function loadActivities(',`
window.uploadTaskAttachment=async function(){
  const taskId=currentTaskId,current=taskScopeGuard(taskId);
  if(!taskId||!current())return;
  const button=document.querySelector('[data-action="upload-attachment"]');
  if(button?.disabled)return;
  const label=button?.textContent;
  if(button){button.disabled=true;button.textContent='Faylni tanlang…';}
  try{
    await Mobile.files.upload('/api/tasks/'+encodeURIComponent(taskId)+'/attachments',()=>token,refreshAuthToken,current);
    if(current()){showToast('Fayl yuklandi');void loadAttachments(taskId);}
  }catch(e){
    if(current()&&e.code!=='CANCELLED')showErrorNotification(e.message==='AUTH'?'Sessiya tugadi. Qayta kiring.':e.message||'Fayl yuborilmadi.');
  }finally{if(button){button.disabled=false;button.textContent=label;}}
};`);
 s=replaceBlock(s,'window.exportWorkspacePdf =','// ===== TAB 6:',`
async function exportNativeReport(kind){
 const wsId=document.getElementById('stats-ws')?.value||currentWsId,epoch=sessionEpoch;
 if(!wsId)return;
 const current=()=>epoch===sessionEpoch&&wsId===(document.getElementById('stats-ws')?.value||currentWsId);
 try{
   const pdf=kind==='pdf';
   await Mobile.files.download('/api/workspaces/'+encodeURIComponent(wsId)+'/export/'+(pdf?'daily-report.pdf':'csv'),
     (pdf?'daily_report_':'workspace_')+wsId+(pdf?'.pdf':'_tasks.csv'),()=>token,refreshAuthToken,current);
   if(current())showToast('Hisobot saqlandi');
 }catch(e){if(current()&&e.code!=='CANCELLED')tgAlert(e.message==='AUTH'?'Sessiya tugadi. Qayta kiring.':e.message||'Hisobot saqlanmadi.');}
}
window.exportWorkspacePdf=()=>exportNativeReport('pdf');
window.exportWorkspaceCsv=()=>exportNativeReport('csv');`);
 return s;
}
