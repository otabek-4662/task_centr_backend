// Bundle with three@0.174.0 into home-vessel.js.
import * as T from 'three';
const pi=Math.PI, tau=pi*2;
export const sat=x=>Math.max(0,Math.min(1,x)), sense=(x,a,b)=>{let t=sat((x-a)/(b-a));return t*t*(3-2*t)};
const mix=(a,b,x)=>a+(b-a)*x;
// The red, green and blue plates correspond to white porcelain, gold leaf and detachable cotton.
function paint(){
 const tile=document.createElement("canvas");tile.width=tile.height=1024;
 const c=tile.getContext("2d");c.scale(2,2);c.lineJoin='round';c.lineCap='round';
 const W='#f00', B='#000', G='#0f0', C='#00f';
 function line(d,ink,width,fill){
  let p=new Path2D(d);if(fill){c.fillStyle=fill;c.fill(p)} if(width){c.strokeStyle=ink;c.lineWidth=width;c.stroke(p)}
 }
 function dot(x,y,r,col){c.beginPath();c.fillStyle=col;c.arc(x,y,r,0,tau);c.fill()}
 function mirror(fn){for(const sign of [1,-1]){c.save();c.translate(256,0);c.scale(sign,1);fn();c.restore()}}
 c.fillStyle=B;c.fillRect(0,0,512,512);
 for(let [y,w,k] of [[9,6,G],[19,2,G],[32,6,W],[45,2,G],[468,3,G],[481,10,W],[495,3,G]]){c.fillStyle=k;c.fillRect(0,y,512,w)}
 mirror(()=>{
  line("M0 432C105 370 210 422 227 311C239 228 161 226 163 166C165 98 248 104 244 152C241 187 204 184 203 161C203 151 217 149 218 158",W,13)
  line("M0 449C125 381 206 433 242 324C271 231 164 210 177 159C184 132 213 117 230 141",G,4)
  line("M0 403C88 353 165 363 180 302C190 266 156 237 154 229C191 239 227 315 185 340C147 364 104 371 73 375Z",G,4,W)
  line("M256 234Q200 203 195 183Q196 207 205 220Q190 215 180 201Q188 231 256 266",G,3,W)
  line("M256 375Q235 415 184 435Q241 434 256 412",G,4,W)
  line("M0 80C60 124 106 137 134 85C143 67 178 59 196 79Q150 77 150 123C145 154 115 169 86 162C123 152 128 136 127 122Q102 165 0 105",G,3,W)
  line("M0 61C85 108 85 107 125 71",G,3);dot(97,77,7,W)
  line("M256 61L226 86L256 106",G,4,W)
  for(let i=0;i<6;i++)dot(15+16*i,428-5*i,3.2,G)
  dot(256,315,5,G)
 })
 // Three lobes of a cotton boll, individually edged.
 c.save();c.translate(256,220)
 for(let a of [-1,1,0]){
  c.save();c.translate(a*61, a?29:7);c.rotate(a*.81);c.scale(a?.85:1,a?.94:1)
  line("M0 95C-27 53 -87 34 -83 -13C-82 -62 -38 -71 0 -112C35 -74 79 -68 83 -13C88 39 30 56 0 95Z",B,17,C)
  line("M0 95C-27 53 -87 34 -83 -13C-82 -62 -38 -71 0 -112C35 -74 79 -68 83 -13C88 39 30 56 0 95Z",G,5)
  line("M0 74C-13 35 -50 31 -49 -20Q-42 -4 -30 0Q-43 -32 0 -64Q40 -31 30 0Q44 -8 49 -20C55 30 10 37 0 74Z",G,3,B)
  line("M0 44 Q-26 -6 0 -35Q26 -6 0 44Z",G,2,C)
  c.restore()
 }
 c.restore()
 mirror(()=>{
  line("M0 394 Q-2 362 9 328 Q23 304 73 317 Q118 329 141 288 C120 371 48 329 0 394",G,5,W)
  line("M0 382 Q5 325 68 334",B,4)
 })
 const tex=new T.CanvasTexture(tile);tex.wrapS=T.RepeatWrapping;tex.anisotropy=4;
 return tex;
}
const vert=`
varying vec3 pos, norm, local;
varying vec2 coord;
void main(){
 local=position;
 pos=(modelMatrix*vec4(position,1.)).xyz;
 norm=mat3(modelMatrix)*normal;
 coord=uv;
 gl_Position=projectionMatrix*viewMatrix*vec4(pos,1.);
}`;
const glaze=`
varying vec3 pos,norm,local;
varying vec2 coord;
uniform sampler2D design;
uniform float kind, time, peel;
float sq(float x){return x*x;}
float panel(vec3 r,vec3 d,vec2 size){
 vec3 a=normalize(cross(vec3(0,1,0),d));
 vec3 b=cross(d,a);
 vec2 uv=abs(vec2(dot(r,a),dot(r,b))/size);
 return smoothstep(.02,.5,dot(d,r))*(1.-smoothstep(.67,1.1,max(uv.x,uv.y)));
}
float beam(vec3 r,vec3 d,float spread){return pow(max(0.,dot(r,normalize(d))),spread);}
vec3 room(vec3 r){
 vec3 blue=vec3(.37,.62,1.),warm=vec3(1.,.78,.46);
 float elevation=r.y;
 vec3 l=vec3(.04,.07,.145)+blue*.27*smoothstep(-.43,.95,elevation);
 l+=warm*beam(r,vec3(.8,.45,-1.),13.)*2.3+blue*beam(r,vec3(-.8,.55,.07),7.)*1.35;
 l+=vec3(1.,.88,.72)*panel(r,normalize(vec3(-.73,.51,.73)),vec2(.155,.43))*1.9;
 l+=blue*panel(r,normalize(vec3(-1.,.25,.26)),vec2(.048,.56))*2.2;
 l+=warm*panel(r,normalize(vec3(.95,.25,-.23)),vec2(.125,.65))*2.;
 l+=blue*panel(r,normalize(vec3(.47,-.26,.92)),vec2(.06,.4))*.58;
 l+=vec3(1.,.9,.7)*beam(r,vec3(.24,.95,.14),54.)*1.5;
 l+=vec3(.66,.8,1.)*beam(r,vec3(-.45,.48,-.93),38.)*2.4;
 l+=vec3(1.,.74,.45)*exp(-sq((r.y+.44)*19.))*.26;
 return l;
}
void main(){
 vec3 n=normalize(norm),v=normalize(cameraPosition-pos);
 if(dot(n,v)<0.)n=-n;
 float y=local.y, rad=length(local.xz);
 if(kind==4.){
  float d=rad*1.11;
  vec2 st=local.xz;
  float wave=sin(d*34.-time*3.+sin(st.y*7.0+time)*.7);
  n=normalize(n+vec3(st.x*wave+.65*sin(st.y*16.+time),0.,st.y*wave+sin(st.x*13.-time))*.024);
  vec3 rr=reflect(-v,n);
  float f=pow(1.-max(0.,dot(n,v)),3.);
  float band=smoothstep(.8,.94,rad);
  vec3 col=mix(vec3(.205,.055,.01),vec3(.82,.35,.065),pow(d,3.)*.83+band*.33);
  col+=vec3(.64,.22,.03)*pow(max(0.,.45-.5*local.z+.054*wave),4.);
  col+=room(rr)*(.078+f*.30)+vec3(1.,.84,.51)*exp(-sq((rad-.899)*225.))*.9;
  gl_FragColor=vec4(col,1.); return;
 }
 float u=coord.x, white=0.,gold=0.,shade=1.;
 if(kind==0.){
  vec3 mask=texture2D(design,vec2(u*8.+.5,(y+.39)/.9)).rgb;
  white=max(mask.r,mask.b*(1.-peel)); gold=mask.g;
  if(y<-.39||y>.509){white=0.;gold=0.;}
  if(y>.517||abs(y+.42)<.009||abs(y-.495)<.004)gold=1.;
  shade=smoothstep(-.62,.29,y)*.48+.52;
 }else if(kind==1.){
  white=1.;shade=.72+.22*smoothstep(.38,.55,y);
  gold=float(y>.515||abs(y-.45)<.005);
  if(y<.436&&y>.428)white=0.;
 }else if(kind==2.){
  gold=float(y<-.60||abs(y+.52)<.009);
  white=float(abs(y+.575)<.014); shade=.61;
 }else if(kind==3.){
  float w=clamp(fwidth(rad)*.68,.0015,.025);
  float dist=min(abs(rad-1.03),min(abs(rad-1.298),abs(rad-.75)));
  gold=max(smoothstep(1.325-w,1.325+w,rad), (1.-smoothstep(.007-w,.007+w,dist))*min(1.,.012/w));
  shade=.25+.75*smoothstep(.39,1.23,rad);
  if(rad>1.06&&rad<1.286){
    vec3 m=texture2D(design,vec2(u*40.+.5,(rad-1.06)/.226)).rgb;
    gold=m.g; white=max(m.r,m.b);
  }
 }
 vec3 r=reflect(-v,n);
 vec3 k=normalize(vec3(-.72,.9,.86));
 float key=max(0.,dot(n,k));
 float back=max(0.,dot(n,normalize(vec3(.75,.55,-.57))));
 float rim=pow(1.-max(0.,dot(n,v)),3.5);
 vec3 env=room(r);
 vec3 light=vec3(.27,.34,.51)+vec3(.87,.8,.65)*key+vec3(.7,.48,.3)*back;
 vec3 pigment=mix(vec3(.022,.12,.37),vec3(1.,.992,.92),white);
 vec3 china=pigment*light*shade;
 china+=env*(.117+rim*.50)*shade;
 china+=vec3(.22,.36,.59)*beam(r,k,19.)*shade;
 china+=vec3(.6,.76,1.)*rim*.4;
 vec3 gild=vec3(1.,.65,.23)*(.38*light+env*.95+.095)+max(env-1.03,0.)*.85;
 gild+=vec3(.32,.2,.08)*rim;
 vec3 col=mix(china,gild,smoothstep(.02,.92,gold));
 gl_FragColor=vec4(col,1.);
}`;
export function makeScene(canvas,low){
 const renderer=new T.WebGLRenderer({canvas,alpha:true,antialias:true,preserveDrawingBuffer:false,powerPreference:'low-power'});
 const scene=new T.Scene(),cam=new T.PerspectiveCamera(33,1,.1,50),cup=new T.Group(),dish=new T.Group();
 scene.add(cup,dish);
 const texture=paint(),time={value:0},peel={value:0};
 function lathe(points,kind,group){
  const profile=points.map(([x,y])=>new T.Vector2(x,y));
  const geom=new T.LatheGeometry(profile,low?96:192);
  const shader=new T.ShaderMaterial({vertexShader:vert,fragmentShader:glaze,side:T.DoubleSide,uniforms:{time,peel,kind:{value:kind},design:{value:texture}}});
  group.add(new T.Mesh(geom,shader))
 }
 const outer=[];
 for(let i=0;i<=44;i++){
  const a=mix(.42,1.55,i/44);
  outer.push([Math.sin(a),.535-1.083*Math.cos(a)]);
 }
 lathe([...outer,[1.004,.525],[1.005,.538],[1.001,.55],[.993,.555],[.981,.557]],0,cup);
 lathe([[.981,.557],[.969,.55],[.964,.537],[.962,.515],[.95,.415],[.94,.36],[.92,.25],[.88,.14],[.8,-.02],[.55,-.27],[0,-.35]],1,cup);
 lathe([[.408,-.452],[.403,-.465],[.367,-.49],[.354,-.51],[.36,-.533],[.363,-.588],[.37,-.6],[.368,-.615],[.354,-.625],[.304,-.625],[.297,-.605],[.295,-.58],[0,-.55]],2,cup);
 lathe([[0,-.657],[.51,-.657],[.69,-.646],[.9,-.618],[1.08,-.568],[1.24,-.525],[1.32,-.512],[1.35,-.514],[1.359,-.526],[1.349,-.542],[1.312,-.553],[1.20,-.589],[.89,-.683],[.56,-.755],[.52,-.775],[.51,-.813],[.493,-.82],[.46,-.82],[.452,-.795],[0,-.753]],3,dish);
 lathe([[.95,.393],[.945,.39],[.929,.38],[.914,.379],[0,.379]],4,cup);
 const tmp=new T.Vector3();
 function render(w,h,p,t,dx,dy,roll,exit){
  const lift=sense(p,0,.91),fall=sense(p,1.25,2.08),arc=sense(p,.35,1.65),land=sense(p,2,3),tier=sense(p,.93,1.7);
  time.value=t;peel.value=sense(p,.66,1.04);
  const angle=.345+.33*lift+.68*arc-1.02*fall-.07*land+dy*.1+Math.sin(t*.57)*.027;
  const az=dx*.32+arc*1.64-.76*land;
  const r=5.18;
  cam.position.set(r*Math.sin(az)*Math.cos(angle),r*Math.sin(angle),r*Math.cos(az)*Math.cos(angle));cam.lookAt(0,0,0);
  cam.aspect=w/h;
  cam.zoom=Math.min(1,cam.aspect/.95)*(1.0+.135*lift+.02*arc-.47*fall-.05*land+.02*exit);
  cam.updateProjectionMatrix();cam.updateMatrixWorld();
  cup.rotation.y=t*.094-p*1.14+roll+.64*arc;
  cup.position.y=.017+Math.sin(1.26*t)*.031+.03*lift-.08*fall+.08*land;
  dish.position.y=-.057-lift*.53+.43*fall-.035*Math.sin(t*.95);
  dish.rotation.set(-.04+arc*.17-fall*.14, -t*.066+roll*.35,Math.sin(.91*t)*.048+.29*lift-.32*fall);
  const retreat=sense(p,.25,.85)*(1-sense(p,1.3,2.04));
  dish.scale.setScalar(1-.52*retreat);
  dish.position.y+=.21*retreat-Math.sin(tier*pi)*.25;
  dish.rotation.z-=.12*retreat;
  renderer.render(scene,cam);
  function project(a,y,radius){
    tmp.set(Math.sin(a)*radius,y,Math.cos(a)*radius).applyMatrix4(cup.matrixWorld).project(cam);
    return [(tmp.x+1)*w/2,(1-tmp.y)*h/2]
  }
  return {project,az:az-cup.rotation.y}
 }
 return {render,resize(w,h,d){renderer.setPixelRatio(d);renderer.setSize(w,h,false)}}
}
