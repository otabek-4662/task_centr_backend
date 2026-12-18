import {makeScene,sense as S,sat} from './home-vessel.js?v=1'
const $=s=>document.querySelector(s), all=s=>[...document.querySelectorAll(s)], mix=(a,b,x)=>a+(b-a)*x;
const art=$('#art'),cup=$('#cup'),still=$('#still'),board=$('#board'),copy=$('#copy'),auth=$('#auth'),pause=$('#pause'),stars=$('#stars'),vapor=$('#vapor'),fog=vapor.getContext('2d'),dust=stars.getContext('2d');
const low=matchMedia('(max-width:760px), (pointer:coarse)').matches || navigator.deviceMemory<=4;
let scene;try{if(cup.getContext('webgl2',{alpha:true,antialias:true,powerPreference:'low-power'}))scene=makeScene(cup,low)}catch{}
cup.addEventListener('webglcontextlost',e=>{e.preventDefault();scene=null;still.hidden=false;invalidate()})
$('#rays').innerHTML=Array.from({length:40},(_,i)=>'<use href="#ray" transform="rotate('+i*9+')" />').join('');
const tasks=['Reja tuzish','Slaydlar','Taqdimot'],people=['Aziza','Otabek','Madina'];
const cards=tasks.map((name,i)=>{
 let el=document.createElement('button');el.className='task';
 el.innerHTML='<svg class="flower" aria-hidden="true"><use href="#cotton"/></svg><span class="tile">'+name+'<small>'+people[i]+'<svg><use href="#arrow"/></svg></small></span>';board.append(el);
 return {el,tile:el.lastElementChild,flower:el.firstElementChild,check:el.querySelector('small use')};
});
const stages=[
 ['Jamoa uchun ish maydoni','Bir piyola<br><i>choy ustida.</i>','Vazifalarni birga rejalang, ishni taqsimlang va natijani brauzer yoki Telegram’da kuzating.','Ro‘yxatdan o‘tish','Qanday ishlaydi?'],
 ['01  /  Reja','G‘oyadan<br><i>vazifagacha.</i>','Jamoa bilan taqdimot tayyorlayapsiz. Har bir ishga mas’ul belgilang va rejani doskaga joylang.','Doskani ochish','Kirish'],
 ['02  /  Jarayon','Kim nima<br><i>qilyapti?</i>','Har bir vazifaning holati doskada ko‘rinadi. Kartochkani bosib, keyingi ustunga o‘tkazing.','Ishni yakunlash','Kirish'],
 ['03  /  Natija','Taqdimot<br><i>tayyor.</i>','Uchala vazifa ham bajarildi. Endi o‘z jamoangizni taklif qiling va birinchi loyihangizni boshlang.','Ro‘yxatdan o‘tish','Boshidan']];
let left,topY,w,h,W,H,bw,bh,bx,by,tw,th,stage=-1,angle=0,roll=0,dx=0,dy=0,px=0,py=0,drag=null,t=0,p=0,target=0,exit=0,login=false,mode=false,prev=0,req=0,manual=false,dirty=true,overrides=[0,1,2],active=[0,1,2],trip=null,door=null;
const reduce=matchMedia('(prefers-reduced-motion:reduce)');let paused=reduce.matches;
function resize(){
 if (!art.clientWidth || !art.clientHeight) return;
 left=art.offsetLeft;topY=art.offsetTop;W=innerWidth;H=innerHeight;w=art.clientWidth;h=art.clientHeight;bw=board.clientWidth;bh=board.clientHeight;bx=board.offsetLeft;by=board.offsetTop;tw=cards[0].el.offsetWidth;th=cards[0].el.offsetHeight;
 scene?.resize(w,h,Math.min(devicePixelRatio,low?1.55:1.8,Math.sqrt((low?390000:1250000)/(w*h))));
 stars.width=W;stars.height=H;
 vapor.width=w*.65;vapor.height=h*.65;fog.scale(vapor.width/w,vapor.height/h);
 scroll();invalidate()
}
function scroll(){
 const n=sat(scrollY/Math.max(1,document.documentElement.scrollHeight-H))*3;
 if(!trip||Math.abs(trip.to-n)>.008){trip=null;target=n}
 invalidate()
}
function go(i){if(login)closeAuth();scrollTo(0,(document.documentElement.scrollHeight-H)*i/3);target=i;trip={from:p,to:i,time:performance.now(),length:880+450*Math.abs(i-p)};invalidate()}
function setMode(signup){
 mode=signup;auth.querySelector('h2').textContent=signup?'Ro‘yxatdan o‘tish':'Hisobga kirish';
 const base='/app/#';
 auth.querySelector('.primary').href=base+(signup?'register':'login');auth.querySelector('.method').href=base+(signup?'register-gmail':'gmail');
}
let source,focusTarget,suspended=false;
function enter(signup){
 if(!login)source=document.activeElement;setMode(signup);login=true;door={from:exit,time:performance.now()};document.body.style.overflow='hidden';auth.inert=false;copy.inert=true;board.inert=true;$('nav').inert=true;focusTarget=$('.back');invalidate()
}
function closeAuth(){login=false;door={from:exit,time:performance.now()};document.body.style.overflow='';copy.inert=false;auth.inert=true;$('nav').inert=false;focusTarget=source;invalidate()}
$('#login').onclick=()=>login&&!mode?closeAuth():enter(false);
$('.back').onclick=closeAuth;
all('[data-step]').forEach(el=>el.onclick=()=>go(+el.dataset.step));
$('#more').onclick=()=>stage===1||stage===2?enter(false):go((stage+1)%4);
$('#next').onclick=()=>stage===0||stage===3?enter(true):go(stage+1);
cards.forEach(({el},i)=>el.onclick=()=>{
 if(stage===1){go(2);return}
 if(stage!==2)return;
 overrides[i]=Math.min(2,overrides[i]+1);
 if(overrides.every(x=>x===2))go(3);
 invalidate()
});
function toggle(val){
 paused=val;pause.setAttribute('aria-label',paused?'Animatsiyani yoqish':'Animatsiyani to‘xtatish');pause.querySelector('path').setAttribute('d',paused?'M5 3L17 10L5 17Z':'M5 4H8V16H5ZM12 4H15V16H12Z');invalidate()
}
pause.onclick=()=>toggle(!paused);reduce.onchange=()=>toggle(reduce.matches);
addEventListener('keydown',e=>{
 if(e.altKey||e.ctrlKey||e.metaKey)return;
 if(login){if(e.key==='Escape')closeAuth();return}
 let step=({ArrowDown:1,ArrowRight:1,ArrowLeft:-1,ArrowUp:-1,PageDown:1,PageUp:-1})[e.key];
 if(step){e.preventDefault();go(Math.max(0,Math.min(3,Math.round(target)+step)))}
});
art.onpointerdown=e=>{if(!paused&&scene&&!e.target.closest('button')){art.setPointerCapture(e.pointerId);drag=e.clientX}};
art.onlostpointercapture=()=>drag=null;
addEventListener('pointermove',e=>{
 if(paused)return;
 if(drag!==null){angle+=(e.clientX-drag)*4/w;drag=e.clientX}
 if(e.pointerType==='mouse'){px=e.clientX/W*2-1;py=e.clientY/H*2-1}
});
let seed=17;function random(){seed=seed*16807%2147483647;return seed/2147483647}
const sparks=Array.from({length:low?80:175},()=>[random(),random(),random(),random()]);
function motes(p,t){
 dust.clearRect(0,0,W,H);const burst=S(p,2.51,3);
 for(const [x,y,s,z] of sparks){
 let a=x*6.283+t*.035+1.2*p,r=(.17+y*.56+.3*burst)*Math.min(w,h);
 let X=left+w*.5+Math.sin(a)*r,Y=topY+h*.48+Math.cos(a)*r*.9+10*Math.cos(t*s);
 dust.fillStyle=s>.26?'#ffd086':'#9ceaff';dust.globalAlpha=(.32+.25*Math.sin(z*32+t))*(1+.58*burst);
 dust.beginPath();dust.arc(X,Y,.5+1.55*s*s+burst,0,6.284);dust.fill();
 if(z>.92){dust.globalAlpha*=.26;dust.beginPath();dust.arc(X,Y,5,0,6.284);dust.fill()}
 }
}
function steam(project,az,t,alpha){
 fog.clearRect(0,0,w,h);if(!alpha)return;
 const m=Math.min(w,h);fog.globalCompositeOperation='lighter';
 for(let j=0;j<4;j++){
 const [x,y]=project(az+1.59,.4,(j-1.5)*.225);
 const spread=m*(.35+.095*Math.sin(j*7+2));
 for(let k=0;k<9;k++){
 let grad=fog.createLinearGradient(0,y,0,y-spread);grad.addColorStop(0,'#d1ebff00');grad.addColorStop(.18,'#eaf8ff55');grad.addColorStop(.52,'#ecf6ff47');grad.addColorStop(1,'#c0e3ff00');
 fog.strokeStyle=grad;fog.globalAlpha=alpha*(.057+.017*Math.cos(k*3+t));fog.lineWidth=m*(.004+.005*k);
 fog.beginPath();
 for(let n=0;n<=38;n++){
 let u=n/38,q=t*1.14-u*9+j*1.9,d=u+.08;
 let xx=x+m*d*(.081*Math.sin(q)+.055*Math.cos(q*.63+j)+.018*Math.sin(k*1.33+q*.8)+.118*u)+m*.012*Math.cos(q*1.6+k*.3);
 fog.lineTo(xx,y-u*spread);
 }
 fog.stroke()
 }
 }
}
function opacity(el,num){el.style.opacity=num;el.style.visibility=num<.001?'hidden':'visible'}
function paint(p,t,exit){
 const q=p*(1-exit),front=S(q,1.16,1.88),final=S(q,2.58,3),arrive=S(q,1.18,1.9);
 const cam=front===1?null:scene?.render(w,h,q,t,dx,dy,roll,exit);
 still.hidden=!!scene;
 const project=cam?.project||((a,y,r)=>[w*.5+Math.sin(a)*w*.28*r,h*.5-h*.32*y]),az=cam?.az||0;
 let vis=1-front;
 opacity(scene?cup:still,vis);opacity($('#shade'),vis);
 steam(project,az,t,(1-S(q,.52,1.05))*.97);
 motes(q,t);
 $('#orbit').style.transform='scale('+(1+.22*S(q,0,1)-.22*front)+') rotate('+(t*1.3-q*52+exit*28)+'deg)';
 $('#haze').style.transform='translate('+(dx*1.5-3*q)+'%,'+dy*2+'%)';
 const step=Math.round(p);
 if(stage!==step){
 if(stage===3&&step===2){overrides=[0,1,2];active=[0,1,2]}
 stage=step;let [k,title,desc,a,b]=stages[step];
 $('.kicker').textContent=k;$('h1').innerHTML=title;$('#copy p').textContent=desc;$('#next span').textContent=a;$('#more span').textContent=b;$('#more svg').style.transform=step===3?'rotate(-90deg)':stage?'rotate(-45deg)':'rotate(90deg)';
 if(step<2){overrides=[0,1,2];active=[0,1,2]}
 }
 const offset=p-step;
 opacity(copy,(1-.41*S(Math.abs(offset),.36,.5))*(1-S(exit,0,.47)));
 copy.style.translate='0 '+(-offset*29-exit*48)+'px';
 opacity(auth,S(exit,.42,1));auth.style.translate='0 '+(42*(1-exit))+'px';
 opacity($('nav'),1-S(exit,0,.7));all('nav button').forEach((e,i)=>{if(i===step)e.setAttribute('aria-current','step');else e.removeAttribute('aria-current');e.style.setProperty('--pct',100*sat(p-i+(.04+i*.025)+(i===3?.9:0))+'%')});
 if(focusTarget&&((login&&exit>.53)||(!login&&exit<.37))){
  focusTarget.focus({preventScroll:true});focusTarget=null
 }
 const glass=$('#glass');opacity(glass,S(q,1.26,1.81));glass.style.transform='translateY('+(1-arrive)*42+'px) rotateX('+((1-arrive)*45)+'deg) scale('+(1.07-arrive*.07)+')';
 opacity($('.cols'),1-final);
 const medal=$('#medal');opacity(medal,final);
 medal.style.transform='scale('+(.1+final*.9+.21*Math.sin(Math.PI*final))+') rotateY('+(1-final)*170+'deg)';board.inert=login||step===0||step===3;
 if(q<.43||exit>.5){opacity(board,0);return}
 opacity(board,1-S(exit,0,.48));
 let done=0;
 cards.forEach(({el,tile,flower,check},i)=>{
 const fly=S(q,.43+i*.048,.962+i*.048),morph=S(q,.69+i*.045,.935+i*.045),dock=S(q,1.16+.08*i,1.83+.08*i),finish=S(q,2.48+i*.07,2.93+i*.035);
 const sign=i-1;
 const [sx,sy]=project(az+sign*.74,.11,.926);
 let x=mix(sx-bx,bw*(.5+sign*.299),fly)+sign*Math.sin(fly*Math.PI)*bw*.096;
 let y=mix(sy-by,bh*(.46+Math.abs(sign)*.21)+Math.sin(t*1.35+i*3.4)*bh*.019,fly)-Math.sin(fly*Math.PI)*bh*(i===1?.67:.33);
 const col=active[i],num=overrides[i],jump=Math.abs(col-num);
 let row=overrides.slice(0,i).filter(n=>n===num).length;
 let tx=bw*(.18+.32*col),ty=bh*(.54+.295*row)-jump*bh*.18;
 const transfer=S(q,2.027+i*.215,2.53+i*.17);
 if(num<2){
  tx=mix(tx,bw*.82,transfer);
  ty=mix(ty,bh*(.83-i*.29),transfer)-Math.sin(Math.PI*transfer)*bh*.29;
 }else if(i===2)ty=mix(ty,bh*.285,S(q,2.24,2.6));
 if(num===2&&row===2)ty=bh*.78;
 if(num===2&&overrides.every(n=>n===2)){tx=bw*(.18+i*.32);ty=.55*bh}
 x=mix(mix(x,tx,dock),bw*(.18+.32*i),finish);
 y=mix(mix(y,ty,dock),bh*.775,finish);
 const tilt=(sign*10+Math.sin(t+i)*1.8)*(1-dock)+Math.sin(fly*Math.PI)*sign*42+Math.sin(dock*Math.PI)*sign*15;
 opacity(el,S(q,.43+i*.048,.63+i*.048));
 if(fly>0&&fly<1){
  dust.save();dust.globalCompositeOperation='lighter';
  for(let j=0;j<24;j++){
   const d=j/24,trail=fly-d*.28;
   if(trail<=0)continue;
   let xx=mix(sx-bx,bw*(.5+sign*.299),trail)+sign*Math.sin(trail*Math.PI)*bw*.096;
   let yy=mix(sy-by,bh*(.46+Math.abs(sign)*.21),trail)-Math.sin(trail*Math.PI)*bh*(i===1?.67:.33);
   dust.globalAlpha=.8*Math.sin(fly*Math.PI)*(1-d);dust.fillStyle='#ffce6a';
   dust.beginPath();dust.arc(xx+left+bx+16*Math.sin(j*17+d*t),yy+topY+by+15*Math.sin(j*14.7),1+(j%5)*.5,0,6.29);dust.fill();
  }
  dust.restore()
 }
 el.style.transform='translate3d('+(x-tw/2)+'px,'+(y-th/2)+'px,0) rotate('+tilt+'deg) scale('+(mix(.69,1.07,fly)-.07*dock+.14*Math.sin(finish*Math.PI))+')';
 opacity(flower,1-S(morph,.16,.82));flower.style.transform='scale('+(1.1+.57*Math.sin(fly*Math.PI)-morph*.42)+') rotate('+sign*fly*86+'deg)';
 opacity(tile,morph);tile.style.transform='scaleX('+(.25+morph*.75)+') rotateY('+(1-morph)*70+'deg)';
 const complete=num===2&&dock>.84||transfer>.81||finish>.6;
 if(complete)done++;
 tile.classList.toggle('done',complete);check.setAttribute('href',complete?'#check':'#arrow');
 el.setAttribute('aria-label',tasks[i]+(stage===1?' — doskani ochish':complete?' — tayyor':' — keyingi ustunga o‘tkazish'));el.disabled=complete;
 });
 $('#count').textContent=done+' / 3 tayyor'
}
let ready = false;
function invalidate(){dirty=true;if(!req&&!manual)req=requestAnimationFrame(frame)}
function frame(now){
 req=0;if(manual||document.hidden||suspended||!w||!h)return;
 const delta=now-prev;
 if(!dirty&&delta<(low?31:15)){req=requestAnimationFrame(frame);return}
 const dt=Math.min(.055,delta*.001);prev=now;dirty=false;
 const smooth=paused?1:1-Math.exp(-dt*8.7),ease=(a,b)=>Math.abs(a-b)<.001?b:mix(a,b,smooth);
 if(trip&&!paused){
  const k=S(now-trip.time,0,trip.length);p=mix(trip.from,trip.to,k);
  if(k===1)trip=null;
 }else{trip=null;p=ease(p,target)}
 if(door&&!paused){
  const k=S(now-door.time,0,850);exit=mix(door.from,+login,k);
  if(k===1)door=null;
 }else{door=null;exit=+login}
 dx=ease(dx,px);dy=ease(dy,py);roll=ease(roll,angle);active=active.map((n,i)=>ease(n,overrides[i]));
 if(!paused)t+=dt;
 paint(paused?Math.round(p):p,t,exit);
 if (!ready && parent !== window) {
  ready = true;
  requestAnimationFrame(() => {
   if (suspended) { ready = false; return; }
   parent.postMessage({type:'choylashamiz-home-ready'}, location.origin);
  });
 }
 if(!paused)req=requestAnimationFrame(frame)
}
addEventListener('resize',resize);addEventListener('scroll',scroll,{passive:true});document.addEventListener('visibilitychange',invalidate);
setMode(false);resize();toggle(paused)

for (const link of auth.querySelectorAll('a[href^="/app/#"]')) {
 link.addEventListener('click', event => {
  if (parent === window || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
  event.preventDefault();
  parent.postMessage({type:'choylashamiz-home-auth', step:link.hash.slice(1)}, location.origin);
 });
 link.target = '_top';
}
if (parent !== window) {
 addEventListener('message', event => {
  if (event.source !== parent || event.origin !== location.origin) return;
  if (event.data?.type === 'choylashamiz-home-hide') {
   suspended = true;
   closeAuth();
  } else if (event.data?.type === 'choylashamiz-home-show') {
   suspended = false;
   ready = false;
   resize();
  }
 });
 if (window.ResizeObserver) new ResizeObserver(() => {
  if (!suspended && art.clientWidth && art.clientHeight) resize();
 }).observe(art);

 try {
  if (localStorage.getItem('tc_anim_disabled') === '1' || localStorage.getItem('tc_auth_reduced') === '1') toggle(true);
 } catch {}
}
