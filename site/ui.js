/* DeepOff v5 mockup runtime. No build step. Quotes bencho.dev toast-stack, card-swap, eye-tracker (MIT). */
(function(){
var UI=window.UI={};
var q=function(s,r){return (r||document).querySelector(s)},qa=function(s,r){return [].slice.call((r||document).querySelectorAll(s))};
var clamp=function(v,a,b){return Math.min(b,Math.max(a,v))};
var reduce=window.matchMedia&&matchMedia('(prefers-reduced-motion: reduce)').matches;

/* ── theme: dark by default (operator's direction); ?theme=light or the toggle switches ── */
var theme='dark';
try{var qs=new URLSearchParams(location.search).get('theme');theme=qs||localStorage.getItem('dp-theme')||'dark'}catch(e){}
document.documentElement.setAttribute('data-theme',theme==='light'?'light':'dark');
UI.setTheme=function(t){document.documentElement.setAttribute('data-theme',t);try{localStorage.setItem('dp-theme',t)}catch(e){}};

/* ── icons (stroke 1.8, 24 grid) ── */
var P={
 home:'M4 11 12 4l8 7v8a1 1 0 0 1-1 1h-4v-6H9v6H5a1 1 0 0 1-1-1z',
 cal:'M5 5h14a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM4 10h16M8 3v4M16 3v4',
 shield:'M12 3 5 6v5.5c0 4.4 3 7.6 7 9.5 4-1.9 7-5.1 7-9.5V6z',
 users:'M9 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM3.5 19a5.5 5.5 0 0 1 11 0M16 5.2a3 3 0 0 1 0 5.6M17.5 14a5 5 0 0 1 3 5',
 sliders:'M4 7h9M17 7h3M4 17h3M11 17h9M15 4v6M9 14v6',
 phone:'M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a1 1 0 0 1-1 1A15 15 0 0 1 4 5a1 1 0 0 1 1-1z',
 siren:'M7 17v-5a5 5 0 0 1 10 0v5M5 17h14v3H5zM12 3v2M4.5 6l1.5 1.2M19.5 6 18 7.2',
 alarm:'M12 20a7 7 0 1 0 0-14 7 7 0 0 0 0 14zM12 9v4l2.5 1.5M5 4 3 6M19 4l2 2',
 check:'M5 12.5l4.5 4.5L19 7.5',
 x:'M6 6l12 12M18 6 6 18',
 chev:'M9 6l6 6-6 6',
 lock:'M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3',
 down:'M12 4v11M7.5 10.5 12 15l4.5-4.5M5 20h14',
 plus:'M12 5v14M5 12h14',
 minus:'M5 12h14',
 bell:'M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15zM10 21h4',
 back:'M15 6l-6 6 6 6',
 clock:'M12 20a8 8 0 1 0 0-16 8 8 0 0 0 0 16zM12 8v4.5l3 1.5',
 edit:'M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4',
 brief:'M4 8h16v11H4zM9 8V6a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M4 13h16',
 moon:'M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z',
 book:'M5 4h10a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3zM5 17a3 3 0 0 1 3-3h10'
};
UI.icon=function(n){return '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="'+P[n]+'"/></svg>'};
UI.icons=function(r){qa('[data-i]',r).forEach(function(e){e.innerHTML=UI.icon(e.dataset.i);e.classList.add('ic');e.removeAttribute('data-i')})};

/* ── time helpers ── */
UI.dur=function(m){var h=Math.floor(m/60),r=m%60;return h?(r?h+'시간 '+r+'분':h+'시간'):m+'분'};
UI.endAt=function(m){var d=new Date(Date.now()+m*60000),h=d.getHours();return (h<12?'오전 ':'오후 ')+(h%12||12)+':'+('0'+d.getMinutes()).slice(-2)};
UI.clock=function(s){s=Math.max(0,Math.round(s));var h=Math.floor(s/3600),m=Math.floor(s%3600/60),r=s%60,p=function(n){return ('0'+n).slice(-2)};return (h?h+':':'')+p(m)+':'+p(r)};
UI.countdown=function(o){var end=Date.now()+o.from*1000,id;function tick(){var s=Math.max(0,Math.ceil((end-Date.now())/1000));if(o.el)o.el.textContent=UI.clock(s);if(o.line)o.line.style.setProperty('--p',(o.invert?1-s/o.total:s/o.total).toFixed(4));if(s<=0){clearInterval(id);o.done&&o.done()}}
 tick();id=setInterval(tick,250);return function(){clearInterval(id)}};

/* ── spring → CSS linear() easing (bencho toast-stack: stiffness 380, damping 34, mass 1) ── */
UI.spring=function(k,c,m){
 var w0=Math.sqrt(k/m),z=c/(2*Math.sqrt(k*m)),wd=w0*Math.sqrt(Math.max(1e-6,1-z*z));
 var f=function(t){return 1-Math.exp(-z*w0*t)*(Math.cos(wd*t)+(z*w0/wd)*Math.sin(wd*t))};
 var T=.1;while(T<3){var ok=true;for(var s=T;s<T+.3;s+=.02){if(Math.abs(1-f(s))>.003){ok=false;break}}if(ok)break;T+=.02}
 var pts=[],N=40;for(var i=0;i<N;i++)pts.push(f(i*T/(N-1)).toFixed(4));pts[N-1]='1';
 return {ms:Math.round(T*1000),ease:'linear('+pts.join(',')+')'};
};

/* ── toast stack ── */
UI.ToastStack=function(root,pool,o){
 o=o||{};var peek=o.peek||14,gap=o.gap||10,H=64,SHOWN=3,uid=0,open=false,leaving=null;
 var sp=UI.spring(380,34,1);root.style.setProperty('--tst-ms',sp.ms+'ms');root.style.setProperty('--tst-ease',sp.ease);
 root.setAttribute('role','group');root.setAttribute('aria-label',o.label||'알림');
 var rest=pool.slice(SHOWN),stack=pool.slice(0,SHOWN).map(function(t){return mk(t)});
 function mk(t){var e={id:uid++,t:t,el:null};return e}
 function build(e){
  var t=e.t,d=document.createElement('div');d.className='tst-toast';d.style.setProperty('--c',t.c);
  d.innerHTML='<span class="tst-mark">'+t.m+'</span><span class="tst-text"><b></b><span></span></span>'+(t.act?'<button type="button" class="tst-act"></button>':'')+'<button type="button" class="tst-x" aria-label="지우기"><i data-i="x"></i></button>';
  q('b',d).textContent=t.title;q('.tst-text span',d).textContent=t.body;
  if(t.act){var a=q('.tst-act',d);a.textContent=t.act;a.addEventListener('click',function(ev){ev.stopPropagation();q('b',d).textContent=t.doneTitle||'처리했어요';q('.tst-text span',d).textContent=t.doneBody||'';a.remove()})}
  q('.tst-x',d).addEventListener('click',function(ev){ev.stopPropagation();dismiss(e)});
  UI.icons(d);root.appendChild(d);e.el=d;return d};
 function n(){return stack.length}
 function place(k){var N=n();if(open)return {y:(N-1-k)*(H+gap),s:1};var d=Math.min(k,N-1);return {y:(N-1-d)*peek,s:1-d*.05}}
 function render(){
  var N=n(),listH=N*H+Math.max(0,N-1)*gap,stackH=H+Math.max(0,Math.min(N,SHOWN)-1)*peek;
  root.style.height=(N?(open?listH:stackH):56)+'px';
  stack.forEach(function(e,k){
   var fresh=!e.el;if(fresh)build(e);var p=place(k),el=e.el,front=k===0;
   if(fresh){el.style.transform='translateY('+(place(0).y+24)+'px) scale(1)';el.style.opacity='0';void el.offsetWidth}
   el.style.zIndex=SHOWN+1-k;if(front)el.dataset.front='';else delete el.dataset.front;
   el.style.transform='translateY('+p.y+'px) scale('+p.s+')';el.style.opacity=k>=SHOWN?'0':'1';
   if(!open&&!front)el.setAttribute('aria-hidden','true');else el.removeAttribute('aria-hidden');
   qa('button',el).forEach(function(b){b.tabIndex=(open||front)?0:-1});
  });
  if(open)root.setAttribute('data-open','');else root.removeAttribute('data-open');
  var em=q('.tst-empty',root);if(!N&&!em){em=document.createElement('p');em.className='tst-empty';em.textContent=o.empty||'아직 아무것도 없어요';root.appendChild(em)}else if(N&&em)em.remove();
 }
 function dismiss(e){
  if(leaving)return;leaving=e;var el=e.el,k=stack.indexOf(e),p=place(k);
  el.classList.add('out');el.style.transform='translate('+60+'px,'+p.y+'px) scale('+p.s+')';el.style.opacity='0';
  setTimeout(function(){el.remove();stack=stack.filter(function(x){return x!==e});
   if(rest.length)stack.push(mk(rest.shift()));leaving=null;render()},220)}
 function set(v){if(v===open)return;open=v;render()}
 root.addEventListener('pointerover',function(ev){if(ev.pointerType==='mouse')set(true)});
 root.addEventListener('pointerout',function(ev){if(ev.pointerType==='mouse'&&!(ev.relatedTarget&&root.contains(ev.relatedTarget)))set(false)});
 var last='mouse';root.addEventListener('pointerdown',function(ev){last=ev.pointerType});
 root.addEventListener('click',function(ev){if(ev.target.closest('button')||last==='mouse')return;set(!open)});
 root.addEventListener('focusin',function(){set(true)});
 root.addEventListener('focusout',function(ev){if(!root.contains(ev.relatedTarget))set(false)});
 document.addEventListener('pointerdown',function(ev){if(open&&ev.pointerType!=='mouse'&&!root.contains(ev.target))set(false)});
 render();return {open:set};
};

/* ── card swap (bencho card-swap: slot = translate3d(k·34, −k·26, −k·70) skewY(6°), 600ms out) ── */
UI.CardSwap=function(stage,o){
 var cards=qa('.csw-card',stage),els={};cards.forEach(function(c){els[c.dataset.id]=c});
 var order=cards.map(function(c){return c.dataset.id}),drag=null,unhook=function(){},N=cards.length;
 var slot=function(k){return 'translate3d('+k*34+'px,'+(-k*26)+'px,'+(-k*70)+'px) skewY(6deg)'};
 function apply(){order.forEach(function(id,k){var c=els[id];c.style.zIndex=N-k;c.style.setProperty('--t',slot(k));c.style.setProperty('--b',(1-k*.1).toFixed(2));if(k===0)c.dataset.front='';else delete c.dataset.front;c.setAttribute('aria-hidden',k===0?'false':'true');qa('button',c).forEach(function(b){b.tabIndex=k===0?0:-1})});o.onChange&&o.onChange(order[0])}
 function settle(){cards.forEach(function(c){c.style.transition='';c.style.transform=''})}
 function swap(){settle();order.push(order.shift());apply()}
 function bring(id){settle();var g=0;while(order[0]!==id&&g++<N)order.push(order.shift());apply()}
 cards.forEach(function(el){el.addEventListener('pointerdown',function(e){
  var front=el.dataset.front!==undefined;if(!front||drag||e.button!==0||e.target.closest('button'))return;
  drag={id:el.dataset.id,pid:e.pointerId,x:e.clientX,y:e.clientY,dx:0,dy:0,t:performance.now()};el.style.transition='none';
  var rub=function(d){return 160*Math.tanh(d/160)};
  var mv=function(ev){if(!drag||ev.pointerId!==drag.pid)return;drag.dx=ev.clientX-drag.x;drag.dy=ev.clientY-drag.y;var x=rub(drag.dx),y=rub(drag.dy);el.style.transform=slot(0)+' translate('+x.toFixed(1)+'px,'+y.toFixed(1)+'px) rotate('+(x*.05).toFixed(2)+'deg)'};
  var up=function(ev){if(!drag||ev.pointerId!==drag.pid)return;var d=drag;drag=null;unhook();var far=Math.hypot(d.dx,d.dy),quick=far/Math.max(1,performance.now()-d.t)>.6;
   if(ev.type!=='pointercancel'&&(far<6||far>70||(quick&&far>24))){swap();return}settle()};
  window.addEventListener('pointermove',mv);window.addEventListener('pointerup',up);window.addEventListener('pointercancel',up);
  unhook=function(){window.removeEventListener('pointermove',mv);window.removeEventListener('pointerup',up);window.removeEventListener('pointercancel',up);unhook=function(){}};
 })});
 apply();return {bring:bring,swap:swap,front:function(){return order[0]}};
};

/* ── eye tracker (bencho eye-tracker: eyes are points on a sphere, one spring, blink 160ms) ── */
var eyeN=0;
UI.Eyes=function(host,o){
 o=Object.assign({follow:60,bounce:30,idleSleep:0,sleep:false,scale:1.3},o||{});
 var R=50,GAP=.19,TILT=64,E={w:9*o.scale,h:15*o.scale,r:4.5*o.scale},id='eb'+(eyeN++);
 host.innerHTML='<svg viewBox="0 0 100 100" aria-hidden="true"><defs><linearGradient id="'+id+'" x1="0" y1="0" x2="0" y2="1"><stop offset="0" style="stop-color:var(--eb1)"/><stop offset="1" style="stop-color:var(--eb2)"/></linearGradient></defs><path d="M30 6 H70 A24 24 0 0 1 94 30 V70 A24 24 0 0 1 70 94 H30 A24 24 0 0 1 6 70 V30 A24 24 0 0 1 30 6 Z" fill="url(#'+id+')" style="stroke:var(--eb-line)" stroke-width="1" vector-effect="non-scaling-stroke"/><g><rect style="fill:var(--eye)"/></g><g><rect style="fill:var(--eye)"/></g></svg><span class="zz" aria-hidden="true">z z</span>';
 var gs=qa('svg g',host),rects=gs.map(function(g){return g.firstElementChild});
 var t={x:0,y:0,vx:0,vy:0,tx:0,ty:0},blink=0,nextBlink=performance.now()+2200,prev=0,raf=0,sleepAmt=o.sleep?1:0,sleeping=!!o.sleep,lastMove=performance.now(),held=false;
 function setSleep(v){sleeping=v;if(v)host.setAttribute('data-sleep','');else host.removeAttribute('data-sleep')}
 setSleep(sleeping);
 function draw(now){
  var lid=1;if(!sleeping&&now>nextBlink){blink=now;nextBlink=now+2600+Math.random()*3200}
  var since=now-blink;if(since<160)lid=1-.9*Math.sin(since/160*Math.PI);
  lid=lid*(1-.96*sleepAmt);
  var as=function(v){return Math.asin(clamp(v,-.92,.92))},yaw=as(t.x),pitch=-as(t.y),cy=Math.cos(yaw),sy=Math.sin(yaw),cp=Math.cos(pitch),sp=Math.sin(pitch),tilt=TILT*t.x*t.y;
  [-GAP,GAP].forEach(function(x0,i){
   var z0=Math.sqrt(1-x0*x0),x1=x0*cy+z0*sy,z1=-x0*sy+z0*cy,y2=-z1*sp,z2=z1*cp,near=clamp(z2,0,1),k=.45+.55*near,sx=k*(.7+.3*near);
   var w=E.w*sx,h=Math.max(.6,E.h*k*lid),r=rects[i];
   r.setAttribute('x',(-w/2).toFixed(2));r.setAttribute('y',(-h/2).toFixed(2));r.setAttribute('width',w.toFixed(2));r.setAttribute('height',h.toFixed(2));r.setAttribute('rx',Math.min(E.r,w/2,h/2).toFixed(2));
   gs[i].setAttribute('transform','translate('+(50+x1*R).toFixed(2)+' '+(50+y2*R).toFixed(2)+') rotate('+tilt.toFixed(2)+')');
   gs[i].style.opacity=z2<.05?'0':'1'});
 }
 function tick(now){
  if(document.hidden){raf=0;prev=0;return}
  var dt=prev?Math.min(2.5,(now-prev)/16.67):1;prev=now;
  if(o.idleSleep&&!sleeping&&!held&&now-lastMove>o.idleSleep)setSleep(true);
  if(sleeping&&!held){t.tx=0;t.ty=.16}
  sleepAmt+=((sleeping?1:0)-sleepAmt)*Math.min(1,.07*dt);
  if(reduce){t.x=t.tx;t.y=t.ty}else{var k=.06,d=.34-clamp(o.bounce,0,100)/100*.22;t.vx+=((t.tx-t.x)*k-t.vx*d)*dt;t.vy+=((t.ty-t.y)*k-t.vy*d)*dt;t.x+=t.vx*dt;t.y+=t.vy*dt}
  draw(now);raf=requestAnimationFrame(tick)}
 raf=requestAnimationFrame(tick);
 document.addEventListener('visibilitychange',function(){if(!raf&&!document.hidden)raf=requestAnimationFrame(tick)});
 var frame=o.frame||host.closest('.device')||document.documentElement;
 function aim(e){
  lastMove=performance.now();if(sleeping&&!o.forceSleep)setSleep(false);if(held||sleeping)return;
  var f=frame.getBoundingClientRect();
  if(e.clientX<f.left||e.clientX>f.right||e.clientY<f.top||e.clientY>f.bottom){t.tx=0;t.ty=0;return}
  var r=host.getBoundingClientRect(),dx=e.clientX-(r.left+r.width/2),dy=e.clientY-(r.top+r.height/2),d=Math.hypot(dx,dy)||1,reach=Math.max(60,Math.min(f.width,f.height)*.28),far=Math.min(.85,Math.tanh(d/reach)*(clamp(o.follow,0,100)/100)*1.5);
  t.tx=dx/d*far;t.ty=dy/d*far}
 window.addEventListener('pointermove',aim);window.addEventListener('pointerdown',aim);
 document.addEventListener('mouseleave',function(){if(!held){t.tx=0;t.ty=0}});
 return {glance:function(x,y){held=true;t.tx=x;t.ty=y},release:function(){held=false;lastMove=performance.now();t.tx=0;t.ty=0},sleep:setSleep};
};

/* ── press and hold (1.2s linear fill) ── */
UI.hold=function(btn,o){
 var ms=o.ms||1200,p=0,down=false,start=0,raf=0,fired=false;
 function frame(now){if(down)p=Math.min(1,(now-start)/ms);else p=Math.max(0,p-.07);btn.style.setProperty('--p',p.toFixed(3));
  if(p>=1&&!fired){fired=true;down=false;o.done&&o.done();return}if(down||p>0)raf=requestAnimationFrame(frame);else raf=0}
 function begin(){if(down||fired)return;down=true;start=performance.now()-p*ms;o.onHold&&o.onHold(true);if(!raf)raf=requestAnimationFrame(frame)}
 function end(){if(!down)return;down=false;o.onHold&&o.onHold(false);if(!raf)raf=requestAnimationFrame(frame)}
 btn.addEventListener('pointerdown',function(e){e.preventDefault();try{btn.setPointerCapture(e.pointerId)}catch(x){}begin()});
 ['pointerup','pointercancel','lostpointercapture'].forEach(function(n){btn.addEventListener(n,end)});
 btn.addEventListener('keydown',function(e){if((e.key===' '||e.key==='Enter')&&!e.repeat){e.preventDefault();begin()}});
 btn.addEventListener('keyup',function(e){if(e.key===' '||e.key==='Enter')end()});
 btn.addEventListener('contextmenu',function(e){e.preventDefault()});
};

/* ── tab bar + viewer header + switches ── */
var TABS=[['home.html','홈','home'],['schedule.html','예약','cal'],['blocks.html','차단','shield'],['friends.html','친구','users'],['settings.html','설정','sliders']];
UI.tabbar=function(nav,active){
 nav.className='dock';
 nav.innerHTML='<nav class="tabbar" aria-label="탭" style="--i:'+active+'"><span class="ind"></span>'+TABS.map(function(t,i){return '<a class="tab" href="'+t[0]+'" aria-label="'+t[1]+'"'+(i===active?' aria-current="page"':'')+'><i data-i="'+t[2]+'"></i><span class="sr">'+t[1]+'</span></a>'}).join('')+'</nav><a class="cbtn" href="lock.html" aria-label="바로 잠그기"><i data-i="lock"></i></a>';UI.icons(nav)};
UI.viewer=function(extra){
 var b=document.body;if(!b.classList.contains('framed'))return;
 var h=document.createElement('header');h.className='viewer';
 var links=(extra||[]).map(function(l){return '<a href="'+l[1]+'">'+l[0]+'</a>'}).join('');
 h.innerHTML='<a href="index.html">← DeepOff 시안</a><nav>'+links+'<button type="button" id="themeBtn"></button></nav>';
 b.insertBefore(h,b.firstChild);var tb=q('#themeBtn',h);
 function lab(){tb.textContent=document.documentElement.getAttribute('data-theme')==='light'?'어둡게':'밝게'}lab();
 tb.addEventListener('click',function(){UI.setTheme(document.documentElement.getAttribute('data-theme')==='light'?'dark':'light');lab()})};
UI.ready=function(fn){if(document.readyState!=='loading')fn();else document.addEventListener('DOMContentLoaded',fn)};
UI.ready(function(){
 UI.icons();
 qa('.sw').forEach(function(s){s.setAttribute('role','switch');s.addEventListener('click',function(){s.setAttribute('aria-checked',s.getAttribute('aria-checked')!=='true')})});
 qa('.rise').forEach(function(e,i){if(!e.style.getPropertyValue('--n'))e.style.setProperty('--n',i)});
});
})();
