import * as T from 'three';
import {EffectComposer} from 'three/addons/postprocessing/EffectComposer.js';
import {RenderPass} from 'three/addons/postprocessing/RenderPass.js';
import {UnrealBloomPass} from 'three/addons/postprocessing/UnrealBloomPass.js';
import {BokehPass} from 'three/addons/postprocessing/BokehPass.js';
import {OutputPass} from 'three/addons/postprocessing/OutputPass.js';

// Three.js 0.174.0, MIT; build from this source with esbuild (ESM format).
// Mount once, only inside the authenticated board. Non-WebGL devices keep the poster.
export function createSakuraScene(stage,canvas){
 let renderer;
 try{renderer=new T.WebGLRenderer({canvas,antialias:true,alpha:false,powerPreference:'low-power'});}
 catch{return null;}
renderer.toneMapping=T.ACESFilmicToneMapping;renderer.toneMappingExposure=0.9;renderer.outputColorSpace=T.SRGBColorSpace;renderer.setPixelRatio(Math.min(devicePixelRatio||1,1.25));
const scene=new T.Scene();scene.fog=new T.FogExp2(0x170d32,.022);
const cam=new T.PerspectiveCamera(39,1,.1,70);const look=new T.Vector3(0,2.36,0);cam.position.set(0,2.82,10.2);cam.lookAt(look);
const composer=new EffectComposer(renderer);composer.addPass(new RenderPass(scene,cam));
const dof=new BokehPass(scene,cam,{focus:10.2,aperture:.00105,maxblur:.015});composer.addPass(dof);
const bloom=new UnrealBloomPass(new T.Vector2(400,500),.49,.31,1.05);composer.addPass(bloom);composer.addPass(new OutputPass());
scene.add(new T.AmbientLight(0x9babfa,.37));const rim=new T.DirectionalLight(0xf89bc9,2.7);rim.position.set(-4,4,-3);scene.add(rim);const key=new T.DirectionalLight(0xffc88e,2.35);key.position.set(5,6,3);scene.add(key);const purple=new T.PointLight(0x6d89ff,13,14,2);purple.position.set(-4,1,2);scene.add(purple);
const mat=(color,roughness=.85,metalness=0)=>new T.MeshStandardMaterial({color,roughness,metalness});
const tmp=new T.Object3D(),up=new T.Vector3(0,1,0);
let seed=2027;function rnd(){seed=(seed*1664525+1013904223)>>>0;return seed/4294967296}function pick(arr){return arr[Math.floor(rnd()*arr.length)]}
const palette=["#222248","#332344","#512b58","#6b365e","#754b72","#3b4c73","#884a73","#4a305d","#ad7c91","#68496e"];
const tips=["#c07ca6","#ffd9b6","#d3b8ef","#f9aabb","#9d9dea","#f7b88f"];
const tree=new T.Group();tree.scale.setScalar(.88);scene.add(tree);
const cone=new T.ConeGeometry(1,1,5,1), needleGeo=new T.ConeGeometry(1,1,3,1);
const clusters=[],needles=[],snow=[],ornaments=[];const rings=15;
function branch(pt,dir,len,width,color,arr){arr.push({p:pt.clone().addScaledVector(dir,len/2),dir:dir.clone(),s:new T.Vector3(width,len,width),color})}
for(let tier=0;tier<rings;tier++){
 const f=tier/(rings-1),y=.67+f*3.69,r=(1-f)*1.43+.09;
 const n=Math.max(6,Math.round(13-5*f));const stagger=tier*1.04;
 for(let j=0;j<n;j++){
 const a=j/n*Math.PI*2+stagger+(rnd()-.5)*.16;let radial=new T.Vector3(Math.cos(a),0,Math.sin(a));let tangent=new T.Vector3(-Math.sin(a),0,Math.cos(a));
 const length=r*(.86+rnd()*.18),start=new T.Vector3(0,y+.14,0),end=start.clone().addScaledVector(radial,length);end.y-=.18*(1-f)+.045;
 // Overall tapered pine boughs; clustered foliage creates a layered silhouette.
 for(let k=1;k<=5;k++){const t=k/6;const p=start.clone().lerp(end,t);const w=(.18-.105*t)*(1-f*.55);const dir=radial.clone().multiplyScalar(.9).add(new T.Vector3(0,.22+(.18*t),0)).normalize();branch(p,dir,length*.29+.12,w,pick(palette),clusters);
 for(let side of [-1,1]){let d=dir.clone().addScaledVector(tangent,side*(.56+.19*rnd())).normalize();branch(p,d,length*.25+.1,w*.72,pick(palette),clusters)}
 // Needles fan out in non-uniform blue-green and snowy-tipped clusters.
 for(let m=0;m<16;m++){const ang=(rnd()-.5)*2.7;const d=radial.clone().multiplyScalar(.48+.65*rnd()).addScaledVector(tangent,Math.sin(ang)*.8).add(new T.Vector3(0,.13+rnd()*.88,0)).normalize();const q=p.clone().addScaledVector(tangent,(rnd()-.5)*w*1.4);q.y+=(rnd()-.5)*w;branch(q,d,.12+.15*rnd(),.022+.018*rnd(),rnd()<.2?pick(tips):pick(palette),needles)}
 if(rnd()<.58){let q=p.clone().add(new T.Vector3(0,.06,0));const d=radial.clone().add(new T.Vector3(0,.19,0)).normalize();branch(q,d,length*.23+.07,w*.56,pick(["#cb98ba", "#f7c8bc", "#b7a0d6", "#dc9eae"]),snow)}
 }
 // visible ornaments float on branch outer edges in an irregular constellation
 if(rnd()<.56&&tier<13){const p=end.clone().add(new T.Vector3(0,-.028,0));ornaments.push({p,size:.037+.041*rnd(),c:pick(["#ffd2a1","#ffe7bd","#f98ab6","#b9baff"]),kind:rnd()})}
 }
}
function instance(geo,data,material){const mesh=new T.InstancedMesh(geo,material,data.length);data.forEach((v,i)=>{tmp.position.copy(v.p);tmp.quaternion.setFromUnitVectors(up,v.dir);tmp.scale.copy(v.s);tmp.updateMatrix();mesh.setMatrixAt(i,tmp.matrix);mesh.setColorAt(i,new T.Color(v.color))});mesh.instanceMatrix.needsUpdate=true;if(mesh.instanceColor)mesh.instanceColor.needsUpdate=true;return mesh}
tree.add(instance(cone,clusters,mat(0xffffff,.78)),instance(needleGeo,needles,mat(0xffffff,.72)),instance(cone,snow,mat(0xffffff,.95)));
const trunk=new T.Mesh(new T.CylinderGeometry(.075,.11,1.4,9),mat('#493843'));trunk.position.y=.55;tree.add(trunk);
// Delicate golden/pink light strand rings winding through the silhouette; no harsh neon.
const strandPoints=[];for(let i=0;i<=260;i++){const f=i/260;const a=f*Math.PI*2*4.25+.7,rr=(1-f)*1.39+.11;strandPoints.push(new T.Vector3(Math.cos(a)*rr,.77+3.50*f,Math.sin(a)*rr))}
const tube=new T.Mesh(new T.TubeGeometry(new T.CatmullRomCurve3(strandPoints),220,.0085,5,false),new T.MeshStandardMaterial({color:'#ffc69c',emissive:'#ffc69c',emissiveIntensity:.55,roughness:.4,metalness:.5}));tree.add(tube);
for(let i=0;i<strandPoints.length;i+=7){const pt=strandPoints[i].clone();ornaments.push({p:pt,size:.021+.011*rnd(),c:pick(["#ffd2a1","#ffe7bd","#f98ab6","#b9baff"]),kind:1})}
const sphere=new T.SphereGeometry(1,10,8);
const lights=[];for(let i=0;i<ornaments.length;i++){const o=ornaments[i],base=new T.Color(o.c),isBulb=o.kind>.45;
 const material=new T.MeshStandardMaterial({color:base,emissive:base,emissiveIntensity:isBulb?2.1:.16,metalness:isBulb?.1:.58,roughness:isBulb?.22:.25});const ball=new T.Mesh(sphere,material);ball.position.copy(o.p);ball.scale.setScalar(o.size);tree.add(ball);if(isBulb)lights.push({mat:material,s:rnD(),base:2.0+rnd()*.38});
 if(o.size>.065){const cap=new T.Mesh(new T.CylinderGeometry(.015,.018,.017,8),mat('#f5d6a7',.35,.65));cap.position.copy(o.p);cap.position.y+=o.size;tree.add(cap)}
}
function rnD(){return rnd()*Math.PI*2}
const starShape=new T.Shape();for(let i=0;i<10;i++){const a=Math.PI/2+i*Math.PI/5,r=i%2?.14:.32;let p=new T.Vector2(Math.cos(a)*r,Math.sin(a)*r);i===0?starShape.moveTo(p.x,p.y):starShape.lineTo(p.x,p.y)}starShape.closePath();
const star=new T.Mesh(new T.ExtrudeGeometry(starShape,{depth:.07,bevelEnabled:true,bevelThickness:.02,bevelSize:.015,bevelSegments:2,steps:1}),new T.MeshBasicMaterial({color:new T.Color('#ffe6b2').multiplyScalar(1.4),toneMapped:true}));star.position.set(0,4.63,0);tree.add(star);
const starLight=new T.PointLight(0xffe6b2,1.2,4,2);starLight.position.set(0,4.1,.22);scene.add(starLight);

// Frosted "floating snow island", layered crystals and subtle reflective edge.
const base=new T.Group();base.scale.setScalar(.93);scene.add(base);
const mound=new T.Mesh(new T.SphereGeometry(1,48,20),mat('#d9d4ef',.88));mound.scale.set(1.93,.24,1.62);mound.position.set(0,.29,0);base.add(mound);
const icy=new T.Mesh(new T.CylinderGeometry(1.87,1.35,.40,64,1),new T.MeshStandardMaterial({color:'#29213e',roughness:.34,metalness:.28}));icy.position.set(0,.05,0);base.add(icy);icy.scale.z=.84;
const rimCircle=new T.Mesh(new T.TorusGeometry(1.78,.02,6,96),new T.MeshBasicMaterial({color:new T.Color('#ff9cbd').multiplyScalar(.85)}));rimCircle.rotation.x=-Math.PI/2;rimCircle.position.y=.12;rimCircle.scale.y=.84;base.add(rimCircle);
for(let i=0;i<45;i++){let a=rnd()*Math.PI*2,r=1.15+rnd()*.64;const snowBall=new T.Mesh(sphere,mat(pick(['#d6e6f5','#badbdf','#cdd8f5']),.92));snowBall.position.set(Math.cos(a)*r,.38+rnd()*.06,Math.sin(a)*r*.84);snowBall.scale.set(.08+rnd()*.08,.020+rnd()*.036,.09+rnd()*.08);base.add(snowBall)}
// Transparent plane beneath island catches light; background receding painted mountains.
const floor=new T.Mesh(new T.PlaneGeometry(22,22),new T.MeshStandardMaterial({color:'#120d21',roughness:.8,metalness:.06}));floor.rotation.x=-Math.PI/2;floor.position.y=-1.04;scene.add(floor);
const sky=new T.Mesh(new T.PlaneGeometry(45,35),new T.ShaderMaterial({side:T.DoubleSide,depthWrite:false,uniforms:{},vertexShader:'varying vec2 v; void main(){v=uv;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.0);}',fragmentShader:`varying vec2 v;
 float hash(vec2 p){return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453);}
 void main(){
 vec2 p=(v-vec2(.36,.26))/vec2(.28,.40);
 vec3 deep=vec3(.004,.005,.024),violet=vec3(.05,.013,.10);
 vec3 c=mix(deep,violet,exp(-length((p-vec2(.23,.55))*vec2(1.1,1.2))*2.));
 // A luminous asymmetric evening horizon: warm peach at the right, indigo on the left.
 float h=exp(-pow((p.y-.26)/.29,2.));
 c+=h*mix(vec3(.024,.055,.17),vec3(.25,.064,.105),smoothstep(.0,.92,p.x))*.62;
 float band=p.y-.61-.13*sin(p.x*4.0+.3);
 float w=exp(-pow(band/.052,2.)),v1=exp(-pow(band/.16,2.));
 vec3 aur=mix(vec3(.055,.09,.29),vec3(.32,.055,.20),smoothstep(.2,.91,p.x));
 c+=aur*(w*.46+v1*.16);
 float ray=exp(-pow((p.y-.75+p.x*.40)/.023,2.));
 c+=vec3(.29,.12,.23)*ray*.12;
 float halo=exp(-length((p-vec2(.85,.35))*vec2(2.2,2.3))*3.0);
 c+=vec3(.34,.11,.07)*halo*.56;
 vec2 st=p*vec2(74.,84.);vec2 cell=floor(st),local=fract(st)-.5;
 float stars=step(.986,hash(cell))*exp(-dot(local,local)*80.)*smoothstep(.25,.65,p.y);
 c+=vec3(.85,.71,.96)*stars*.35;
 gl_FragColor=vec4(c,1.);}`}));
sky.position.set(0,6,-17);scene.add(sky);
function mountain(z,color,offset,amp){const shape=new T.Shape();shape.moveTo(-22,-1);for(let i=0;i<=90;i++){let x=-22+i*44/90;const y=offset+(Math.sin(x*.5+z)*.5+Math.sin(x*1.24)*.25+Math.sin(x*2.19+1.7)*.14)*amp;shape.lineTo(x,y)}shape.lineTo(22,-1);shape.closePath();const mesh=new T.Mesh(new T.ShapeGeometry(shape),new T.MeshBasicMaterial({color,transparent:true,opacity:.9}));mesh.position.z=z;scene.add(mesh)}
mountain(-12,0x382649,.7,2.3);mountain(-7.5,0x24213b,.45,1.4);mountain(-5,0x16192d,-.25,.95);
// Far and foreground floating particles, actual DOF affects their circles.
// Use round soft sprites in a single point draw (not noisy square pixels).
const spriteCanvas=document.createElement('canvas');spriteCanvas.width=spriteCanvas.height=64;const c=spriteCanvas.getContext('2d');let grad=c.createRadialGradient(32,32,0,32,32,32);grad.addColorStop(0,'rgba(255,255,255,1)');grad.addColorStop(.20,'rgba(255,255,255,0.9)');grad.addColorStop(.55,'rgba(255,255,255,.28)');grad.addColorStop(1,'rgba(255,255,255,0)');c.fillStyle=grad;c.fillRect(0,0,64,64);const tex=new T.CanvasTexture(spriteCanvas);tex.colorSpace=T.SRGBColorSpace;
 const glowPos=[],glowCol=[];for(const o of ornaments){if(o.kind>.45){glowPos.push(o.p.x,o.p.y,o.p.z);const color=new T.Color(o.c).multiplyScalar(1.15);glowCol.push(color.r,color.g,color.b)}}
 const glowGeo=new T.BufferGeometry();glowGeo.setAttribute('position',new T.Float32BufferAttribute(glowPos,3));glowGeo.setAttribute('color',new T.Float32BufferAttribute(glowCol,3));
 tree.add(new T.Points(glowGeo,new T.PointsMaterial({size:.16,vertexColors:true,map:tex,transparent:true,opacity:.23,depthWrite:false,blending:T.AdditiveBlending})));
// Sparse star-shaped optical highlights: down-sized so foliage stays readable.
const sparkleCanvas=document.createElement('canvas');sparkleCanvas.width=sparkleCanvas.height=128;
const sc=sparkleCanvas.getContext('2d');const sg=sc.createRadialGradient(64,64,0,64,64,64);
sg.addColorStop(0,'rgba(255,255,255,.98)');sg.addColorStop(.08,'rgba(255,255,255,.6)');sg.addColorStop(.24,'rgba(255,255,255,.08)');sg.addColorStop(1,'rgba(255,255,255,0)');sc.fillStyle=sg;sc.fillRect(0,0,128,128);
sc.fillStyle='rgba(255,255,255,.68)';sc.beginPath();sc.moveTo(64,7);sc.lineTo(67,61);sc.lineTo(120,64);sc.lineTo(67,67);sc.lineTo(64,121);sc.lineTo(61,67);sc.lineTo(8,64);sc.lineTo(61,61);sc.closePath();sc.fill();
const sparkleTex=new T.CanvasTexture(sparkleCanvas);let sp=[];
for(let i=0;i<ornaments.length;i++){const o=ornaments[i];if(o.kind>.7&&i%6===0){sp.push(o.p.x,o.p.y,o.p.z+.025)}}
const spgeo=new T.BufferGeometry();spgeo.setAttribute('position',new T.Float32BufferAttribute(sp,3));tree.add(new T.Points(spgeo,new T.PointsMaterial({color:0xffe7c9,size:.34,map:sparkleTex,opacity:.55,transparent:true,depthWrite:false,blending:T.AdditiveBlending})));
function particles(count,range,matSize,color,bg){const pos=new Float32Array(count*3),orig=[];for(let i=0;i<count;i++){let x=(rnd()-.5)*range,y=rnd()*6.5+.2,z=bg?-3-rnd()*9:2+rnd()*5;pos.set([x,y,z],i*3);orig.push([x,y,z,rnd()*.2+.09,rnd()*6.3])}const geo=new T.BufferGeometry();geo.setAttribute('position',new T.BufferAttribute(pos,3));const points=new T.Points(geo,new T.PointsMaterial({color,size:matSize,map:tex,transparent:true,opacity:bg?.72:.45,depthWrite:false,blending:T.AdditiveBlending,sizeAttenuation:true}));scene.add(points);return {points,orig}}
const far=particles(90,16,.10,'#e4c7ff',true),near=particles(22,9,.18,'#ffd0cf',false),glow=particles(9,9,.38,'#ffd8ab',false);const snowBurst=particles(55,10,.16,'#f4d9ff',false);snowBurst.points.visible=false;

let frame=0,active=false,failed=false,last=0,ratio=0,rewardAt=-10000,snowUntil=0,width=0,height=0;
function resize(){
 if(!active)return;
 const w=stage.clientWidth,h=stage.clientHeight;
 if(!w||!h)return;
 if(w===width&&h===height)return;
 width=w;height=h;renderer.setSize(w,h,false);composer.setSize(w,h);cam.aspect=w/h;cam.updateProjectionMatrix();
}
function paint(now){
 frame=0;
 if(!active||document.hidden){active=false;return;}
 if(!stage.clientWidth||!stage.clientHeight){active=false;return;}
 if(now-last>=33){
  last=now;resize();
  if(width&&height){
   const time=now/1000;tree.rotation.y=Math.sin(time*.25)*.075;star.rotation.z=Math.sin(time*.45)*.015;
   lights.forEach((l,i)=>{
    const isLit=(i+1)/lights.length<=ratio;
    const wave=(now-rewardAt)/1600-i/lights.length;
    l.mat.emissiveIntensity=(isLit?l.base:.35)+(isLit?.18*Math.sin(time*1.4+l.s):0)+(now-rewardAt<1600?2.1*Math.exp(-Math.pow(wave/.12,2)):0);
   });
   snowBurst.points.visible=now<snowUntil;
   for(const pp of [far,near,glow,snowBurst]){
    if(!pp.points.visible)continue;
    const arr=pp.points.geometry.attributes.position.array;
    pp.orig.forEach((o,i)=>{arr[i*3]=o[0]+Math.sin(time*.35+o[4])*.15;arr[i*3+1]=((o[1]-time*o[3]*(pp===snowBurst?3.2:1))%6.5+6.5)%6.5;arr[i*3+2]=o[2]});
    pp.points.geometry.attributes.position.needsUpdate=true;
   }
   composer.render();stage.dataset.render='ready';
  }
 }
 if(active)frame=requestAnimationFrame(paint);
}
function pause(){active=false;cancelAnimationFrame(frame);frame=0;}
function resume(){if(active||failed||document.hidden)return;active=true;last=0;frame=requestAnimationFrame(paint);}
const observer=new ResizeObserver(()=>{if(active)resize();});observer.observe(stage);
canvas.addEventListener('webglcontextlost',event=>{event.preventDefault();failed=true;pause();stage.dataset.render='fallback';});
return {pause,resume,setProgress(value,celebrate){ratio=Math.max(0,Math.min(1,Number(value)||0));if(celebrate)rewardAt=performance.now();},snow(){snowUntil=performance.now()+2600;}};
}
