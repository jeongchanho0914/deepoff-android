/* DeepOff landing runtime. No build step, no external requests, no inline styles (the CSP allows only self).
   - icons, the 까망이 eyes on the lock-screen mock, staggered entrance
   - reads /version.json (same origin) to show version, size, date, release notes and SHA-256; the page and the
     /DeepOff.apk buttons work the same when it is missing or broken. */
(function(){
'use strict';
var rm=window.matchMedia&&matchMedia('(prefers-reduced-motion: reduce)'),reduce=!!(rm&&rm.matches);
if(rm&&rm.addEventListener)rm.addEventListener('change',function(e){reduce=e.matches});
var $=function(id){return document.getElementById(id)};
var clamp=function(v,a,b){return Math.min(b,Math.max(a,v))};

/* ── icons (stroke 1.8, 24 grid) ── */
var P={
 down:'M12 4v11M7.5 10.5 12 15l4.5-4.5M5 20h14',
 siren:'M7 17v-5a5 5 0 0 1 10 0v5M5 17h14v3H5zM12 3v2M4.5 6l1.5 1.2M19.5 6 18 7.2',
 phone:'M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a1 1 0 0 1-1 1A15 15 0 0 1 4 5a1 1 0 0 1 1-1z',
 alarm:'M12 20a7 7 0 1 0 0-14 7 7 0 0 0 0 14zM12 9v4l2.5 1.5M5 4 3 6M19 4l2 2',
 cal:'M5 5h14a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM4 10h16M8 3v4M16 3v4'
};
function icons(){
 [].forEach.call(document.querySelectorAll('[data-i]'),function(e){
  if(P[e.dataset.i])e.innerHTML='<svg viewBox="0 0 24 24" aria-hidden="true"><path d="'+P[e.dataset.i]+'"/></svg>';
  e.classList.add('ic');e.removeAttribute('data-i');
 });
}

/* ── 까망이: two eyes on a sphere, one spring, a 160ms blink. Still (drawn once) with reduced motion. ── */
function eyes(host){
 var R=50,GAP=.19,TILT=64,E={w:11.7,h:19.5,r:5.85};
 host.innerHTML='<svg viewBox="0 0 100 100" aria-hidden="true"><defs><linearGradient id="eb" x1="0" y1="0" x2="0" y2="1"><stop class="a" offset="0"/><stop class="b" offset="1"/></linearGradient></defs>'+
  '<path class="body" d="M30 6 H70 A24 24 0 0 1 94 30 V70 A24 24 0 0 1 70 94 H30 A24 24 0 0 1 6 70 V30 A24 24 0 0 1 30 6 Z" fill="url(#eb)" stroke-width="1" vector-effect="non-scaling-stroke"/>'+
  '<g><rect/></g><g><rect/></g></svg>';
 var gs=host.querySelectorAll('g'),t={x:0,y:0,vx:0,vy:0,tx:0,ty:0},blink=0,nextBlink=performance.now()+2200,prev=0,raf=0,nap=0;
 function draw(now){
  var lid=1;
  if(!reduce){if(now>nextBlink){blink=now;nextBlink=now+2600+Math.random()*3200}var since=now-blink;if(since<160)lid=1-.9*Math.sin(since/160*Math.PI)}
  var as=function(v){return Math.asin(clamp(v,-.92,.92))},yaw=as(t.x),pitch=-as(t.y),cy=Math.cos(yaw),sy=Math.sin(yaw),cp=Math.cos(pitch),sp=Math.sin(pitch),tilt=TILT*t.x*t.y;
  [-GAP,GAP].forEach(function(x0,i){
   var z0=Math.sqrt(1-x0*x0),x1=x0*cy+z0*sy,z1=-x0*sy+z0*cy,y2=-z1*sp,z2=z1*cp,near=clamp(z2,0,1),k=.45+.55*near,sx=k*(.7+.3*near);
   var w=E.w*sx,h=Math.max(.6,E.h*k*lid),r=gs[i].firstElementChild;
   r.setAttribute('x',(-w/2).toFixed(2));r.setAttribute('y',(-h/2).toFixed(2));r.setAttribute('width',w.toFixed(2));r.setAttribute('height',h.toFixed(2));r.setAttribute('rx',Math.min(E.r,w/2,h/2).toFixed(2));
   gs[i].setAttribute('transform','translate('+(50+x1*R).toFixed(2)+' '+(50+y2*R).toFixed(2)+') rotate('+tilt.toFixed(2)+')');
   gs[i].setAttribute('opacity',z2<.05?'0':'1');
  });
 }
 draw(performance.now());
 function tick(now){
  if(document.hidden||reduce){raf=0;prev=0;return}
  var dt=prev?Math.min(2.5,(now-prev)/16.67):1;prev=now;
  t.vx+=((t.tx-t.x)*.06-t.vx*.274)*dt;t.vy+=((t.ty-t.y)*.06-t.vy*.274)*dt;t.x+=t.vx*dt;t.y+=t.vy*dt;
  draw(now);
  var still=Math.abs(t.vx)+Math.abs(t.vy)+Math.abs(t.tx-t.x)+Math.abs(t.ty-t.y)<1e-3&&now-blink>160;
  if(still){raf=0;prev=0;clearTimeout(nap);nap=setTimeout(wake,Math.max(0,nextBlink-now));return}
  raf=requestAnimationFrame(tick);
 }
 wake();
 function wake(){if(!raf&&!document.hidden&&!reduce)raf=requestAnimationFrame(tick)}
 document.addEventListener('visibilitychange',wake);
 if(rm&&rm.addEventListener)rm.addEventListener('change',wake);
 function aim(e){
  var r=host.getBoundingClientRect(),dx=e.clientX-(r.left+r.width/2),dy=e.clientY-(r.top+r.height/2),d=Math.hypot(dx,dy)||1,
      reach=Math.max(60,Math.min(innerWidth,innerHeight)*.28),far=Math.min(.85,Math.tanh(d/reach)*.9);
  t.tx=dx/d*far;t.ty=dy/d*far;wake();
 }
 window.addEventListener('pointermove',aim,{passive:true});
 document.addEventListener('mouseleave',function(){t.tx=0;t.ty=0;wake()});
}

/* ── version.json → what the page shows. Pure: returns null for anything it cannot trust. ── */
var KST=new Intl.DateTimeFormat('ko-KR',{timeZone:'Asia/Seoul',dateStyle:'long'});
function readVersion(v){
 if(!v||typeof v!=='object'||Array.isArray(v))return null;
 var out={};
 if(typeof v.versionName==='string'&&/^[0-9A-Za-z.+_-]{1,32}$/.test(v.versionName))out.name=v.versionName;
 if(typeof v.size==='number'&&isFinite(v.size)&&v.size>0)out.size=(v.size/1048576).toFixed(1)+'MB';
 if(typeof v.releasedAt==='string'||typeof v.releasedAt==='number'){
  var d=new Date(v.releasedAt);
  if(!isNaN(d.getTime()))out.date=KST.format(d);
 }
 if(typeof v.sha256==='string'&&/^[0-9a-f]{64}$/i.test(v.sha256.trim()))out.sha=v.sha256.trim().toLowerCase();
 if(typeof v.releaseNotes==='string'&&v.releaseNotes.trim())out.notes=v.releaseNotes.trim().slice(0,600);
 return out;
}
function showVersion(info){
 if(!info)return;
 var name=info.name&&'버전 '+info.name;
 if(name)$('ver').textContent=name;
 var parts=[name,info.size,info.date,'Android 9 이상'].filter(Boolean);
 if(parts.length>1)$('ver-detail').textContent=parts.join(' · ');
 if(info.notes){$('notes').textContent=info.notes;$('notes').hidden=false}
 if(info.sha){$('sha').textContent=info.sha;$('sha-box').hidden=false}
}
function loadVersion(){
 if(!window.fetch)return;
 fetch('/version.json',{cache:'no-store'})
  .then(function(r){return r.ok?r.json():null})
  .then(function(v){showVersion(readVersion(v))})
  .catch(function(){/* no or broken version.json: keep "최신 버전" */});
}

/* ── copy the SHA-256 ── */
function copy(){
 var btn=$('sha-copy'),code=$('sha'),status=$('copy-status'),timer=0;
 function done(ok){
  btn.textContent=ok?'복사했어요':'선택했어요 · 복사해 주세요';
  status.textContent=ok?'SHA-256을 복사했어요':'';
  clearTimeout(timer);timer=setTimeout(function(){btn.textContent='복사';status.textContent=''},2400);
 }
 function selectCode(){var s=getSelection(),r=document.createRange();r.selectNodeContents(code);s.removeAllRanges();s.addRange(r)}
 btn.addEventListener('click',function(){
  var text=code.textContent;
  if(navigator.clipboard&&navigator.clipboard.writeText)navigator.clipboard.writeText(text).then(function(){done(true)},function(){selectCode();done(false)});
  else{selectCode();done(false)}
 });
}

function ready(){
 icons();
 [].forEach.call(document.querySelectorAll('.rise'),function(e,i){e.style.setProperty('--n',i)});
 eyes($('eyes'));
 copy();
 loadVersion();
}
ready(); // ui.js is loaded with defer: the DOM is parsed
})();
