'use strict';
const $=id=>document.getElementById(id), cfg={url:'',key:'',name:'',mode:'Light'};
let db,master=[],groups={},photo='',thumb='',busy=false,syncing=false,pageSize=30,searchToken=0,photoToken=0,masterMeta=null;
const norm=s=>String(s||'').toLowerCase().replace(/[^a-z0-9]/g,''), trim=s=>String(s||'').trim();
const fields=[['Division','division'],['Section','section'],['Vendor','vendor'],['Brand','category2'],['Product','dept']];
const detailFields=[['Style 1','category5'],['Style 2','stringdesc1'],['Neck','stringdesc4'],['Fabric','stringdesc3']];
const alias={division:['division','div','divisionname'],section:['section','sec','sectionname'],vendor:['vendor','vendorname','supplier','suppliername'],dept:['dept','department','product'],code:['barcode','itembarcode','itemcode']};
const val=(r,k)=>{for(const x of alias[k]||[k])if(trim(r[x]))return trim(r[x]);return ''};
function notice(s){
 const pill=$('notice');
 pill.setAttribute('data-ok',String(/saved locally|uploaded/i.test(s)));
 pill.textContent=s; pill.style.display='block';
 clearTimeout(notice.t);notice.t=setTimeout(()=>pill.style.display='none',s.length>55?5500:2600)
}
function openDB(){return new Promise((res,rej)=>{let r=indexedDB.open('cloth-o-fit-ios',1);r.onupgradeneeded=()=>{for(const s of ['settings','master','samples'])r.result.createObjectStore(s)};r.onsuccess=()=>res(r.result);r.onerror=()=>rej(r.error)})}
function store(s,k,v){return new Promise((res,rej)=>{const t=db.transaction(s,'readwrite');t.objectStore(s).put(v,k);t.oncomplete=res;t.onerror=()=>rej(t.error||Error("Offline storage interrupted"));t.onabort=()=>rej(t.error||Error("Offline storage interrupted"))})}
function get(s,k){return new Promise((res,rej)=>{const r=db.transaction(s).objectStore(s).get(k);r.onsuccess=()=>res(r.result);r.onerror=()=>rej(r.error)})}
function all(s){return new Promise((res,rej)=>{const r=db.transaction(s).objectStore(s).getAll();r.onsuccess=()=>res(r.result);r.onerror=()=>rej(r.error)})}
function validConfig(u,k){return /^https:\/\/script\.google\.com\/macros\/s\/[A-Za-z0-9_-]+\/exec$/.test(u)&&k.length>=32&&k.length<=512}
async function api(q,connection=cfg){if(!validConfig(connection.url,connection.key))throw Error('Configure backend first');const controller=new AbortController(),t=setTimeout(()=>controller.abort(),120000);try{const r=await fetch(connection.url,{method:'POST',headers:{'Content-Type':'text/plain;charset=UTF-8'},body:JSON.stringify({...q,key:connection.key}),credentials:'omit',redirect:'follow',signal:controller.signal,cache:'no-store'});if(!r.ok)throw Error('Backend HTTP '+r.status);const data=await r.json();if(!data.ok)throw Error(data.error||'Backend rejected request');return data}finally{clearTimeout(t)}}
function el(tag,text,cls){let n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(cls)n.className=cls;return n}
const settingsIcon=$('ribbon').querySelector('[data-go="settings"] .navIcon').innerHTML,backIcon=$('back').innerHTML;
$('pendingList').onclick=()=>libraryOpen(true);
$('statPending').onclick=()=>libraryOpen(true,$('period').value);
$('statSamples').onclick=$('statVendors').onclick=()=>libraryOpen(false,$('period').value);
$('period').onchange=()=>status();
$('profile').onclick=()=>{const box=$('profileEdit');box.hidden=!box.hidden;if(!box.hidden)$('name').focus()};
$('saveName').onclick=async()=>{
 const name=trim($('name').value);if(!name){notice('Enter your name');return}
 try{await store('settings','config',{...cfg,name});cfg.name=name;$('profileEdit').hidden=true;status()}catch{notice('Unable to save name')}
};
$('settingsSync').onclick=()=>{if(!navigator.onLine||!validConfig(cfg.url,cfg.key))notice('Check your connection settings and internet');else{sync();notice('Checking pending samples')}};
$('chooseQr').onclick=()=>{stopSetup();$('qr').click()};
if(window.visualViewport){
 const viewport=window.visualViewport;
 let frame=0;
 function scheduleFit(){
  if(frame)return;
  frame=requestAnimationFrame(()=>{
   frame=0;
   if(Math.abs(viewport.scale-1)>.01||!viewport.height)return;
   const root=document.documentElement,active=document.activeElement;
   const editing=active?.matches('input,textarea,[contenteditable=true]');
   const keyboard=editing&&window.innerHeight-viewport.height>90;
   if(currentPage==='sample'&&keyboard&&!root.classList.contains('keyboard')){
    $('sample').style.setProperty('--entry-lock',document.querySelector('main').clientHeight+'px')
   }
   if(!keyboard)$('sample').style.removeProperty('--entry-lock');
   if(keyboard){
    root.style.setProperty('--visible-height',Math.round(viewport.height)+'px');
    root.style.setProperty('--visible-top',Math.round(viewport.offsetTop)+'px')
   }else{
    root.style.removeProperty('--visible-height');
    root.style.removeProperty('--visible-top')
   }
   root.classList.toggle('keyboard',!!keyboard);
   if(keyboard&&active.closest('main')){
    const rect=active.getBoundingClientRect(),main=document.querySelector('main'),area=main.getBoundingClientRect();
    if(rect.bottom>area.bottom-8)main.scrollTop+=rect.bottom-area.bottom+8;
    else if(rect.top<area.top+8)main.scrollTop+=rect.top-area.top-8
   }
  })
 }
 for(const target of [viewport,window])target.addEventListener('resize',scheduleFit);
 viewport.addEventListener('scroll',scheduleFit);
 document.addEventListener('focusin',scheduleFit);document.addEventListener('focusout',scheduleFit);
 window.addEventListener('pageshow',scheduleFit);scheduleFit()
}
let settingsOpen='';
for(const group of document.querySelectorAll('#settings [data-group]')){
 const h=group.querySelector('h3'),button=el('button',h.textContent);
 button.type='button';button.className='sectionToggle';button.setAttribute('aria-expanded','false');
 button.append(el('small',({'workspace':'Profile, samples & sync','device setup':'Share app, setup QR & connection','appearance':'Light, dark & adaptive','about':'Version & updates'})[group.dataset.group]));
 h.replaceChildren(button);
 button.onclick=()=>{
  settingsOpen=settingsOpen===group.dataset.group?'':group.dataset.group;
  stopSetup();$('connectionEdit').open=false;$('profileEdit').hidden=true;
  filterSettings();document.querySelector('main').scrollTop=0
 }
}
function filterSettings(){
 const terms=$('settingsFind').value.toLowerCase().trim().split(/\s+/);
 let found=false;
 for(const group of document.querySelectorAll('#settings [data-group]')){
  let visible=false;
  for(const row of group.querySelectorAll('[data-option]')){
   const words=group.dataset.group+' '+row.dataset.option+(row.querySelector('#profile')?' '+cfg.name.toLowerCase():'');
   row.hidden=!terms.every(term=>words.includes(term));
   if(!row.hidden)visible=true;
  }
  const button=group.querySelector('.sectionToggle'),search=!!terms[0],open=search||settingsOpen===group.dataset.group;
  group.dataset.open=String(open);button.setAttribute('aria-expanded',String(open));button.disabled=search;
  group.hidden=!visible;if(visible)found=true;
 }
 $('settingsEmpty').hidden=found;
}
$('settingsFind').oninput=()=>{stopSetup();filterSettings();document.querySelector('main').scrollTop=0};

$('form').addEventListener('invalid',e=>{const d=e.target.closest('details');if(d)d.open=true;e.target.classList.add('missing')},true);$('form').addEventListener('input',e=>e.target.classList.remove('missing'));
let currentPage='home',scrollPositions={},trail=[];

function titanium(host,markup){
 const root=host.attachShadow({mode:'open'});
 root.innerHTML=`<style>*{box-sizing:border-box}button,input,select{font:inherit;letter-spacing:inherit;color:inherit;border:0;background:none;min-width:0}button{cursor:pointer;padding:0;display:inline-flex;align-items:center;justify-content:center;gap:6px;transition:transform .11s,opacity .11s}button:active{transform:scale(.965)}button:hover{opacity:.8}svg{width:1.45em;height:1.45em;vertical-align:middle;flex:none}.flex,.spread,.brand,nav,.tabs,.stat,.tools{display:flex;align-items:center;gap:9px}.spread,nav,.stat{justify-content:space-between}
.t0{--sw:#2374fb;--bg:linear-gradient(150deg,#eef5ff,#c6dcff 34%,#f6f9ff 72%,#d6e4f9);--fg:#112445;--sub:#516581;--accent:#1262e7;--fill:#1467f8;--paper:#ffffffb5;--line:#ffffffed;--radius:6cqw;--pale:#e3efff}.appbar{padding:2cqw 5.2cqw 3.4cqw}.brand{font-weight:760;font-size:5.4cqw;letter-spacing:-.05em;gap:2cqw}.brand svg{color:var(--accent);width:7.6cqw}.circle{border-radius:50%;width:10cqw;height:10cqw;background:var(--paper);border:1px solid var(--line);position:relative}.circle.dot:after{position:absolute;content:'';width:2cqw;height:2cqw;background:var(--accent);border-radius:50%;top:1.7cqw;right:2cqw}h1,h2,p{margin:0}h1{font-size:7.3cqw;line-height:1.13;letter-spacing:-.055em;font-weight:740}p,small{font-size:3.65cqw;color:var(--sub);line-height:1.4;display:block;margin-top:1.2cqw}h2{font-size:4.9cqw;font-weight:700;letter-spacing:-.035em}.greet{margin:1cqw 0 5cqw}.hero{width:100%;height:43cqw;position:relative;overflow:hidden;border-radius:var(--radius);display:flex;flex-direction:column;align-items:flex-start;justify-content:center;gap:3cqw;text-align:left;padding:5cqw;isolation:isolate}.hero b{font-size:6.6cqw;letter-spacing:-.05em;line-height:1.04}.hero .plus{display:grid;place-items:center;width:10cqw;height:10cqw;border-radius:50%;background:var(--fill);color:white}.t0 .hero{background:linear-gradient(115deg,#fff,#ffffff42),#c7d5ee;border:1px solid #fff;box-shadow:0 3cqw 6cqw #174f9e13}.art{background-image:url(garments.webp);background-size:202% 202%;background-position:var(--pos);border-radius:3.5cqw;aspect-ratio:1;display:block;flex:none}.hero .art{position:absolute;right:0;top:0;height:100%;width:51%;border-radius:0;z-index:-1;mask-image:linear-gradient(90deg,transparent,#000 21%);mix-blend-mode:multiply}.shortcuts{display:grid;grid-template-columns:repeat(3,1fr);gap:2.2cqw;margin:3cqw 0 5cqw}.shortcuts button{background:var(--paper);border:1px solid var(--line);border-radius:calc(var(--radius)*.75);height:24cqw;gap:2.2cqw;font-size:3.65cqw;flex-direction:column;font-weight:620}.shortcuts svg{font-size:5cqw;color:var(--accent)}.stat{margin:3cqw 0 5cqw;background:var(--paper);padding:4cqw 2cqw;border:1px solid var(--line);border-radius:var(--radius);gap:0}.stat button{flex:1;display:block;font-weight:740;font-size:6.5cqw;letter-spacing:-.05em}.stat button+button{border-left:1px solid var(--line)}.stat small{letter-spacing:0;font-weight:510;font-size:3.4cqw}.stat button:last-child{color:var(--accent)}.link{color:var(--accent);font-size:3.65cqw;font-weight:650}.recent{margin:5cqw 0 3cqw}.cards{display:grid;grid-template-columns:repeat(3,1fr);gap:2.5cqw}.cards button{display:block;text-align:left;font-size:3.6cqw;font-weight:660}.cards .art{margin-bottom:1.8cqw}.cards button small{font-size:3.2cqw;margin-top:.6cqw}nav{gap:0;background:var(--paper);border-top:1px solid var(--line);padding:2.6cqw 1cqw 5.7cqw;position:relative}nav:after{display:none;content:'';width:30%;height:1cqw;position:absolute;bottom:1.7cqw;left:35%;background:var(--fg);opacity:.8;border-radius:1cqw}nav button{width:20%;font-size:3.35cqw;color:var(--sub);font-weight:560;flex-direction:column;gap:1.2cqw}nav button svg{width:6.3cqw;height:6.3cqw}nav button.active{color:var(--accent);font-weight:740}.t0 nav{margin:0 3cqw 3cqw;border-radius:9cqw;background:#ffffffdc;border:1px solid white;padding:2.8cqw .5cqw;box-shadow:0 1cqw 5cqw #3466aa22}.t0 nav:after{display:none;display:none}.t0 nav .active svg{background:var(--pale);border-radius:3cqw;width:12cqw}
.t0 .hero{height:38cqw}.t0 .shortcuts button{height:20cqw}.t0 .stat{padding:2.7cqw 1cqw;margin:2cqw 0}.t0 .recent{margin:3cqw 0 2cqw}.t0 .shortcuts{margin:2.7cqw 0}.t0 .hero .art{width:45%}:host{display:block;container-type:inline-size}
.t0{font:500 4.35cqw Inter,system-ui;color:var(--fg);letter-spacing:-.022em}
.t0.dark{--fg:#edf5ff;--sub:#b7cde9;--paper:#203551dd;--line:#ffffff2f;--accent:#86b8ff;--pale:#244573}
.dark .hero{background:#203551;border-color:var(--line)}.dark .hero .art{mix-blend-mode:normal}
.appbar{padding-top:3.4cqw}.inner{padding:1.8cqw 5cqw 5cqw}.cards img{width:100%;object-fit:cover}
.cards button{overflow:hidden;white-space:nowrap;text-overflow:ellipsis}.t0 nav{margin-bottom:calc(2cqw + env(safe-area-inset-bottom))}
nav button.hover{color:var(--accent);transform:translateY(-3px)}h1{overflow-wrap:anywhere}

[hidden]{display:none!important}
.t0{--tint:linear-gradient(145deg,#ffffffed,#edf6ffd4 60%,#ffffff9c);--depth:inset 0 1px 1px #ffffffc9,inset 0 -1px 2px #6099dc20,0 5px 12px -5px #153b8040}
.t0.dark{--tint:linear-gradient(145deg,#44658bc9,#1c3658df 60%,#152945d6);--depth:inset 0 1px 1px #ffffff38,inset 0 -1px 2px #07142a62,0 7px 15px -5px #02091980}
.t0 :is(.stat,.shortcuts button,.circle,.net,nav){background:var(--tint);box-shadow:var(--depth);border:1px solid var(--line)}
.t0 nav{box-shadow:var(--depth),0 9px 21px -8px #0a265c55}
.t0 nav .active svg{background:linear-gradient(#509aff,#1259dd);color:white;box-shadow:inset 0 1px 2px #ffffff9c,0 3px 6px #1352b24a;transform:translateY(-2px)}
.t0 nav button svg{transition:transform .11s}
.t0 .hero{box-shadow:var(--depth)}
.appbar{gap:2cqw}.brand{margin-right:auto;font-size:min(5cqw,22px);white-space:nowrap}
.appbar .circle,.appbar .mode{width:clamp(36px,10cqw,44px);height:clamp(36px,10cqw,44px);flex:none;border-radius:50%;background:var(--tint);box-shadow:var(--depth);border:1px solid var(--line)}
.appbar .mode svg{width:1.25em;height:1.25em}
.net{padding:7px 9px;border-radius:25px;font-size:clamp(11px,3.2cqw,14px);font-weight:620;gap:5px}
.net:before{content:"";background:#21b581;width:7px;height:7px;border-radius:50%}.net.off:before{background:#e55b67}
.recent h2{margin-right:auto}.recent button.link{min-height:38px}.cards{transition:opacity .11s,transform .11s}.cards.removing{opacity:0;transform:translateY(-5px)}
@container(max-width:350px){.brand{font-size:4.7cqw}.net{padding:6px}.recent h2{font-size:4.4cqw}}
</style><div class="t0">${markup}</div>`;
 root.querySelectorAll('[data-go]').forEach(b=>b.onclick=()=>go(b.dataset.go));
 return root
}
const tiHome=titanium($('tiHome'),`<div class="spread appbar"><div class="brand"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M9 6a3 3 0 1 1 3 3v2L2 17q-1 2 1 2h18q2 0 1-2l-10-6"/></svg> Cloth O Fit</div><button class="net" data-go="masters">Online</button><button class="mode" aria-label="Switch theme"></button><button class="circle" aria-label="Notifications"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M5 10a7 7 0 1 1 14 0q0 5 2 7H3q2-2 2-7M10 21h4"/></svg></button></div>
<div class="inner"><div class="greet"><h1></h1><p></p></div>
<button class="hero" data-go="sample"><span class="plus"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M12 4v16M4 12h16"/></svg></span><b>Create<br>sample</b><span class="art" style="--pos:0 0"></span></button>
<div class="shortcuts"><button data-go="scan"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M3 9V4h5m8 0h5v5M3 15v5h5m8 0h5v-5M6 12h12"/></svg>Scan</button><button data-go="barcode"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M3 5v14M6 5v14M10 5v14M12 5v14M17 5v14M21 5v14"/></svg>Barcode</button><button data-go="masters"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M20 11a8 8 0 0 0-14-5l-2 3m0-5v5h5m-5 4a8 8 0 0 0 14 5l2-3m0 5v-5h-5"/></svg>Sync</button></div><div class="stat"><button><span>0</span><small>Samples</small></button><button><span>0</span><small>Vendors</small></button><button><span>0</span><small>Pending</small></button></div><div class="recent spread"><h2>Recent samples</h2><button class="link clear" hidden>Clear</button><button class="link" data-go="library">View all</button></div><div class="cards"></div></div>`),tiBar=titanium($('tiBar'),`<nav><button data-go="home"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M3 10l9-8 9 8v11h-6v-7H9v7H3Z"/></svg>Home</button><button data-go="sample"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M12 4v16M4 12h16"/></svg>Create</button><button data-go="library"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M4 8h16v13H4zM2 3h20v5H2zM9 12h6"/></svg>Samples</button><button data-go="scan"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M3 9V4h5m8 0h5v5M3 15v5h5m8 0h5v-5M6 12h12"/></svg>Scan</button><button data-go="settings"><svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="M3 6h8m4 0h6M3 18h3m4 0h11M3 12h12m4 0h2M11 4h4v4h-4zM6 16h4v4H6zM15 10h4v4h-4z"/></svg>Settings</button></nav>`);
tiHome.querySelector('h2').innerHTML='<button aria-label="Recent sample activity" style="font:inherit;letter-spacing:inherit">Recent samples</button>';
tiHome.querySelector('h2 button').onclick=()=>{const panel=$('activityPanel');panel.hidden=!panel.hidden;panel.open=!panel.hidden;if(panel.open)panel.scrollIntoView({block:'nearest'})};
tiHome.querySelector('.mode').onclick=()=>$('theme').click();
const previewClear=tiHome.querySelector('.clear');
previewClear.onclick=()=>$(previewClear.dataset.undo?'undoRecent':'clearRecent').click();
function networkState(){
 for(const b of [tiHome.querySelector('.net'),$('networkState')]){
  b.classList.toggle('off',!navigator.onLine);
  b.textContent=navigator.onLine?'Online':'Offline'
 }
}
window.addEventListener('online',networkState);window.addEventListener('offline',networkState);window.addEventListener('pageshow',networkState);networkState();
tiHome.querySelector('.circle').onclick=()=>$('bell').click();
tiHome.querySelectorAll('.stat button').forEach((b,i)=>b.onclick=()=>i===2?go('masters'):libraryOpen(false,$('period').value));
function tiUpdate(recent){
 const q=s=>tiHome.querySelector(s);
 if(!previewClear.dataset.undo)previewClear.hidden=!recent.length;
 q('h1').textContent=cfg.name?'Hello, '+cfg.name:'Hello';
 q('.greet p').textContent=new Date().toLocaleDateString('en-GB',{weekday:'long',day:'numeric',month:'long'});
 q('.circle').classList.toggle('dot',Number($('countPending').textContent)>0);
 q('.hero b').innerHTML=$('createLabel').textContent==='Continue draft'?'Continue<br>draft':'Create<br>sample';
 tiHome.querySelectorAll('.stat span').forEach((n,i)=>n.textContent=$(['countToday','countVendors','countPending'][i]).textContent);
 q('.cards').replaceChildren(...recent.map(r=>{
  const b=el('button'),src=r.thumbnail||r.photo;
  const a=el(src?'img':'span',undefined,'art');
  if(src){a.src='data:image/jpeg;base64,'+src;a.alt=''}else a.style.setProperty('--pos',/jeans|trouser/i.test(r.sample.Product)?'0 100%':/knit|sweater/i.test(r.sample.Product)?'100% 0':'0 0');
  b.append(a,r.sample.Design||'Sample');b.onclick=()=>showSample(r);return b
 }));
}
function go(id,back=false){
 if(itemSheet.open)itemSheet.close();
 if(!back&&id!==currentPage){if(id==='home')trail=[];else trail=[...trail.filter(x=>x!==currentPage),currentPage].slice(-10)}
 if(currentPage==="settings"){stopSetup();$('connectionEdit').open=false;$('profileEdit').hidden=true;}if(id==="settings"){$('settingsFind').value="";filterSettings();scrollPositions.settings=0;}if(currentPage==="sample"){if(pickerState)closePicker();flushDraft()}if(currentPage==="barcode"){stopLive();++searchToken;if(pickerState?.facet)closePicker()}++filterRequest;const scan=id==="scan";if(scan)id="barcode";if(!$(id))return;scrollPositions[currentPage]=document.querySelector("main").scrollTop;currentPage=id;document.body.dataset.screen=id;$('openCamera').hidden=id!=='barcode';if(id==='barcode'){renderSearch();if(!scan)warmChoices()}document.querySelectorAll('.screen').forEach(s=>{s.hidden=s.id!==id;s.classList.remove('enter')});$(id).classList.add('enter');tiBar.querySelectorAll('nav button').forEach(b=>b.classList.toggle('active',b.dataset.go===(scan?'scan':['masters'].includes(id)?'settings':id)));$('pageTitle').textContent=({home:'Cloth O Fit',sample:'Create Sample',barcode:'Barcode Master',library:'Samples',masters:'Sync Centre',settings:'Settings'})[id];$('logo').hidden=id!=='home';$('subtitle').hidden=id!=='home';$('back').hidden=id==='home';$('back').innerHTML=id==='settings'?settingsIcon:backIcon;$('theme').hidden=id==='settings';$('notifications').hidden=true;document.querySelector("main").scrollTop=scan?0:(scrollPositions[id]||0);if(scan)$('scanner').click();if(id==='library')displayRange();if(id==='library'&&db)renderSamples().catch(e=>notice('Samples unavailable: '+e.message));if(id==='home'||id==='masters')status().catch(e=>notice('Storage: '+e.message))}
document.querySelectorAll('[data-go]').forEach(b=>b.onclick=()=>go(b.dataset.go));
document.addEventListener('visibilitychange',()=>{if(!document.hidden)theme()});
try{localStorage.removeItem('atelier.climate');localStorage.removeItem('atelier.forecast');for(const k of Object.keys(localStorage))if(k.startsWith('cloth.scene.'))localStorage.removeItem(k)}catch{}
try{
 const saved=localStorage.getItem('cloth.appearance');
 if(['Light','Dark','Adaptive'].includes(saved))cfg.mode=saved
}catch{}
function theme(){let light=cfg.mode==='Light'||cfg.mode==='Adaptive'&&new Date().getHours()>=6&&new Date().getHours()<18;document.body.classList.toggle('light',light);
 const root=document.documentElement;
 for(const shadow of [tiBar,tiHome])shadow.querySelector('.t0').classList.toggle('dark',!light);
 if(root)root.dataset.appearance=light?'light':'dark';
 const meta=document.querySelector('meta[name=theme-color]');
 const mode=tiHome.querySelector('.mode');
 mode.setAttribute('aria-label',light?'Switch to dark mode':'Switch to light mode');
 mode.innerHTML='<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round">'+(light?'<path d="M21 14A9 9 0 0 1 10 3a9 9 0 1 0 11 11Z"/>':'<circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1 1m12 12 1 1M5 19l1-1M18 6l1-1"/>')+'</svg>';
 const tint=light?'#eef5ff':'#111c31';
 if(meta.content!==tint)meta.content=tint;
 try{if(localStorage.getItem('cloth.appearance')!==cfg.mode)localStorage.setItem('cloth.appearance',cfg.mode)}catch{}}
$('theme').onclick=async()=>{cfg.mode=document.body.classList.contains('light')?'Dark':'Light';$('mode').value=cfg.mode;theme();await store('settings','config',cfg)};
$('mode').onchange=async()=>{cfg.mode=$('mode').value;theme();await store('settings','config',cfg)};
let vendorMaster=null,vendorCatalog=[],catalogSource,catalogItems;
function allVendors(){
 if(catalogSource===vendorMaster&&catalogItems===master)return vendorCatalog;
 const names=new Map()
 function add(x){if(x){const key=vendorKey(x);if(!names.has(key))names.set(key,x)}}
 for(const x of vendorMaster?.names||[])add(x);
 for(const r of master)add(val(r,'vendor'));
 catalogItems=master;catalogSource=vendorMaster;
 vendorCatalog=[...names.values()].sort(new Intl.Collator(undefined,{numeric:true,sensitivity:'base'}).compare);
 return vendorCatalog
}
function vendorKey(x){return x.trim().toLowerCase().replace(/\s+/g,' ')}
function vendorSummary(){
 const available=allVendors().length.toLocaleString();
 return vendorMaster?'Vendor Master · '+vendorMaster.records.toLocaleString()+' records · '+vendorMaster.names.length.toLocaleString()+' unique names'+(vendorMaster.blank?' · '+vendorMaster.blank+' blank names':'')+' · '+available+' available including item vendors':'Item Master only · '+available+' vendors. Refresh or import the Vendor Master.'
}
async function status(){if(!db)return;let allRows=await all('samples'),now=new Date(),rows=$('period').selectedIndex===0?allRows.filter(r=>new Date(r.sample.capturedAt)>=new Date(now.getFullYear(),now.getMonth(),1)):allRows,pending=allRows.filter(r=>!r.synced).length,connected=validConfig(cfg.url,cfg.key),vendors=vendorMaster?.names.length??allVendors().length;
 $('onlineBadge').textContent=!navigator.onLine?'Offline':!connected?'Set up':pending?pending+' pending':'Online';
 $('createLabel').textContent=changed||!$('draftFlag').hidden||await get('settings','form35')?'Continue draft':'Create Sample';daily(allRows);
 const dates=['lastUpload','lastRefresh'].map(k=>{try{return Number(localStorage.getItem(k))}catch{return 0}});
 $('syncDates').textContent=['Last upload','Master refresh'].map((k,i)=>k+' · '+(dates[i]?new Date(dates[i]).toLocaleString():'Not recorded')).join('\n');
 $('syncError').textContent=allRows.filter(r=>r.error&&!r.synced).slice(0,3).map(r=>r.sample.Design+' · '+r.error).join('\n');
 $('vendorInfo').textContent=vendorSummary();$('profileName').textContent=$('greeting').textContent=cfg.name||'Your workspace';$('connection').textContent=connected?'Configured':'Setup required';$('masterStatus').textContent=master.length.toLocaleString();$('totalSamples').textContent=rows.length;$('vendorCount').textContent=vendors;$('pending').textContent=rows.filter(r=>!r.synced).length;$('sampleStatus').textContent=pending?pending+' samples pending sync':'All samples synced';$('masterConnection').textContent=connected?'Connection configured':'Setup required';$('masterPending').textContent=pending+' pending samples';$('noticeSync').textContent=pending?pending+' samples pending sync':'No pending samples'}
function makeField(label,key){const l=el('div',undefined,'field'),i=el('input'),d=el('datalist'),b=el('button',undefined,'field');i.id='f_'+key;i.type='hidden';d.id='l_'+key;b.type='button';b.id='b_'+key;b.setAttribute('aria-haspopup','dialog');b.append(el('small',label+(fields.some(([,k])=>k===key)?' *':'')),el('span','Select'));b.onclick=()=>openFieldPicker(label,key);l.style.display='contents';l.append(i,d,b);return l}
for(const [label,key] of fields)$('fields').append(makeField(label,key));
for(const [label,key] of detailFields)$('details').append(makeField(label,key));
function selected(k){return trim($('f_'+k).value)}
function valuesFor(k){const div=selected('division'),sec=selected('section'),vendor=selected('vendor'),dept=selected('dept');let arr;
if(k==='division')arr=groups.divisions||[];
else if(k==='section')arr=groups.sections?.[div]||[];
else if(k==='vendor'){
 const section=groups.vendor?.[JSON.stringify([div,sec])]||[],byKey=new Map();
 for(const x of [...section,...allVendors()])if(!byKey.has(vendorKey(x)))byKey.set(vendorKey(x),x);
 arr=[...byKey.values()]
}
else if(k==='dept')arr=groups[k]?.[JSON.stringify([div,sec])]||[];
else if(k==='category2'||k==='category4')arr=groups[k]?.[vendor]||[];
else arr=groups[k]?.[JSON.stringify([div,sec,dept])]||[];
return arr}
function paintVariants(){
 for(const key of ['sizes','colors']){
  const button=$(key),value=button.value||'';
  const output=button.querySelector('span');
  if(output)output.textContent=value||'Select';
  if(value)button.classList.remove('missing');
 }
 const output=$('colors').querySelector('span');
 if(!output?.style)return;
 const palette={navy:'#16294a',cream:'#fff5d6',maroon:'#800000',beige:'#ddc9a8'};
 const dots=String($('colors').value||'').toLowerCase().split(',').map(x=>x.trim()).filter(x=>Object.prototype.hasOwnProperty.call(palette,x)||/^(white|black|red|green|grey|pink|blue|orange|yellow|purple|brown)$/.test(x)).slice(0,2);
 output.style.backgroundImage=dots.map((x,i)=>'radial-gradient(circle at '+(9+i*17)+'px 50%, '+(palette[x]||x)+' 5px, #ba9b71 6px, transparent 7px)').join(',')||'none';
 output.style.paddingLeft=dots.length?dots.length*17+2+'px':'';
}
function updateLists(){paintVariants();for(const [label,k] of [...fields,...detailFields]){const b=$('b_'+k);if(selected(k))b.classList.remove('missing');b.querySelector('span').textContent=selected(k)||'Select';b.disabled=k==='section'?!selected('division'):['vendor','dept'].includes(k)?!selected('section'):k==='category2'?!selected('vendor'):detailFields.some(x=>x[1]===k)?!selected('dept'):false}}
function applyField(k,x){
 if(selected(k)===x)return;
 if(['division','section','vendor'].includes(k))$('sizes').value='';
 editDraft();$('f_'+k).value=x;if(k==='division')for(const n of ['section','vendor','category2','dept'])$('f_'+n).value='';if(k==='section')for(const n of ['vendor','category2','dept'])$('f_'+n).value='';if(k==='vendor'){$('f_category2').value='';$('sizes').value=''}updateLists();queueHistory()}
function clearDetails(){reference={};$('compareAmount').textContent='—';clearTimeout(draftTimer);changed=false;historyRev++;clearTimeout(historyTimer);$("duplicate").hidden=true;$("draftFlag").hidden=true;$("comparison").hidden=true;photoToken++;$('dgn').value=$('sizes').value=$('colors').value=$('rate').value=$('photo').value='';for(const [,k] of detailFields)$('f_'+k).value='';photo=thumb='';$('preview').hidden=true;updateLists()}
$('clear').onclick=()=>{if(!confirm('Clear current sample fields? Saved samples are not affected.'))return;for(const [,k] of fields)$('f_'+k).value='';forgetDraft();clearDetails();updateLists()};

// Keep metadata and all pages in one transaction, including on reload.
function itemCache(manifest,pages,backend){
 return new Promise((resolve,reject)=>{
  const writing=!!pages,t=db.transaction('master',writing?'readwrite':'readonly'),s=t.objectStore('master');
  const rows=[],pool=new Map();
  let error,index=0;
  t.onabort=()=>reject(error||t.error||Error('Offline save interrupted'));
  t.oncomplete=()=>resolve(manifest);
  function guard(fn){return event=>{
    try{fn(event.target.result)}catch(e){error=e;t.abort()}
  }}
  function next(){
    if(writing&&cfg.url!==backend)throw Error('Connection changed during save');
    if(index===manifest.pages){
      if(rows.length!==manifest.count)throw Error('Incomplete offline master');
      if(writing)s.put(manifest,'item');
      manifest.rows=rows;
      return
    }
    const n=index++,key=['item-page',n];
    const request=writing?s.put(pages[n],key):s.get(key);
    request.onsuccess=guard(value=>{
      const batch=JSON.parse(writing?pages[n]:value);
      if(writing)pages[n]=null;
      for(const fields of batch){
        const row={};
        for(let i=0;i<manifest.keys.length;i++){
          const key=manifest.keys[i],x=fields[i];
          if(!key||key==='__proto__')continue;
          if(x&&!pool.has(x)&&pool.size<32000)pool.set(x,x);
          row[key]=pool.get(x)||x
        }
        rows.push(row)
      }
      next()
    })
  }
  if(writing){
    s.delete(IDBKeyRange.bound(['item-page'],['item-page',[]])).onsuccess=guard(next)
  }else s.get('item').onsuccess=guard(m=>{
    manifest=m;
    if(m?.pages)next()
  })
 })
}
async function importBlob(blob,meta,kind='item',backend=cfg.url){
 if(!blob.size)throw Error('Master file is empty');
 $('progress').textContent='Importing CSV…';
 const pages=[],worker=new Worker('./master-worker.js?v=8');
 try{
 const result=await new Promise((resolve,reject)=>{
  const timeout=setTimeout(()=>reject(Error('Master indexing timed out')),240000);
  worker.onmessage=e=>{let d=e.data;if(d.page){pages.push(d.page);return}if(d.stage){$('progress').textContent=d.stage+'…';return}clearTimeout(timeout);d.error?reject(Error(d.error)):resolve(d)};
  worker.onerror=e=>{clearTimeout(timeout);reject(Error(e.message||'Could not start master importer'))};
  worker.postMessage(kind==='vendor'?{kind,blob}:blob);
 });
 $('progress').textContent='Saving offline master…';
 worker.terminate();
 if(backend!==cfg.url)throw Error('Connection changed during import');
 if(kind==='vendor'){
  const data={names:result.names,records:result.records,blank:result.blank,meta,backend};
  await store('master','vendor',data);vendorMaster=data;
  updateLists();await status();$('progress').textContent='Vendor Master saved offline';return
 }
 if(!pages.length||!result.keys)throw Error('Importer version changed. Reopen the app and refresh.');
 result.rows=(await itemCache({pages:pages.length,count:result.count,keys:result.keys,groups:result.groups,meta},pages,backend)).rows;
 invalidateChoices();master=result.rows;try{localStorage.setItem("lastRefresh",Date.now())}catch{}groups=result.groups;masterMeta=meta;
 // The previous master and indexes are now unreachable; Safari manages physical reclamation.
 result.rows=null;result.groups=null;
 if(navigator.storage&&navigator.storage.estimate){
   try{const usage=await navigator.storage.estimate();if(Number.isFinite(usage.usage))$('progress').dataset.storageUsage=(usage.usage/1048576).toFixed(1)+' MB total website storage'}catch(_){}
 }
 updateLists();await status();
 $('progress').textContent='Ready · '+master.length.toLocaleString()+' items · '+groups.divisions.length+' divisions'+($('progress').dataset.storageUsage?' · '+$('progress').dataset.storageUsage:'');
 if(!meta)notice('Item Master loaded successfully');
 }finally{worker.terminate()}
}
let pausedImport=false;
try{pausedImport=localStorage.getItem('cloth.indexing')==='yes'}catch{}
let lastMasterCheck=0,nextMasterRetry=0,masterFailures=0;
function checkDailyMaster(){
 if(pausedImport||!db||!draftReady||verifyingQR||busy||!navigator.onLine||!validConfig(cfg.url,cfg.key))return;
 const now=Date.now(),today=new Date(now).setHours(0,0,0,0);
 if(now<nextMasterRetry||(master.length&&lastMasterCheck>=today&&lastMasterCheck<=now))return;
 return refreshMaster(false)
}
async function masterChecked(){
 lastMasterCheck=Date.now();nextMasterRetry=masterFailures=0;
 await store('settings','masterCheckDay',lastMasterCheck).catch(()=>{})
}
// Isolate staging data from the usable masters. The key never contains the access key.
const stageKey=(kind,version,offset)=>['master-part',kind,version,offset];
function stageParts(kind,version,remove=false){
 return new Promise((resolve,reject)=>{
  const t=db.transaction('master','readwrite'),s=t.objectStore('master'),offsets=new Set();
  const range=IDBKeyRange.bound(['master-part',kind],['master-part',kind,[]]);
  const req=s.openKeyCursor(range);
  req.onsuccess=()=>{
   const cursor=req.result;if(!cursor)return;
   const key=cursor.key;
   if(remove?key[2]===version:key[2]!==version)s.delete(key);
   else if(!remove)offsets.add(key[3]);
   cursor.continue();
  };
  t.oncomplete=()=>resolve(offsets);t.onabort=()=>reject(t.error);
 });
}
async function fetchMasterFile(kind,m,backend,session={}){
 const size=Number(m?.size);
 if(!m?.id||!Number.isSafeInteger(size)||size<=0||!m.modified)throw Error('Master file unavailable');
 const cached=kind==='vendor'?vendorMaster?.meta:masterMeta;
 const populated=kind==='vendor'?vendorMaster?.backend===backend&&vendorMaster?.names.length:master.length&&groups.divisions?.length&&(!cached?.backend||cached.backend===backend);
 if(populated&&cached?.id===m.id&&String(cached.modified)===String(m.modified)&&Number(cached.size)===size)return;
 if(size>80*1024*1024)throw Error('Master exceeds web edition limit (80 MB)');
 const version=JSON.stringify([backend,m.id,String(m.modified),size]);
 const partKey=offset=>stageKey(kind,version,offset);
 const saved=await stageParts(kind,version);
 const ensureCurrent=()=>{if(cfg.url!==backend)throw Error('Connection changed')};
 // Retain the original range size across retries, even if capability discovery fails.
 let block=saved.has(-1)?await get('master',partKey(-1)):0;
 if(!Number.isSafeInteger(block)||block<1||block>2097152){
  if(!session.block){
   session.block=262144;
   try{const n=Number((await api({action:'web_master_info'})).chunkSize);
    if(Number.isSafeInteger(n)&&n>=65536)session.block=Math.min(2097152,n)
   }catch(_){}
  }
  block=session.block;
  await store('master',partKey(-1),block);
 }
 let done=0,stop=null,work=0;
 const missing=[];
 for(let n=0;n<size;n+=block){
  if(saved.has(n))done+=Math.min(block,size-n);else missing.push(n)
 }
 const report=action=>{
  const amount=Math.floor(done*100/size)+'% · '+(done/1048576).toFixed(1)+' / '+(size/1048576).toFixed(1)+' MB';
  $('progress').textContent=kind+' master · '+action+' · '+amount;
 };
 report(done?'Resuming':'Downloading');
 async function download(start){
  const end=Math.min(start+block,size),bytes=new Uint8Array(end-start);
  let offset=start;
  while(offset<end){
   ensureCurrent();
   if(!navigator.onLine)throw Error('Offline');
   let r;
   for(let attempt=0;;attempt++){
    try{
     r=await api({action:'web_master',kind,id:m.id,modified:m.modified,offset,limit:block});
     break
    }catch(e){
     if(!navigator.onLine||attempt>=2||/401|403|unauthor|invalid key|changed/i.test(e.message))throw e;
     report('Retrying interrupted part');
     await new Promise(resolve=>setTimeout(resolve,750*2**attempt));
     ensureCurrent();
    }
   }
   ensureCurrent();
   const next=Number(r.next);
   if((r.kind&&r.kind!==kind)||(r.id&&r.id!==m.id)||(r.modified!=null&&String(r.modified)!==String(m.modified))||
      Number(r.offset)!==offset||!Number.isSafeInteger(next)||next<=offset||next>end||Number(r.size)!==size)throw Error('Master changed or range invalid');
   const decoded=atob(r.data);
   if(decoded.length!==next-offset)throw Error('Incomplete download chunk');
   for(let i=0;i<decoded.length;i++)bytes[offset-start+i]=decoded.charCodeAt(i);
   offset=next;
  }
  await store('master',partKey(start),bytes);
  done+=bytes.length;report('Downloading');
 }
 async function lane(){
  while(!stop&&work<missing.length){
   const start=missing[work++];
   try{await download(start)}catch(e){stop=e}
  }
 }
 await Promise.all(Array.from({length:Math.min(2,missing.length)},lane));
 if(stop)throw Error(stop.message+' · '+Math.floor(done*100/size)+'% saved for resume');
 ensureCurrent();report('Preparing');
 // Read in file order regardless of the order in which requests completed.
 const parts=[];
 for(let n=0;n<size;n+=block){
  const bytes=await get('master',partKey(n));
  if(!bytes||bytes.byteLength!==Math.min(block,size-n)){
   await stageParts(kind,version,true);throw Error('Damaged local download. Retry refresh')
  }
  parts.push(new Blob([bytes]))
 }
 const blob=new Blob(parts);
 if(blob.size!==size)throw Error('Incomplete master download');
 ensureCurrent();
 if(kind==='item')try{localStorage.setItem('cloth.indexing','yes')}catch{}
 try{await importBlob(blob,{...m,size,backend},kind,backend)}
 catch(e){if(kind==='item')pausedImport=true;throw e}
 finally{if(kind==='item')try{localStorage.removeItem('cloth.indexing')}catch{}}
 await stageParts(kind,version,true).catch(()=>{});
}
async function refreshMaster(manual=true,verified=null){
 if(busy)return;
 if(!db){notice('Local storage is not ready');return}
 if(!validConfig(cfg.url,cfg.key)){if(manual)notice('Configure backend first');return}
 if(!navigator.onLine){if(manual)notice('Offline — using cached masters');return}
 if(manual){pausedImport=false;try{localStorage.removeItem('cloth.indexing')}catch{}}
 busy=true;$('refresh').disabled=true;
 const backend=cfg.url;
 try{
  $('progress').textContent='Checking both master files…';
  const files=verified||(await api({action:'masters'})).masters;
  const errors=[],session={};
  for(const kind of ['vendor','item']){
   try{await fetchMasterFile(kind,files?.[kind],backend,session)}
   catch(e){errors.push((kind==='vendor'?'Vendor':'Item')+' Master · '+(e?.name==='QuotaExceededError'?'Insufficient storage on this device':e?.message||'Offline storage interrupted'))}
  }
  if(errors.length)throw Error(errors.join(' / '));
  await masterChecked();
  $('progress').textContent='Ready · '+master.length.toLocaleString()+' items · '+vendorMaster.names.length.toLocaleString()+' vendor names';
  if(manual)notice('Both masters are up to date')
 }catch(e){
  $('progress').textContent=(e.name==='QuotaExceededError'?'Insufficient device storage':e.message)+(master.length?' · Cached records remain available.':' · Retry with Refresh when online.');
  const wait=Math.min(900000,10000*2**Math.min(masterFailures++,7));
  nextMasterRetry=Date.now()+wait;
  if(navigator.onLine)setTimeout(checkDailyMaster,wait+50);
  if(manual)notice(e.message)
 }finally{busy=false;$('refresh').disabled=false}
}
$('vendorCsv').onchange=async()=>{
 const input=$('vendorCsv'),file=input.files[0];input.value='';
 if(!file||busy)return;
 busy=true;$('refresh').disabled=true;
 try{await importBlob(file,null,'vendor');notice('Vendor Master loaded')}
 catch(e){$('progress').textContent=e.message;notice(e.message)}
 finally{busy=false;$('refresh').disabled=false}
};
$('csv').onchange=async()=>{if(busy)return;const f=$('csv').files[0];if(!f)return;busy=true;$('refresh').disabled=true;try{await importBlob(f,null)}catch(e){$('progress').textContent='Import failed: '+e.message;notice(e.message)}finally{busy=false;$('refresh').disabled=false;$('csv').value=''}};
$('refresh').onclick=()=>refreshMaster(true);
function photoJPEG(image,max,q){const scale=Math.min(1,max/Math.max(image.width,image.height)),c=document.createElement('canvas');c.width=Math.max(1,Math.round(image.width*scale));c.height=Math.max(1,Math.round(image.height*scale));const x=c.getContext('2d');x.fillStyle='#fff';x.fillRect(0,0,c.width,c.height);x.drawImage(image,0,0,c.width,c.height);return c.toDataURL('image/jpeg',q)}
$('photo').onchange=async()=>{const token=++photoToken,f=$('photo').files[0];photo=thumb='';$('preview').hidden=true;if(!f)return;$('save').disabled=true;let u=URL.createObjectURL(f);try{const i=new Image;i.src=u;await i.decode();if(token!==photoToken)return;let a=photoJPEG(i,1400,.82);if(a.length>2400000)a=photoJPEG(i,1200,.55);if(a.length>2400000)throw Error('Photo too large');photo=a.split(',')[1];thumb=photoJPEG(i,360,.60).split(',')[1];$('preview').src=a;$('preview').hidden=false}catch(e){notice(e.message);$('photo').value=''}finally{URL.revokeObjectURL(u);editDraft();$('save').disabled=false}};
const split=s=>[...new Set(s.split(',').map(trim).filter(Boolean))];

function reviewSample(){
 const dialog=$('reviewSample'),list=$('reviewDetails');
 list.replaceChildren();
 for(const k of ['vendor','dept','division','section','category2']){
  const [label]=fields.find(([,key])=>key===k);
  const row=el('div',undefined,k==='vendor'||k==='dept'?'keyDetail':'');
  row.append(el('small',label),el('strong',selected(k)));list.append(row)
 }
 dialog.returnValue='';
 return new Promise(resolve=>{
  dialog.onclose=()=>{dialog.onclose=null;resolve(dialog.returnValue==='save')};
  dialog.showModal()
 })
}
$('form').onsubmit=async e=>{e.preventDefault();if($('save').disabled||!draftReady)return;
 const required=[...fields.map(([,k])=>[$('b_'+k),selected(k)]),...['dgn','sizes','colors','rate'].map(k=>[$(k),trim($(k).value)])];
 for(const [b,value] of required)b.classList.toggle('missing',!value);
 const first=required.find(([,v])=>!v);
 if(first){const node=first[0];node.scrollIntoView({block:'center'});node.focus();notice('Complete the highlighted fields');return}
 $('save').disabled=true;await flushDraft();committing=true;$('form').inert=true;try{const [division,section,vendor,brand,dept]=fields.map(([,k])=>selected(k)),dgn=trim($('dgn').value),sizes=split($('sizes').value),colors=split($('colors').value),rate=Number($('rate').value);if(![division,section,vendor,brand,dept,dgn].every(Boolean)||!sizes.length||!colors.length||sizes.length>50||colors.length>50||sizes.length*colors.length>200||!$('rate').value||!Number.isFinite(rate)||rate<0)throw Error('Complete required fields and valid rate (max 200 combinations)');if(master.length){for(const k of ['division','section','dept'])if(!valuesFor(k).includes(selected(k)))throw Error('Select '+k+' from Item Master')}const prior=latestQuote(await all('samples'),vendor,dgn);
if(!await reviewSample())return;
if(prior&&!confirm(vendor+' · '+dgn+' is already saved at ₹'+prior.Rate+'. Save another sample?'))return;
const sample={id:crypto.randomUUID(),Division:division,Section:section,Vendor:vendor,Brand:brand,Dept:dept,Category:dept,Design:dgn,category1:dgn,category2:brand,Rate:rate,sizes,colors,capturedAt:new Date().toISOString(),category5:selected('category5'),string_desc1:selected('stringdesc1'),string_desc4:selected('stringdesc4'),string_desc3:selected('stringdesc3')};const record={sample,photo,thumbnail:thumb,synced:false,backend:cfg.url};await saveRecord(record);clearDetails();notice('Sample saved locally');status();sync()}catch(e){notice(e.message)}finally{committing=false;$('form').inert=false;$('save').disabled=false}};
async function sync(){if(verifyingQR||syncing||!navigator.onLine||!validConfig(cfg.url,cfg.key))return;let uploaded=0,started=false;syncing=true;$('sync').disabled=true;try{for(const r of await all('samples')){if(r.synced)continue;if(r.backend&&r.backend!==cfg.url){r.error='Different backend — restore original connection';await store('samples',r.sample.id,r);continue}try{if(!started){started=true;notice('Syncing samples…')}let result=await api({action:'sample',sample:r.sample,photo:r.photo,thumbnail:r.thumbnail});if(result.id!==r.sample.id||result.rows!==r.sample.sizes.length*r.sample.colors.length)throw Error('Incomplete server confirmation');r.synced=true;r.error='';try{localStorage.setItem('lastUpload',Date.now())}catch{}await store('samples',r.sample.id,r);uploaded++}catch(e){r.error=e.message;await store('samples',r.sample.id,r);break}}}finally{if(uploaded)notice(uploaded+(uploaded===1?' sample uploaded':' samples uploaded'));syncing=false;$('sync').disabled=false;status();if(!$('library').hidden)renderSamples()}}
$('sync').onclick=sync;window.addEventListener('online',sync);
let selectedSamples=new Set(),libraryVersion=0,gridView=false;
const dateKey=d=>[d.getFullYear(),String(d.getMonth()+1).padStart(2,'0'),String(d.getDate()).padStart(2,'0')].join('-');
// Border-connected mask. Keep enclosed areas intact and calculate once per edit session.
function pearlMask(){
 onmessage=({data:{pixels:p,w,h}})=>{
 const n=w*h,seen=new Uint8Array(n),queue=new Int32Array(n),border=[];
 for(let i=0;i<w;i++)border.push(i,n-1-i);
 for(let i=1;i<h-1;i++)border.push(i*w,i*w+w-1);
 const ref=[0,1,2].map(k=>border.map(i=>p[i*4+k]).sort((a,b)=>a-b)[border.length>>1]);
 let head=0,end=0;
 function enter(i,j){
  if(seen[i])return;
  let a=i*4,b=j*4,d=0,g=0;
  for(let k=0;k<3;k++){d+=(p[a+k]-ref[k])**2;g+=(p[a+k]-p[b+k])**2}
  if(d>6300||g>780)return;
  seen[i]=1;queue[end++]=i
 }
 for(const i of border)enter(i,i);
 while(head<end){
  const i=queue[head++],x=i%w;
  if(x)enter(i-1,i);if(x<w-1)enter(i+1,i);
  if(i>=w)enter(i-w,i);if(i<n-w)enter(i+w,i)
 }
 if(end<n*.03||end>n*.985){postMessage(null);return}
 let l=w,r=0,t=h,b=0;
 for(let i=0;i<n;i++){
  if(seen[i]){p[i*4+3]=0;continue}
  const x=i%w,y=Math.floor(i/w);
  if(x&&x<w-1&&y&&y<h-1){
   const count=seen[i-1]+seen[i+1]+seen[i-w]+seen[i+w];
   if(count)p[i*4+3]=Math.max(0,255-70*count);
   if(!count){l=Math.min(l,x);r=Math.max(r,x);t=Math.min(t,y);b=Math.max(b,y)}
  }
 }
 postMessage({p,l,r,t,b},[p.buffer])
 }
}
async function openStudio(mode){
 if(!photo||openStudio.active)return;
 openStudio.active=true;
 const token=photoToken,img=new Image(),dlg=document.createElement('dialog');
 let worker,url,frame,mask,bounds;
 function dispose(){cancelAnimationFrame(frame);worker?.terminate();if(url)URL.revokeObjectURL(url);dlg.remove();openStudio.active=false}
 try{
 img.src='data:image/jpeg;base64,'+photo;await img.decode();if(token!==photoToken){dispose();return}
 const w=img.width,h=img.height;
 dlg.id='studio';dlg.innerHTML=`<header><button id="leaveEdit">Cancel</button><b>Photo studio</b><button id="useEdit">Apply</button></header>
 <canvas aria-label="Photo preview. Drag to reposition or pinch to crop."></canvas>
 <div><button id="stepBack">Undo</button><button id="toggleBefore">Before</button><button id="stepNext">Redo</button></div>
 <div><button id="paper">White</button><button id="ink">Black</button><button id="align">Centre</button><button id="original">Reset</button></div>
 <label>Straighten<input type="range" id="tilt" min="-30" max="30" step=".25"></label>
 <label>Crop<input type="range" id="crop" min="100" max="300"></label>
 <label>Perspective<input type="range" id="skew" min="-25" max="25"></label>
 <small role="status">Drag to move · Pinch to crop</small>`;
 document.body.append(dlg);dlg.onclose=dispose;dlg.showModal();
 const canvas=dlg.querySelector('canvas'),msg=dlg.querySelector('small'),initial={tilt:0,crop:100,skew:0,x:0,y:0,bg:''},history=[initial];
 let s={...initial},index=0,before=false;
 const scale=Math.min(1,680/Math.max(w,h));canvas.width=Math.round(w*scale);canvas.height=Math.round(h*scale);
 function paint(c){
  const x=c.getContext('2d');x.save();x.scale(c.width/w,c.height/h);
  if(before){x.drawImage(img,0,0);x.restore();return}
  x.fillStyle=s.bg||'#fff';x.fillRect(0,0,w,h);x.translate(w/2+s.x,h/2+s.y);x.rotate(s.tilt*Math.PI/180);x.scale(s.crop/100,s.crop/100);
  const src=s.bg&&mask?mask:img;
  if(!s.skew)x.drawImage(src,-w/2,-h/2);
  else for(let i=0;i<h;i+=2){const width=w*(1+s.skew/100*(2*i/h-1));x.drawImage(src,0,i,w,2,-width/2,i-h/2,width,2.35)}
  x.restore()
 }
 function draw(){
  cancelAnimationFrame(frame);frame=requestAnimationFrame(()=>paint(canvas));
  for(const k of ['tilt','crop','skew'])$(k).value=s[k];
  $('stepBack').disabled=!index;$('stepNext').disabled=index===history.length-1;
  $('toggleBefore').textContent=before?'After':'Before';
  $('paper').setAttribute('aria-pressed',s.bg==='#fff');$('ink').setAttribute('aria-pressed',s.bg==='#000')
 }
 function save(){before=false;if(JSON.stringify(history[index])!==JSON.stringify(s)){history.splice(++index);history.push({...s});if(index>30){history.shift();index--}}draw()}
 function cut(bg){
  if(mask){s.bg=bg;save();return}
  if(worker)return;
  msg.textContent='Finding edges…';$('useEdit').disabled=true;
  function done(){worker?.terminate();worker=null;$('useEdit').disabled=false;msg.textContent='Try a plain, contrasting background.'}
  try{
   const layer=document.createElement('canvas');layer.width=w;layer.height=h;
   const x=layer.getContext('2d');x.drawImage(img,0,0);
   const pixels=x.getImageData(0,0,w,h).data;
   url=URL.createObjectURL(new Blob(['('+pearlMask.toString()+')()'],{type:'text/javascript'}));worker=new Worker(url);
   worker.onerror=done;worker.onmessage=e=>{
    done();if(!e.data)return;
    bounds=e.data;x.putImageData(new ImageData(bounds.p,w,h),0,0);mask=layer;s.bg=bg;
    msg.textContent='Check edges before applying · Undo to restore';save()
   };worker.postMessage({pixels,w,h},[pixels.buffer])
  }catch{done()}
 }
 $('paper').onclick=()=>cut('#fff');$('ink').onclick=()=>cut('#000');
 $('align').onclick=()=>{if(bounds&&s.bg){const {l,r,t,b}=bounds;s.crop=Math.min(300,Math.max(100,Math.floor(92*Math.min(w/(r-l+1),h/(b-t+1)))));s.x=(w-l-r)*s.crop/200;s.y=(h-t-b)*s.crop/200}else{s.x=s.y=0}save()};
 $('original').onclick=()=>{s={...initial};save()};
 $('stepBack').onclick=()=>{s={...history[--index]};before=false;draw()};
 $('stepNext').onclick=()=>{s={...history[++index]};before=false;draw()};
 $('toggleBefore').onclick=()=>{before=!before;draw()};
 for(const k of ['tilt','crop','skew']){$(k).oninput=()=>{s[k]=Number($(k).value);before=false;draw()};$(k).onchange=save}
 const touches=new Map();let origin;
 function point(){const [a,b=a]=touches.values();return {x:(a.clientX+b.clientX)/2,y:(a.clientY+b.clientY)/2,d:Math.hypot(a.clientX-b.clientX,a.clientY-b.clientY)}}
 canvas.onpointerdown=e=>{canvas.setPointerCapture(e.pointerId);touches.set(e.pointerId,e);origin={...point(),base:{...s}}};
 canvas.onpointermove=e=>{if(!touches.has(e.pointerId))return;touches.set(e.pointerId,e);const p=point(),o=origin;before=false;
  s.x=o.base.x+(p.x-o.x)*w/canvas.clientWidth;s.y=o.base.y+(p.y-o.y)*h/canvas.clientHeight;
  if(o.d)s.crop=Math.min(300,Math.max(100,o.base.crop*p.d/o.d));draw()};
 canvas.onpointerup=canvas.onpointercancel=e=>{touches.delete(e.pointerId);if(touches.size)origin={...point(),base:{...s}};else save()};
 $('leaveEdit').onclick=()=>dlg.close();
 $('useEdit').onclick=()=>{
  if(token!==photoToken){dlg.close();return}
  before=false;const c=document.createElement('canvas');c.width=w;c.height=h;paint(c);
  let jpeg=photoJPEG(c,1400,.85);if(jpeg.length>2400000)jpeg=photoJPEG(c,1200,.6);
  if(jpeg.length>2400000){msg.textContent='Image too large. Try a smaller photo.';return}
  thumb=photoJPEG(c,360,.65).split(',')[1];photo=jpeg.split(',')[1];$('preview').src=jpeg;editDraft();dlg.close()
 };
 draw();if(mode)cut(mode)
 }catch{dispose();notice('Could not open this photo')}
}
$('editPhoto').onclick=()=>openStudio();$('quickWhite').onclick=()=>openStudio('#fff');$('quickBlack').onclick=()=>openStudio('#000');

function libraryMatch(r){
 const s=r.sample,scope=$('libScope').value,day=dateKey(new Date(s.capturedAt));
 if(scope==='Pending'&&r.synced||scope==='Synced'&&!r.synced)return false;
 if($('todayOnly').checked&&!todayRow(r))return false;
 if($('libFrom').value&&day<$('libFrom').value||$('libTo').value&&day>$('libTo').value)return false;
 const text=[s.Design,s.Vendor,s.Brand,s.Dept,s.Category,s.Division,s.Section].join(' ').toLowerCase();
 return trim($('libSearch').value).toLowerCase().split(/\s+/).every(x=>text.includes(x))
}
function displayRange(){
 for(const id of ['libFrom','libTo']){
  const value=$(id).value;
  const [year,month,day]=value.split('-');
  $(id+'Value').textContent=value?day+' '+['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'][Number(month)-1]+' '+year:'Select date'
 }
}
for(const id of ['libFrom','libTo'])$(id).onchange=displayRange;
function libraryOpen(pending=false,period=''){
 $('libScope').value=pending?'Pending':'All';$('libSearch').value='';$('todayOnly').checked=period==='today';
 $('libFrom').value=period==='month'?dateKey(new Date()).slice(0,7)+'-01':'';$('libTo').value='';
 selectedSamples.clear();pageSize=30;go('library')
}
function detailPhoto(data){
 const img=$('bigImage'),dialog=$('photoDialog');
 img.src='data:image/jpeg;base64,'+data;
 dialog.showModal();
 const fingers=new Map();
 let zoom=1,x=0,y=0,last=null,drag=false;
 function draw(){
  const w=img.clientWidth,h=img.clientHeight;
  const ratio=Math.min(w/(img.naturalWidth||w),h/(img.naturalHeight||h));
  const bound=(v,m)=>Math.min(m,Math.max(-m,v));
  x=bound(x,Math.max(0,(img.naturalWidth*ratio*zoom-w)/2));
  y=bound(y,Math.max(0,(img.naturalHeight*ratio*zoom-h)/2));
  img.style.transform='translate3d('+x+'px,'+y+'px,0) scale('+zoom+')';
 }
 function gesture(){
  const [a,b=a]=fingers.values();
  return a?{x:(a.x+b.x)/2-innerWidth/2,y:(a.y+b.y)/2-innerHeight/2,d:Math.max(1,Math.hypot(a.x-b.x,a.y-b.y))}:null;
 }
 img.onpointerdown=e=>{
  if(!fingers.size)drag=false;
  img.setPointerCapture(e.pointerId);
  fingers.set(e.pointerId,{x:e.clientX,y:e.clientY});last=gesture();
  if(fingers.size>1)drag=true;
 };
 img.onpointermove=e=>{
  if(!fingers.has(e.pointerId))return;
  fingers.set(e.pointerId,{x:e.clientX,y:e.clientY});
  const now=gesture();
  if(!drag&&Math.hypot(now.x-last.x,now.y-last.y)<4)return;
  drag=true;
  const next=Math.min(5,Math.max(1,zoom*now.d/last.d));
  x=now.x+(x-last.x)*next/zoom;y=now.y+(y-last.y)*next/zoom;
  zoom=next;last=now;draw();
 };
 img.onpointercancel=img.onpointerup=e=>{fingers.delete(e.pointerId);last=gesture()};
 img.onclick=()=>{if(!drag){zoom=zoom===1?2.2:1;x=y=0;draw()}};
 img.ondragstart=()=>false;
 dialog.onclose=()=>{fingers.clear();img.removeAttribute('src');img.style.transform='';window.removeEventListener('resize',draw)};
 window.addEventListener('resize',draw);draw();
}
$('photoDone').onclick=()=>$('photoDialog').close();
function showSample(r){
 const s=r.sample,body=$('detailBody');body.replaceChildren(el('h2',s.Design));
 if(r.photo){let img=el('img');img.src='data:image/jpeg;base64,'+r.photo;img.alt='Enlarge garment';img.onclick=()=>detailPhoto(r.photo);body.append(img)}
 for(const [key,value] of Object.entries({Vendor:s.Vendor,Brand:s.Brand,Product:s.Dept,Division:s.Division,Section:s.Section,Rate:'₹'+s.Rate,Sizes:s.sizes?.join(', '),Colours:s.colors?.join(', '),Fabric:s.string_desc3,Neck:s.string_desc4,'Style 1':s.category5,'Style 2':s.string_desc1,Date:new Date(s.capturedAt).toLocaleString(),Status:r.synced?'Synced':r.error||'Pending'}))if(value)body.append(el('p',key+' · '+value));
 $('copyRow').onclick=()=>copySample(s);$('sampleDialog').showModal()
}
$('detailDone').onclick=()=>$('sampleDialog').close();
async function copySample(s){
 if(committing||!draftReady||!confirm('Replace the current form with details from '+s.Design+'? The photo and DGN will be blank.'))return;
 $('sampleDialog').close();clearDetails();
 const values={division:s.Division,section:s.Section,vendor:s.Vendor,category2:s.Brand,dept:s.Dept||s.Category,category5:s.category5,stringdesc1:s.string_desc1,stringdesc3:s.string_desc3,stringdesc4:s.string_desc4};
 for(const [k,v] of Object.entries(values))$('f_'+k).value=v||'';
 $('sizes').value=(s.sizes||[]).join(', ');$('colors').value=(s.colors||[]).join(', ');$('rate').value=s.Rate;
 updateLists();editDraft();go('sample');$('dgn').focus()
}
$('duplicateLast').onclick=async()=>{const latest=(await all('samples')).sort((a,b)=>b.sample.capturedAt.localeCompare(a.sample.capturedAt))[0];if(latest)copySample(latest.sample);else notice('No previous sample')};
function selectionLabel(){$('exportPdf').textContent='Photo PDF'+(selectedSamples.size?' · '+selectedSamples.size:'')}
async function renderSamples(){
 const version=++libraryVersion;
 const list=(await all('samples')).filter(libraryMatch).sort((a,b)=>b.sample.capturedAt.localeCompare(a.sample.capturedAt));
 if(version!==libraryVersion)return;
 let frag=document.createDocumentFragment();
 for(const r of list.slice(0,pageSize)){
  let s=r.sample,a=el('article'),b=el('button'),check=el('input');
  check.type='checkbox';check.checked=selectedSamples.has(s.id);check.setAttribute('aria-label','Select '+s.Design);
  check.onchange=()=>{if(check.checked)selectedSamples.add(s.id);else selectedSamples.delete(s.id);selectionLabel()};
  if(r.thumbnail||r.photo){const img=el('img');img.loading='lazy';img.alt=s.Design;img.src='data:image/jpeg;base64,'+(r.thumbnail||r.photo);img.onclick=e=>{e.stopPropagation();detailPhoto(r.photo||r.thumbnail)};b.append(img)}
  const text=el('span');text.append(el('b',s.Design),el('small',[s.Vendor,s.Brand,s.Dept].filter(Boolean).join(' · ')),el('small','₹'+s.Rate+' · '+(r.synced?'Synced':'Pending')+' · '+dateKey(new Date(s.capturedAt))));
  b.append(text);b.onclick=()=>showSample(r);a.append(b,check);frag.append(a)
 }
 if(!list.length)frag.append(el('p','No samples here. Change filters or add a sample.'));
 $('samples').replaceChildren(frag);$('more').hidden=list.length<=pageSize;selectionLabel()
}
let filterTimer;
for(const key of ['libSearch','libScope','libFrom','libTo','todayOnly'])$(key).oninput=()=>{
 if(key==='todayOnly')$('libFrom').value=$('libTo').value='';
 if(key==='libFrom'||key==='libTo')$('todayOnly').checked=false;
 if(key!=='libSearch')displayRange();
 selectedSamples.clear();pageSize=30;clearTimeout(filterTimer);filterTimer=setTimeout(renderSamples,120)
};
$('gridSwitch').onclick=()=>{gridView=!gridView;$('samples').classList.toggle('two',gridView);$('gridSwitch').textContent=gridView?'List':'Grid'};
$('libReset').onclick=()=>libraryOpen();
$('more').onclick=()=>{pageSize+=30;renderSamples()};
let deptFilter='All',resultPage=0;
const garmentGroups={"Shirts": ["shirt"], "Trousers": ["trouser", "pant", "jean", "chino", "legging"], "Jackets": ["jacket", "blazer", "coat"], "Dresses": ["dress", "gown", "frock"], "Kurtas": ["kurt"], "Shorts": ["shorts", "bermuda"], "T-shirts": ["t-shirt", "tshirt", "t shirt", "tee "]};
const categoryText=r=>[r.dept,r.product,r.department,r.description,r.itemname,r.itemdescription].filter(Boolean).join(' ').toLowerCase();
const isGroup=(text,group)=>garmentGroups[group].some(word=>text.includes(word));
function illustration(r){
 const text=categoryText(r);
 for(const [group,key] of [['Jackets','coat'],['Shorts','shorts'],['Trousers','pants'],['Kurtas','kurta'],['Dresses','dress'],['T-shirts','tee'],['Shirts','shirt']])if(isGroup(text,group))return key;
 return 'hanger'
}
$('garmentGroup').onchange=()=>{deptFilter=$('garmentGroup').value;renderSearch()};
$('prevResults').onclick=()=>renderSearch(resultPage-1);
$('nextResults').onclick=()=>renderSearch(resultPage+1);
$('refine').onclick=()=>{$('refinements').hidden=!$('refinements').hidden};
$('find').oninput=()=>{if(recentCodes.includes(barcodeFilters.code)){delete barcodeFilters.code;paintFilters()}renderSearch()};
const itemSheet=document.createElement('dialog');
itemSheet.id='itemSheet';itemSheet.setAttribute('aria-labelledby','itemSheetTitle');document.body.append(itemSheet);
let activeRecord=null;
itemSheet.onclose=()=>{activeRecord=null};
function itemDetails(record,page=0,focusField=null){
 activeRecord=record;
 const entries=Object.entries(record);
 const normalized=new Map(entries.filter(([,v])=>v!=null&&String(v).trim()&&!/^null$/i.test(String(v).trim())).map(e=>[e[0].toLowerCase().replace(/[^a-z0-9]/g,''),e]));
 const promoted=new Set();
 const featured=el('div',undefined,'itemHighlights');
 for(const [label,...aliases] of [
  ['Vendor','vendor','vendorname','supplier','suppliername'],
  ['C2','category2','c2','brand'],
  ['Department','department','dept','product'],
  ['Rate','standardrate','rate','wsp'],
  ['MRP','mrp','maximumretailprice']
 ]){
  const entry=aliases.map(key=>normalized.get(key)).find(Boolean);
  if(entry)promoted.add(entry[0]);
  const value=entry?String(entry[1]).trim():'—';
  const button=el('button');
  button.append(el('small',label),el('b',value));
  button.onclick=()=>itemDetails(record,page,[label,value]);
  featured.append(button)
 }
 const priority=['barcode','itemcode','category1','section','division'];
 const rank=k=>priority.includes(k)?priority.indexOf(k):99;
 const fields=entries.filter(([k,v])=>!promoted.has(k)&&trim(v)&&!(k==='code'&&[record.barcode,record.itemcode].includes(v))).sort(([a],[b])=>rank(a)-rank(b));
 const limit=2*Math.max(1,Math.min(12,Math.floor((innerHeight-266)/46)));
 const pages=Math.max(1,Math.ceil(fields.length/limit));
 page=Math.min(page,pages-1);
 const title=el('strong',focusField?focusField[0]:'Item details');title.id='itemSheetTitle';
 const close=el('button',focusField?'Back':'Close');close.onclick=()=>focusField?itemDetails(record,page):itemSheet.close();
 const top=el('div',undefined,'sheetTop');top.append(title,close);
 const grid=el('div',undefined,'itemGrid');
 if(focusField)grid.append(el('p',focusField[1]));
 else for(const [key,value] of fields.slice(page*limit,(page+1)*limit)){
  const b=el('button'),name=key.replaceAll('_',' ');
  b.append(el('small',name),el('b',value));b.onclick=()=>itemDetails(record,page,[name,value]);grid.append(b)
 }
 itemSheet.replaceChildren(top,...(focusField?[grid]:[featured,grid]));
 if(pages>1&&!focusField){
  const footer=el('div',undefined,'sheetTop'),prev=el('button','Previous'),next=el('button','Next');
  prev.disabled=!page;next.disabled=page+1>=pages;prev.onclick=()=>itemDetails(record,page-1);next.onclick=()=>itemDetails(record,page+1);
  footer.append(prev,el('span',(page+1)+' / '+pages),next);itemSheet.append(footer)
 }
 if(!itemSheet.open)itemSheet.showModal()
}
window.addEventListener('resize',()=>{if(itemSheet.open&&activeRecord)itemDetails(activeRecord)});
function renderSearch(page=0,fromScan=false){
resultPage=Number.isInteger(page)&&page>0?page:0;
$('garmentGroup').value=deptFilter;
$('resultPages').hidden=true;
const term=trim($('find').value).toLowerCase();
const token=++searchToken;setTimeout(async()=>{if(token!==searchToken)return;let matches=[],n=0,skip=resultPage*200;const rows=master,check=criteria('');let end=performance.now()+4;for(const r of rows){if(++n%256===0&&performance.now()>end){await breathe();if(token!==searchToken||rows!==master)return;end=performance.now()+4}if(check(r)&&(!term||Object.values(r).some(v=>String(v).toLowerCase().includes(term)))&&(deptFilter==='All'||isGroup(categoryText(r),deptFilter))){if(skip>0){skip--;continue}matches.push(r);if(matches.length>200)break}}let frag=document.createDocumentFragment();for(const r of matches.slice(0,200)){const a=el('article'),d=el('details'),sum=el('summary'),name=r.itemname||r.description||r.itemdescription||val(r,'dept')||val(r,'category2');
const icon=el('i',undefined,'garment '+illustration(r));icon.setAttribute('aria-hidden','true');sum.append(icon);
const label=el('span');label.append(el('b',val(r,'category1')||r.code),document.createTextNode(name),el('small','▥  '+r.code));
const stock=r.stock??r.currentstock??r.stockqty,known=trim(stock)!==''&&Number.isFinite(Number(stock)),available=Number(stock)>0;
sum.append(label,el('em',known?(available?'In Stock':'Out of Stock'):'•••',known?(available?'available':'empty'):''));d.append(sum);sum.onclick=event=>{event.preventDefault();itemDetails(r)};a.append(d);frag.append(a)}$('results').replaceChildren(frag);if(fromScan&&currentPage==='barcode'){if(matches.length)itemDetails(matches[0]);else{if(itemSheet.open)itemSheet.close();notice('Item not found')}}$('refreshMissing').hidden=matches.length>0;$('resultCount').textContent=!rows.length?'Import or refresh Item Master in Sync Data to see garments.':matches.length?'':'No matching items';
$('resultPages').hidden=!resultPage&&matches.length<=200;
$('prevResults').disabled=!resultPage;$('nextResults').disabled=matches.length<=200;
$('resultRange').textContent=(resultPage*200+1)+'–'+(resultPage*200+Math.min(200,matches.length));
if(page>0||page===0)document.querySelector('main').scrollTop=0;
},60)}
$('connect').onclick=async()=>{if(verifyingQR)return;const u=trim($('url').value),k=trim($('key').value);if(!validConfig(u,k)){notice('Enter a valid Apps Script URL and private access key');return}if(cfg.url&&cfg.url!==u&&(await all('samples')).some(r=>!r.synced)&&!confirm('Pending samples belong to the original connection. Change backend anyway?'))return;try{const r=await fetch(u,{method:'POST',headers:{'Content-Type':'text/plain;charset=UTF-8'},body:JSON.stringify({action:'masters',key:k}),credentials:'omit',redirect:'follow',cache:'no-store'});const data=await r.json();if(!data.ok)throw Error(data.error||'Connection rejected');}catch(e){notice('Connection could not be verified: '+e.message);return}if(cfg.url!==u)vendorMaster=null;Object.assign(cfg,{url:u,key:k,name:trim($('name').value)});await store('settings','config',cfg);notice('Connection saved locally');status();sync();refreshMaster(false)};
let setupFeed=null,setupEpoch=0,setupFrame,verifyingQR=false;
function stopSetup(){
 ++setupEpoch;clearTimeout(setupFrame);setupFeed?.getTracks().forEach(t=>t.stop());setupFeed=null;
 $('qrVideo').srcObject=null;$('qrCamera').hidden=true;
 $('qrCard').hidden=true;$('qrCanvas').width=1;
}
function qrMessage(s){$('qrHelp').textContent=s;notice(s)}
function setupData(raw){
 if(typeof raw!=='string'||raw.length>4096)throw Error();
 const q=JSON.parse(raw);
 if(q?.type!=='cloth-o-fit-setup'||q.version!==1||typeof q.url!=='string'||typeof q.key!=='string'||!validConfig(q.url,q.key))throw Error();
 return {url:q.url,key:q.key}
}
function drawSetup(canvas,config){
 const raw=JSON.stringify({type:'cloth-o-fit-setup',version:1,url:config.url,key:config.key}).replace(/[^\x20-\x7e]/g,ch=>'\\u'+ch.charCodeAt(0).toString(16).padStart(4,'0'));
 setupData(raw);
 const code=qrcode(0,'M');code.addData(raw,'Byte');code.make();
 const n=code.getModuleCount(),step=Math.max(4,Math.floor(820/(n+8))),w=(n+8)*step;
 canvas.width=canvas.height=w;const c=canvas.getContext('2d');
 c.fillStyle='#fff';c.fillRect(0,0,w,w);c.fillStyle='#000';
 for(let y=0;y<n;y++)for(let x=0;x<n;x++)if(code.isDark(y,x))c.fillRect((x+4)*step,(y+4)*step,step,step);
 if(jsQR(c.getImageData(0,0,w,w).data,w,w,{inversionAttempts:'dontInvert'})?.data!==raw)throw Error();
}
const publicAppLink='https://musicbirth0.github.io/Garments-App/';
$('shareApp').onclick=async()=>{
 const fallback=$('publicLink');fallback.hidden=true;
 if(navigator.share){
  try{await navigator.share({title:'Cloth O Fit',text:'Get Cloth O Fit for Android and iPhone',url:publicAppLink});return}
  catch(e){if(e.name==='AbortError')return}
 }
 try{await navigator.clipboard.writeText(publicAppLink);notice('App link copied')}
 catch{fallback.value=publicAppLink;fallback.hidden=false;fallback.focus();fallback.select()}
};
$('qrShow').onclick=()=>{
 stopSetup();
 if(!validConfig(cfg.url,cfg.key))return qrMessage('Save a connection first.');
 if(!confirm('This QR contains your private access key. Show it only to authorised staff.'))return;
 try{drawSetup($('qrCanvas'),cfg);$('qrCard').hidden=false;$('qrHelp').textContent='On the new phone open Settings → Device setup → Scan setup QR.'}
 catch{stopSetup();qrMessage('Could not verify the setup QR. Check your saved connection.')}
};
async function activateQR(raw){
 let next;
 try{next=setupData(raw)}catch{qrMessage('Use Show setup QR on your connected phone. Product codes and download links cannot connect.');return}
 if(verifyingQR||busy||syncing)return qrMessage('Wait for sync to finish and scan again.');
 if(!navigator.onLine)return qrMessage('Connect to the internet and scan again.');
 const changed=cfg.url&&next.url!==cfg.url;
 if(changed&&!confirm('Switch Drive connections? Only accept a QR from a trusted phone. Future samples will use this connection.'))return;
 verifyingQR=true;
 const prev=cfg.url;
 try{
  if(changed&&(await all('samples')).some(r=>!r.synced))return qrMessage('Sync pending samples before switching connections.');
  qrMessage('Checking Drive connection…');
  const files=(await api({action:'masters'},next)).masters,m=files?.item;
  if(!m?.id||!(m.size>0)||!m.modified||prev!==cfg.url||busy||syncing)throw Error();
  await store('settings','config',{...cfg,...next});
  if(cfg.url!==next.url)vendorMaster=null;Object.assign(cfg,next);$('url').value=next.url;$('key').value=next.key;
  $('qrHelp').textContent='Connection verified';go('masters');notice('Connected · Loading master data');
  await refreshMaster(true,files);await status()
 }catch{qrMessage('Could not verify connection or load master data. Check your network and saved setup.')}
 finally{verifyingQR=false}
}
const qrBuffer=document.createElement('canvas');
function decodeSetupFrame(src,max){
 const w=src.videoWidth||src.naturalWidth||src.width,h=src.videoHeight||src.naturalHeight||src.height;
 if(!w||!h)return '';
 const scale=Math.min(1,max/Math.max(w,h)),x=Math.round(w*scale),y=Math.round(h*scale);
 if(qrBuffer.width!==x||qrBuffer.height!==y){qrBuffer.width=x;qrBuffer.height=y}
 const c=qrBuffer.getContext('2d',{willReadFrequently:true});c.drawImage(src,0,0,x,y);
 return jsQR(c.getImageData(0,0,x,y).data,x,y,{inversionAttempts:'dontInvert'})?.data||''
}
$('qrStart').onclick=async()=>{
 stopSetup();const token=setupEpoch,v=$('qrVideo');
 $('qrCamera').hidden=false;v.hidden=true;
 $('qrHint').textContent='Centre the setup QR in the camera or import a saved image.';
 $('qrCamera').scrollIntoView({block:'nearest'});
 try{
  const feed=await navigator.mediaDevices.getUserMedia({audio:false,video:{facingMode:{ideal:'environment'},width:{ideal:1280},height:{ideal:960}}});
  if(token!==setupEpoch){feed.getTracks().forEach(t=>t.stop());return}
  setupFeed=feed;v.hidden=false;v.srcObject=feed;await v.play();
  if(token!==setupEpoch)return;
  $('qrCamera').scrollIntoView({block:'nearest'});
  $('qrHelp').textContent='Centre the complete setup QR in the camera.';
  function tick(){
   if(token!==setupEpoch)return;
   try{const raw=v.readyState>=2&&decodeSetupFrame(v,960);if(raw){stopSetup();activateQR(raw);return}}
   catch{stopSetup();$('qrCamera').hidden=false;v.hidden=true;$('qrHint').textContent='Camera unavailable. Import a saved setup QR below.';return}
   setupFrame=setTimeout(tick,220)
  }
  tick()
 }catch{if(token===setupEpoch){stopSetup();$('qrCamera').hidden=false;v.hidden=true;$('qrHint').textContent='Camera unavailable. Import a saved setup QR below.'}}
};
$('qr').onchange=async()=>{
 stopSetup();const token=setupEpoch,f=$('qr').files[0];$('qr').value='';if(!f)return;
 const url=URL.createObjectURL(f);
 try{const img=new Image();img.src=url;await img.decode();if(token!==setupEpoch)return;
 const raw=decodeSetupFrame(img,1800);if(!raw)throw Error();await activateQR(raw)}
 catch{qrMessage('No QR found. Choose a clear image of the whole QR.')}
 finally{URL.revokeObjectURL(url)}
};
$('qrStop').onclick=$('qrHide').onclick=stopSetup;

document.addEventListener('visibilitychange',()=>{if(document.hidden)stopSetup()});


const barcodeFilters={};let pickerState=null;
function openPicker(title,values,selectedValues,multi,custom,apply){
 if(currentPage==='sample'){
  document.activeElement?.blur();
  $('form').inert=true;
 }
 $('facetClear').hidden=true;pickerState={values:[...new Set(values.filter(Boolean))],chosen:new Set(selectedValues),multi,custom,apply};$('pickerTitle').textContent='Select '+title;$('pickerQuery').value='';$('picker').hidden=false;$('pickerApply').hidden=!multi;document.body.style.overflow='hidden';renderPicker()}
function closePicker(){
 if(currentPage==='sample'&&!committing)$('form').inert=false;
 $('pickerList').onscroll=null;$('pickerList').replaceChildren();$('pickerAdd').replaceChildren();$('picker').hidden=true;document.body.style.overflow='';document.activeElement?.blur();pickerState=null}
async function renderPicker(){let p=pickerState;if(!p||p.loading)return;
 const raw=trim($('pickerQuery').value),q=raw.toLowerCase();
 const id=p.queryId=(p.queryId||0)+1;
 let matches=p.values;
 if(q){
  matches=[];let end=performance.now()+4;
  for(let i=0;i<p.values.length;i++){
   if(p.values[i].toLowerCase().includes(q))matches.push(p.values[i]);
   if((i&511)===511&&performance.now()>end){
    await breathe();
    if(p!==pickerState||id!==p.queryId||trim($('pickerQuery').value)!==raw)return;
    end=performance.now()+4
   }
  }
 }
 $('pickerCount').textContent=matches.length.toLocaleString()+' options';const list=$('pickerList');list.replaceChildren();list.scrollTop=0;
 let offset=0;
 function more(){
 let f=document.createDocumentFragment();for(const x of matches.slice(offset,offset+48)){const b=el('button',x);b.type='button';if(p.multi)b.append(el('span',p.chosen.has(x)?'✓':'○'));b.onclick=()=>{if(p!==pickerState||p.queryId!==id)return;if(p.multi){p.chosen.has(x)?p.chosen.delete(x):p.chosen.add(x);b.lastElementChild.textContent=p.chosen.has(x)?'✓':'○';$('pickerApply').textContent='Apply ('+p.chosen.size+')'}else{p.apply(x);closePicker()}};f.append(b)}
 if(offset===0)list.replaceChildren(f);else list.append(f);offset+=48;
 if(offset<matches.length){
  const next=el('button','Show more · '+(matches.length-offset).toLocaleString()+' remaining');next.type='button';
  next.onclick=()=>{next.remove();more()};
  list.append(next);list.onscroll=()=>{if(list.scrollTop+list.clientHeight>=list.scrollHeight-80)next.click()}
 }else list.onscroll=null
 }
 more();$('pickerAdd').replaceChildren();if(p.custom&&raw&&raw.length<=200&&!matches.some(x=>x.toLowerCase()===q)){const b=el('button','Add new: '+raw);b.type='button';b.onclick=()=>{if(p.multi){p.values.push(raw);p.chosen.add(raw);$('pickerQuery').value='';renderPicker()}else{p.apply(raw);closePicker()}};$('pickerAdd').append(b)}$('pickerApply').textContent='Apply ('+p.chosen.size+')'}
let pickerFrame=0; $('pickerQuery').oninput=()=>{cancelAnimationFrame(pickerFrame);pickerFrame=requestAnimationFrame(renderPicker)};$('pickerClose').onclick=closePicker;$('picker').onclick=e=>{if(e.target===$('picker'))closePicker()};$('pickerApply').onclick=()=>{if(pickerState?.multi){pickerState.apply([...pickerState.chosen]);closePicker()}};
function openFieldPicker(label,k){
 const custom=!['division','section','dept'].includes(k),options=valuesFor(k);
 let recent=[];try{recent=JSON.parse(localStorage.getItem('recent_'+k)||'[]').filter(x=>options.includes(x))}catch{}
 openPicker(label,[...recent,...options],[selected(k)],false,custom,x=>{
  applyField(k,x);try{localStorage.setItem('recent_'+k,JSON.stringify([...new Set([x,...recent])].slice(0,5)))}catch{}
 })
}
function variantButton(key,title,choices){
 const button=$(key);
 button.onclick=()=>{
  const selected=split(button.value);
  openPicker(title,[...choices(),...selected],selected,true,true,values=>{
   button.value=values.join(', ');paintVariants();editDraft()
  })
 }
}
variantButton('sizes','Size',()=>valuesFor('category4'));
variantButton('colors','Colour',()=>['Black','White','Blue','Red','Green','Grey','Pink','Yellow','Beige','Brown','Navy','Maroon','Orange','Purple','Cream','Multicolour']);
// Keep the control under the finger while Safari dismisses the software keyboard.
$('entryGrid').addEventListener('pointerdown',event=>{
 if(event.target.closest('button.field')&&document.activeElement?.matches('#dgn,#rate'))event.preventDefault()
});
$('photoTile').onclick=()=>{if(photo){detailPhoto(photo);return}else $('photo').click()};$('removePhoto').onclick=()=>{if(photo&&confirm('Remove current photo?')){photoToken++;photo=thumb='';$('photo').value='';$('preview').hidden=true;editDraft()}};
function paintFilters(){for(const k of ['code','category1','category2','mrp'])$('filter_'+k).textContent=barcodeFilters[k]||'Select / search'}
let filterRequest=0,facetRows=null;
const facets=new Map(),numberOrder=new Intl.Collator(undefined,{numeric:true});
function invalidateChoices(){
 facets.clear();facetRows=null;
 if(pickerState?.facet)closePicker()
}
function criteria(except){
 const pairs=Object.entries(barcodeFilters).filter(([k])=>k!==except).map(([k,v])=>[k,v.toLowerCase(),v]);
 return r=>{
  for(let i=0;i<pairs.length;i++){
   const [k,lower,v]=pairs[i];
   if(val(r,k).toLowerCase()!==lower&&!(k==='code'&&trim(r.itemcode)===v))return false
  }
  return true
 }
}
// Yield between bounded batches, including on Safari where nested timers are clamped.
const breathe=(()=>{
 if(typeof MessageChannel==='undefined')return ()=>new Promise(resolve=>setTimeout(resolve,0));
 const channel=new MessageChannel(),queue=[];
 channel.port1.onmessage=()=>queue.shift()();
 channel.port1.unref?.();channel.port2.unref?.();
 return ()=>new Promise(resolve=>{queue.push(resolve);channel.port2.postMessage(0)})
})();
async function sortedChoices(set,rows){
 let a=Array.from(set);
 if(a.length<=2048)return a.sort(numberOrder.compare);
 const digits=/^[0-9]+$/,len=a[0].length;
 let fixed=true;
 for(let i=0;i<a.length;i++){
  if(a[i].length!==len||!digits.test(a[i])){fixed=false;break}
  if(i%16384===16383)await breathe()
 }
 const compare=fixed?((a,b)=>a===b?0:a<b?-1:1):numberOrder.compare;
 let end=performance.now()+4;
 const size=1024;
 for(let i=0;i<a.length;i+=size){
  const run=a.slice(i,i+size).sort(compare);
  for(let j=0;j<run.length;j++)a[i+j]=run[j];
  if(performance.now()>end){await breathe();if(rows!==master)return [];end=performance.now()+4}
 }
 let dst=new Array(a.length);
 for(let span=size;span<a.length;span*=2){
  for(let l=0;l<a.length;l+=2*span){
   let i=l,j=Math.min(l+span,a.length),mid=j,hi=Math.min(l+2*span,a.length);
   if(j===hi||compare(a[mid-1],a[j])<=0){for(let t=l;t<hi;t++)dst[t]=a[t]}
   else for(let t=l;t<hi;t++){
    dst[t]=j===hi||(i<mid&&compare(a[i],a[j])<=0)?a[i++]:a[j++];
    if((t&1023)===0&&performance.now()>end){await breathe();if(rows!==master)return [];end=performance.now()+4}
   }
   if(performance.now()>end){await breathe();if(rows!==master)return [];end=performance.now()+4}
  }
  const tmp=a;a=dst;dst=tmp
 }
 return a
}
function choicesFor(k){
 const rows=master;
 if(rows!==facetRows){facets.clear();facetRows=rows}
 const key=JSON.stringify([k,...Object.entries(barcodeFilters).filter(([field])=>field!==k).sort()]);
 if(facets.has(key))return facets.get(key);
 const check=criteria(k);
 const work=(async()=>{
  const set=new Set();
  let end=performance.now()+4;
  for(let i=0;i<rows.length;i++){
   const r=rows[i];
   if(check(r)){
    const v=val(r,k);if(v)set.add(v);
    if(k==='code'&&trim(r.itemcode))set.add(trim(r.itemcode))
   }
   if((i&255)===255&&performance.now()>end){
    await breathe();if(rows!==master)return [];end=performance.now()+4
   }
  }
  return sortedChoices(set,rows)
 })();
 if(facets.size>=6)facets.delete(facets.keys().next().value);
 facets.set(key,work);return work
}
async function warmChoices(){
 const rows=master;
 for(const k of ['category2','mrp','category1','code']){
  await breathe();
  if(rows!==master||currentPage!=='barcode'||Object.keys(barcodeFilters).length)return;
  await choicesFor(k)
 }
}
document.querySelectorAll('[data-filter]').forEach(b=>b.onclick=async()=>{
 const k=b.dataset.filter,rows=master,token=++filterRequest;
 openPicker(b.querySelector('small').textContent,[],[barcodeFilters[k]],false,k==='code',x=>{barcodeFilters[k]=x;paintFilters();renderSearch()});
 const p=pickerState;p.facet=true;p.loading=true;
 $('facetClear').hidden=false;
 $('facetClear').onclick=()=>{
  if(pickerState!==p)return;
  ++filterRequest;delete barcodeFilters[k];closePicker();paintFilters();renderSearch()
 };
 $('pickerCount').textContent='Loading options…';
 const options=await choicesFor(k);
 if(p!==pickerState||rows!==master||token!==filterRequest)return;
 p.values=options;p.loading=false;renderPicker()
});
$('clearFilters').onclick=()=>{$('find').value='';deptFilter='All';++filterRequest;for(const k of Object.keys(barcodeFilters))delete barcodeFilters[k];paintFilters();renderSearch()};$('lookup').onclick=renderSearch;
// Standards-based scan lines for browsers without native barcode detection.
const bars128='212222 222122 222221 121223 121322 131222 122213 122312 132212 221213 221312 231212 112232 122132 122231 113222 123122 123221 223211 221132 221231 213212 223112 312131 311222 321122 321221 312212 322112 322211 212123 212321 232121 111323 131123 131321 112313 132113 132311 211313 231113 231311 112133 112331 132131 113123 113321 133121 313121 211331 231131 213113 213311 213131 311123 311321 331121 312113 312311 332111 314111 221411 431111 111224 111422 121124 121421 141122 141221 112214 112412 122114 122411 142112 142211 241211 221114 413111 241112 134111 111242 121142 121241 114212 124112 124211 411212 421112 421211 212141 214121 412121 111143 111341 131141 114113 114311 411113 411311 113141 114131 311141 411131 211412 211214 211232 2331112'.split(' ');
const digitL='3211 2221 2122 1411 1132 1231 1114 1312 1213 3112'.split(' ');
const parity13=['LLLLLL','LLGLGG','LLGGLG','LLGGGL','LGLLGG','LGGLLG','LGGGLL','LGLGLG','LGLGGL','LGGLGL'];
function widths(run,i,count,modules){
 if(i+count>run.length)return '';
 let sum=0;for(let j=0;j<count;j++)sum+=run[i+j];
 const scale=sum/modules;if(scale<.85)return '';
 let word='',n=0;
 for(let j=0;j<count;j++){const x=run[i+j]/scale,a=Math.round(x);if(a<1||a>4||Math.abs(a-x)>.48)return '';word+=a;n+=a}
 return n===modules?word:'';
}
function linear128(run,i){
 const first=bars128.indexOf(widths(run,i,6,11));if(first<103||first>105)return '';
 let data=[],sum=first;
 for(i+=6;i+6<run.length&&data.length<100;i+=6){
  const code=bars128.indexOf(widths(run,i,6,11));
  if(code<0){
   if(widths(run,i,7,13)!==bars128[106]||data.length<2)return '';
   const check=data.pop();data.forEach((n,j)=>sum+=(j+1)*n);if(sum%103!==check)return '';
   let set=first-103,text='';
   for(const n of data){
    if(set===2&&n<100)text+=String(n).padStart(2,'0');
    else if(n<96)text+=String.fromCharCode(set===0&&n>=64?n-64:n+32);
    else if(n===99)set=2;else if(n===100)set=1;else if(n===101)set=0;else if(n!==102)return '';
   }
   return text;
  }
  data.push(code);
 }
 return '';
}
function linearEAN(run,i,half){
 if(widths(run,i,3,3)!=='111')return '';
 i+=3;let digits='',parity='';
 for(let j=0;j<2*half;j++){
  if(j===half){if(widths(run,i,5,5)!=='11111')return '';i+=5}
  const word=widths(run,i,4,7);i+=4;let d=digitL.indexOf(word);
  if(d<0&&j<half&&half===6){d=digitL.indexOf([...word].reverse().join(''));parity+='G'}else if(j<half)parity+='L';
  if(d<0)return '';digits+=d;
 }
 if(widths(run,i,3,3)!=='111')return '';
 if(half===6){const leading=parity13.indexOf(parity);if(leading<0)return '';digits=leading+digits}
 return [...digits].reverse().reduce((s,x,n)=>s+Number(x)*(n%2?3:1),0)%10===0?digits:'';
}
function decodeBars(run){
 for(let i=0;i+18<run.length;i+=2){
  if(i&&run[i-1]<5)continue;
  const code=linear128(run,i)||linearEAN(run,i,6)||linearEAN(run,i,4);
  if(code)return code;
 }
 return '';
}
function readLine(p){
 let lo=255,hi=0;
 for(let i=0;i<p.length;i+=4){lo=Math.min(lo,p[i+1]);hi=Math.max(hi,p[i+1])}
 if(hi-lo<48)return '';
 const t=(hi+lo)/2,r=[];let black=false;
 for(let i=0;i<p.length;i+=4){const b=p[i+1]<t;if(black!==b){r.push(1);black=b}else if(r.length)r[r.length-1]++}
 if(!black)r.pop();
 return decodeBars(r)||decodeBars(r.reverse());
}
const scanCanvas=document.createElement('canvas');
function fallbackRead(src){
 const w=src.videoWidth||src.width,h=src.videoHeight||src.height;if(!w||!h)return '';
 const width=Math.min(w,1600);if(scanCanvas.width!==width){scanCanvas.width=width;scanCanvas.height=1}
 const c=scanCanvas.getContext('2d',{willReadFrequently:true});
 for(const at of [.5,.43,.57,.35,.65]){
  c.drawImage(src,0,Math.floor(h*at),w,1,0,0,width,1);
  const code=readLine(c.getImageData(0,0,width,1).data);if(code)return code;
 }
 return '';
}
let stream=null,scanSession=0,scanTimer,detector=null,lastSeen=0,lastCode='',recentCodes=[];
let audioCtx,torchOn=false;
$('beep').onchange=()=>{try{audioCtx??=new (window.AudioContext||window.webkitAudioContext)();audioCtx.resume()}catch{notice('Sound unavailable')}};
$('torch').onclick=async()=>{try{await stream.getVideoTracks()[0].applyConstraints({advanced:[{torch:!torchOn}]});torchOn=!torchOn;$('torch').textContent=torchOn?'Light off':'Flashlight'}catch{notice('Flashlight unavailable')}};
$('refreshMissing').onclick=()=>refreshMaster(true);
function stopLive(){
 torchOn=false;$('torch').hidden=true;$('torch').textContent='Flashlight';
 ++scanSession;clearTimeout(scanTimer);
 stream?.getTracks().forEach(track=>track.stop());stream=null;
 $('liveVideo').srcObject=null;$('liveCamera').hidden=true;
}
function useCode(code){
 for(const key of Object.keys(barcodeFilters))delete barcodeFilters[key];
 $('find').value='';deptFilter='All';barcodeFilters.code=code;paintFilters();renderSearch(0,true);
 $('lastRead').textContent='Latest · '+code;
 recentCodes=[code,...recentCodes.filter(v=>v!==code)].slice(0,30);
 $('scanHistory').replaceChildren(...recentCodes.map(v=>{const b=el('button',v);b.onclick=()=>useCode(v);return b}));
}
async function readCode(src){
 if(detector){try{const result=await detector.detect(src);if(result.length)return result[0].rawValue.includes("cloth-o-fit-setup")?"":result[0].rawValue}catch{detector=null}}
 return fallbackRead(src);
}
async function startLive(){
 stopLive();const id=scanSession;lastCode='';$('lastRead').textContent='Center the barcode across the line';
 try{detector=new BarcodeDetector()}catch{detector=null}
 try{
  const feed=await navigator.mediaDevices.getUserMedia({video:{facingMode:{ideal:'environment'},width:{ideal:1280}},audio:false});
  if(id!==scanSession){feed.getTracks().forEach(track=>track.stop());return}
  stream=feed;$('torch').hidden=!feed.getVideoTracks()[0].getCapabilities?.()?.torch;const video=$('liveVideo');$('liveCamera').hidden=false;video.srcObject=stream;await video.play();
  async function step(){
   if(id!==scanSession)return;
   let code='';try{if(video.readyState>=2)code=await readCode(video)}catch{}
   if(id!==scanSession)return;
   if(code){
    const now=Date.now();
    if(code!==lastCode||now-lastSeen>1800){
     lastCode=code;useCode(code);
    if($('buzz').checked)navigator.vibrate?.(40);
    if($('beep').checked&&audioCtx){const o=audioCtx.createOscillator(),g=audioCtx.createGain();g.gain.value=.05;o.connect(g).connect(audioCtx.destination);o.start();o.stop(audioCtx.currentTime+.09)}
     if(!$('multiScan').checked){stopLive();return}
    }
    lastSeen=now;
   }
   scanTimer=setTimeout(step,180);
  }
  step()
 }catch{if(id===scanSession){stopLive();notice('Live camera unavailable. Choose an image or type the barcode.')}}
}
$('scanner').onclick=startLive;
$('stopLive').onclick=stopLive;
$('fromFile').onclick=()=>{stopLive();$('scanImage').click()};
$('scanImage').onchange=async()=>{
 const f=$('scanImage').files[0];if(!f)return;
 const url=URL.createObjectURL(f);
 try{
  const img=new Image;img.src=url;await img.decode();
  try{detector=new BarcodeDetector()}catch{detector=null}
  const code=await readCode(img);if(!code)throw Error('No readable barcode');useCode(code);
 }catch(e){notice(e.message)}finally{URL.revokeObjectURL(url);$('scanImage').value=''}
};
$('back').onclick=()=>go(trail.pop()||'home',true);$('bell').onclick=()=>{$('notifications').hidden=!$('notifications').hidden};$('headerRefresh').onclick=()=>{$('refresh').click();go('masters')};$('masterSync').onclick=sync;$('checkWebUpdate').onclick=async()=>{try{const r=await navigator.serviceWorker?.getRegistration();await r?.update();const response=await fetch('../update.json?t='+Date.now(),{cache:'no-store'});if(!response.ok)throw Error('Version unavailable');const release=await response.json();if(!Number.isInteger(release.versionCode))throw Error('Invalid version');if(release.versionCode>85){notice('New version '+release.versionName+' available. Save your work and reopen the app.')}else{notice('Cloth O Fit 4.5.2 is up to date')}}catch(e){notice('Update unavailable offline')}};
function clock(){let n=new Date,h=n.getHours();$('clock').textContent=n.toLocaleTimeString([], {hour:'numeric',minute:'2-digit'});$('today').textContent=n.toLocaleDateString([],{weekday:'long',day:'numeric',month:'short'});$('salute').textContent=h<12?'Good morning,':h<17?'Good afternoon,':'Good evening,'}clock();setInterval(clock,30000);
// Native button clicks remain the primary navigation mechanism.
// Capture only after an intentional horizontal drag; never capture an ordinary tap.
const ribbon=tiBar.querySelector('nav');let drag=false,startX=0,startY=0,hover=null,activePointer=null,suppressClick=false;
function ribbonAt(x){const r=ribbon.getBoundingClientRect(),bs=[...ribbon.querySelectorAll('button')];return bs[Math.max(0,Math.min(4,Math.floor((x-r.left)/r.width*5)))]}
ribbon.addEventListener('pointerdown',e=>{if(e.button!==0)return;activePointer=e.pointerId;startX=e.clientX;startY=e.clientY;drag=false;suppressClick=false;hover=null});
ribbon.addEventListener('pointermove',e=>{if(activePointer!==e.pointerId)return;if(!drag&&Math.abs(e.clientX-startX)>10&&Math.abs(e.clientX-startX)>Math.abs(e.clientY-startY)){drag=true;try{ribbon.setPointerCapture(e.pointerId)}catch(_){}}
if(drag){if(hover)hover.classList.remove('hover');hover=ribbonAt(e.clientX);hover.classList.add('hover')}});
function finishRibbon(e,cancel){if(activePointer!==e.pointerId)return;activePointer=null;if(hover)hover.classList.remove('hover');hover=null;if(drag&&!cancel){suppressClick=true;go(ribbonAt(e.clientX).dataset.go);setTimeout(()=>suppressClick=false,350)}drag=false}
ribbon.addEventListener('pointerup',e=>finishRibbon(e,false));ribbon.addEventListener('pointercancel',e=>finishRibbon(e,true));
ribbon.addEventListener('click',e=>{if(suppressClick){e.preventDefault();e.stopImmediatePropagation();suppressClick=false}},true);
function welcome(){
 if(matchMedia('(prefers-reduced-motion: reduce)').matches)return;
 document.body.classList.add('threadLaunch');
 setTimeout(()=>document.body.classList.remove('threadLaunch'),600)
}

// Local draft, purchase references and sample history
const clean=v=>trim(v).replace(/\s+/g,' ').toLowerCase();
const pairKey=(vendor,design)=>JSON.stringify([clean(vendor),clean(design)]);
const todayRow=r=>new Date(r.sample.capturedAt).toDateString()===new Date().toDateString();
const formKeys=[...fields,...detailFields].map(([,k])=>'f_'+k).concat(['dgn','sizes','colors','rate']);
let draftTimer,historyTimer,historyRev=0,draftReady=false,changed=false,committing=false;
function editDraft(){
 if(!draftReady||committing)return;
 changed=true;clearTimeout(draftTimer);draftTimer=setTimeout(flushDraft,240);
}
async function flushDraft(){
 if(!changed||!draftReady||committing)return;
 changed=false;
 const values=Object.fromEntries(formKeys.map(k=>[k,$(k).value]));
 try{await store('settings','form35',{values,photo,thumb})}catch(e){changed=true;notice('Draft not saved. Check available storage.')}
}
async function loadDraft(){
 const d=await get('settings','form35');
 if(d?.values){
  for(const k of formKeys)$(k).value=d.values[k]||'';
  photo=d.photo||'';thumb=d.thumb||'';
  if(photo){$('preview').src='data:image/jpeg;base64,'+photo;$('preview').hidden=false}
  $('draftFlag').hidden=false;updateLists();queueHistory();
 }
 draftReady=true;
}
function forgetDraft(){
 changed=false;clearTimeout(draftTimer);$('draftFlag').hidden=true;
 if(db)store('settings','form35',null).catch(()=>notice('Unable to clear local draft'));
}
function saveRecord(record){
 return new Promise((resolve,reject)=>{
  const tx=db.transaction(['samples','settings'],'readwrite');
  tx.objectStore('samples').add(record,record.sample.id);
  tx.objectStore('settings').delete('form35');
  tx.oncomplete=resolve;tx.onabort=()=>reject(tx.error||Error('Storage unavailable'));
 });
}
function latestQuote(rows,v,d){
 const target=pairKey(v,d);let last=null;
 for(const {sample:s} of rows)if(pairKey(s.Vendor,s.Design)===target&&(!last||s.capturedAt>last.capturedAt))last=s;
 return last;
}
async function previousPaid(v,d,rev){
 const fixed=await get('settings','paid.v1.'+pairKey(v,d));
 if(fixed)return {rate:Number(fixed),source:'entered locally'};
 const rates=new Set(),targetDgn=clean(d),targetVendor=clean(v);let i=0;
 for(const r of master){
  if(++i%1800===0){await new Promise(resolve=>setTimeout(resolve,0));if(rev!==historyRev)return {}}
  if(clean(r.category1||r.dgnno||r.designno||r.design)!==targetDgn||clean(val(r,'vendor'))!==targetVendor)continue;
  const raw=trim(r.lastpurchaserate||r.previouspurchaserate||r.purchaserate||r.lastpurchaseprice).replace(/[,₹]/g,'').trim();
  if(/^\d+(\.\d+)?$/.test(raw))rates.add(Number(raw));
 }
 return rates.size===1?{rate:[...rates][0],source:'Item Master'}:{multiple:rates.size>1};
}
let reference={};
function updateDelta(){
 $('compareAmount').textContent=Number.isFinite(reference.rate)?'₹'+reference.rate:'—';
 const price=$('rate').value,base=reference.rate;
 $('delta').textContent='';
 if(!price||!Number.isFinite(base))return;
 const diff=Number(price)-base,sign=diff>0?'+':'';
 $('delta').textContent='Difference  '+sign+diff.toFixed(2)+' INR'+(base>0?'  ('+sign+(100*diff/base).toFixed(1)+'%)':'');
}
function queueHistory(){
 clearTimeout(historyTimer);const rev=++historyRev,v=selected('vendor'),d=trim($('dgn').value);
 $('duplicate').hidden=true;$('comparison').hidden=true;reference={};updateDelta();
 if(!v||!d||!db)return;
 historyTimer=setTimeout(async()=>{
  try{
   const prev=latestQuote(await all('samples'),v,d);
   if(rev!==historyRev)return;
   if(prev){$('duplicate').textContent='Already sampled · '+new Date(prev.capturedAt).toLocaleDateString()+' · Last quote ₹'+prev.Rate;$('duplicate').hidden=false}
   const ref=await previousPaid(v,d,rev);if(rev!==historyRev)return;
   reference=ref;
   const available=!!ref.source&&Number.isFinite(ref.rate);
   $('comparison').hidden=!available;
   $('paidStatus').textContent=available?'Comparison rate · ₹'+ref.rate+' · '+ref.source:'';
   updateDelta();
  }catch(e){notice('Unable to read rate history')}
 },300);
}
$('form').addEventListener('input',e=>{
 if(e.target.id==='dgn')queueHistory();
 if(e.target.id==='rate')updateDelta();
 editDraft();
});
$('discardDraft').onclick=()=>$('clear').click();
window.addEventListener('pagehide',()=>{flushDraft();stopLive()});
document.addEventListener('visibilitychange',()=>{if(document.hidden){flushDraft();stopLive()}});
const recentKey='cloth.home.recentThrough';
let recentThrough='',lastRecent='',undoRecentTimer;
try{recentThrough=localStorage.getItem(recentKey)||''}catch{}
function setRecentThrough(value){
 try{localStorage.setItem(recentKey,value);recentThrough=value;return true}
 catch{notice('Could not update the recent list. Check device storage.');return false}
}
$('clearRecent').onclick=()=>{
 if(!lastRecent||$('clearRecent').disabled)return;
 if(!confirm('Clear recent samples from Home on this device? Saved samples, photos and pending uploads will stay in your library.'))return;
 const previous=recentThrough;
 if(!setRecentThrough(lastRecent))return;
 $('clearRecent').disabled=true;
 previewClear.disabled=true;
 tiHome.querySelector('.cards').classList.add('removing');
 $('latest').classList.add('sweeping');
 clearTimeout(undoRecentTimer);
 setTimeout(()=>{
  $('latest').classList.remove('sweeping');
  if(lastRecent<=recentThrough){
   $('latest').replaceChildren();$('clearRecent').hidden=true;lastRecent='';
   $('recentLabel').textContent='Open sample library';
  }
  $('clearRecent').disabled=false;
  const cards=tiHome.querySelector('.cards');
  cards.replaceChildren();cards.classList.remove('removing');
  previewClear.disabled=false;previewClear.dataset.undo='1';previewClear.textContent='Undo';
  const resetPreview=()=>{delete previewClear.dataset.undo;previewClear.textContent='Clear';previewClear.hidden=!lastRecent;$('recentUndo').hidden=true};
  $('recentUndo').hidden=false;status();
  $('undoRecent').onclick=()=>{
   if(!setRecentThrough(previous))return;
   clearTimeout(undoRecentTimer);resetPreview();status()
  };
  undoRecentTimer=setTimeout(resetPreview,8000);
 },120);
};
function daily(rows){
 const list=$('period').value==='all'?rows:$('period').value==='month'?rows.filter(r=>dateKey(new Date(r.sample.capturedAt)).slice(0,7)===dateKey(new Date()).slice(0,7)):rows.filter(todayRow),v=new Set(list.map(r=>clean(r.sample.Vendor)).filter(Boolean));
 const variants=list.reduce((n,r)=>n+(r.sample.sizes?.length||1)*(r.sample.colors?.length||1),0);
 const counts=Array(7).fill(0),recent=[],date=new Date();
 const day=d=>Date.UTC(d.getFullYear(),d.getMonth(),d.getDate())/86400000;
 const end=day(date);
 for(const row of rows){
  const when=new Date(row.sample.capturedAt),ago=end-day(when);
  if(ago>=0&&ago<7)counts[6-ago]++;
  if(recentThrough&&row.sample.capturedAt<=recentThrough)continue;
  if(recent.length<3||row.sample.capturedAt>recent[2].sample.capturedAt){
   recent.push(row);recent.sort((a,b)=>String(b.sample.capturedAt).localeCompare(String(a.sample.capturedAt)));recent.length=Math.min(3,recent.length)
  }
 }
 const max=Math.max(1,...counts),points=counts.map((n,i)=>[6+i*48,21-18*n/max]);
 const line=points.map(([x,y],i)=>i?'C'+(x-24)+' '+points[i-1][1]+' '+(x-24)+' '+y+' '+x+' '+y:'M'+x+' '+y).join(' ');
 $('trend').innerHTML='<path d="'+line+'" fill="none" stroke="currentColor" stroke-width="1.2"/>'+points.map(([x,y])=>'<circle cx="'+x+'" cy="'+y+'" r="2.3" fill="white" stroke="currentColor"/>').join('');
 $('countToday').textContent=list.length;$('countVendors').textContent=v.size;$('countPending').textContent=list.filter(r=>!r.synced).length;
 $('latest').replaceChildren(...recent.map(r=>{
   const tile=el('button',r.sample.Design||'Sample');tile.onclick=()=>showSample(r);
   if(!r.thumbnail&&!r.photo){
    const label=el('span',r.sample.Design||'Sample');
    tile.replaceChildren(label);return tile
   }
   const image=el('img');image.alt=r.sample.Design||'Sample';image.decoding='async';image.src='data:image/jpeg;base64,'+(r.thumbnail||r.photo);tile.replaceChildren(image);return tile
 }));
 tiUpdate(recent);
 lastRecent=recent[0]?.sample.capturedAt||'';
 $('clearRecent').hidden=!recent.length;
 $('recentLabel').textContent=recent.length?'Recent Samples':'Open sample library';
 $('daily').textContent='Today · '+list.length+' samples';
 $('dailyDetail').textContent='Last 7 days · '+v.size+' vendors · '+variants+' variants · '+list.filter(r=>!r.synced).length+' pending';
}

// JPEG page wrapper keeps the catalogue offline and preserves device fonts.
function pdfFile(pages,w,h){
 let chunks=[],length=0,offsets=[0];const encoder=new TextEncoder();
 function put(x){const b=typeof x==='string'?encoder.encode(x):x;chunks.push(b);length+=b.length}
 function obj(id,data){offsets[id]=length;put(id+' 0 obj\n'+data+'\nendobj\n')}
 put('%PDF-1.4\n');obj(1,'<< /Type /Catalog /Pages 2 0 R >>');
 obj(2,'<< /Type /Pages /Count '+pages.length+' /Kids ['+pages.map((_,i)=>(3+i*3)+' 0 R').join(' ')+'] >>');
 pages.forEach((jpg,i)=>{
  const id=3+i*3,cmd='q 595 0 0 842 0 0 cm /Photo Do Q\n';
  obj(id,'<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Photo '+(id+1)+' 0 R >> >> /Contents '+(id+2)+' 0 R >>');
  offsets[id+1]=length;put((id+1)+' 0 obj\n<< /Type /XObject /Subtype /Image /Width '+w+' /Height '+h+' /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length '+jpg.length+' >>\nstream\n');put(jpg);put('\nendstream\nendobj\n');
  obj(id+2,'<< /Length '+cmd.length+' >>\nstream\n'+cmd+'endstream');
 });
 const start=length;put('xref\n0 '+offsets.length+'\n0000000000 65535 f \n');
 offsets.slice(1).forEach(x=>put(String(x).padStart(10,'0')+' 00000 n \n'));
 put('trailer\n<< /Size '+offsets.length+' /Root 1 0 R >>\nstartxref\n'+start+'\n%%EOF');
 return new Blob(chunks,{type:'application/pdf'});
}
let catalogueUrl='';
$('exportPdf').onclick=async()=>{
 const button=$('exportPdf');button.disabled=true;
 try{
  const rows=(await all('samples')).filter(r=>selectedSamples.size?selectedSamples.has(r.sample.id):libraryMatch(r)).sort((a,b)=>b.sample.capturedAt.localeCompare(a.sample.capturedAt));
  if(!rows.length)return notice('No samples for this period');
  const pages=[],canvas=document.createElement('canvas');canvas.width=1190;canvas.height=1684;
  const c=canvas.getContext('2d');c.scale(2,2);
  function line(t,x,y,size=12,bold=false,max=342){
   c.fillStyle='#332820';c.font=(bold?'bold ':'')+size+'px sans-serif';let v=String(t||'').slice(0,160);
   while(v.length>1&&c.measureText(v).width>max-10)v=v.slice(0,-1);
   c.fillText(v+(v.length<String(t||'').length?'…':''),x,y);
  }
  for(let i=0;i<rows.length;i+=4){
   button.textContent='Page '+(1+i/4)+' / '+Math.ceil(rows.length/4);
   c.fillStyle='#fffbf5';c.fillRect(0,0,595,842);
   line('Cloth O Fit',30,40,22,true);line('SAMPLE CATALOGUE    /    '+new Date().toLocaleDateString(),30,62,11);line('Page '+(1+i/4),510,40,11);
   for(let j=0;j<4&&i+j<rows.length;j++){
    const r=rows[i+j],s=r.sample,y=83+184*j;
    c.fillStyle='white';c.fillRect(28,y,539,170);c.strokeStyle='#efe1cd';c.strokeRect(28,y,539,170);
    try{
     if(!r.thumbnail&&!r.photo)throw Error('no photo');
     const img=new Image();img.src='data:image/jpeg;base64,'+(r.thumbnail||r.photo);await img.decode();
     const zoom=Math.min(139/img.width,146/img.height),w=img.width*zoom,h=img.height*zoom;
     c.drawImage(img,110-w/2,y+85-h/2,w,h);
    }catch{line('No photo',80,y+85,11)}
    [s.Design,[s.Vendor,s.Brand].join(' · '),[s.Dept,s.Division].join(' · '),'Sizes   '+(s.sizes||[]).join(', '),'Colours   '+(s.colors||[]).join(', '),'Sample rate   ₹'+s.Rate+'   /   '+new Date(s.capturedAt).toLocaleDateString()].forEach((v,k)=>line(v,198,y+30+23*k,k?12:17,k===0||k===5));
   }
   const jpg=await new Promise(done=>canvas.toBlob(done,'image/jpeg',.88));pages.push(new Uint8Array(await jpg.arrayBuffer()));
  }
  if(catalogueUrl)URL.revokeObjectURL(catalogueUrl);
  catalogueUrl=URL.createObjectURL(pdfFile(pages,canvas.width,canvas.height));
  const link=$('pdfLink');link.href=catalogueUrl;link.download='Cloth-O-Fit-'+Date.now()+'.pdf';link.hidden=false;link.click()
 }catch(e){notice('PDF creation failed. Try today only.')}finally{button.disabled=false;button.textContent='Photo PDF'}
};

go("home");try{if(document.documentElement&&cfg.mode!=="Light")theme();updateLists()}catch(e){notice('Interface initialization: '+e.message)}
if(typeof matchMedia==="function")welcome();
(async()=>{try{db=await openDB();Object.assign(cfg,await get('settings','config')||{});theme();vendorMaster=await get('master','vendor')||null;if(vendorMaster?.backend!==cfg.url)vendorMaster=null;let m=await itemCache();if(m){master=m.rows;groups=m.groups;masterMeta=m.meta}$('url').value=cfg.url;$('key').value=cfg.key;$('name').value=cfg.name;$('mode').value=cfg.mode;theme();updateLists();await loadDraft();
 const entry=new URLSearchParams(location.search).get('open');
 if(entry==='sample'||entry==='scan'){history.replaceState(null,'',location.pathname);go(entry)}else go('home');sync();if(currentPage==='barcode')renderSearch();if(!busy&&master.length)$('progress').textContent='Ready · '+master.length.toLocaleString()+' cached items';lastMasterCheck=vendorMaster?.meta?Number(await get('settings','masterCheckDay'))||0:0;
 if(pausedImport){
  $('progress').textContent='Indexing was interrupted. Tap Refresh to resume from saved data.';
  go('masters')
 }else checkDailyMaster();
 window.addEventListener('online',()=>{nextMasterRetry=0;checkDailyMaster()});
 window.addEventListener('pageshow',checkDailyMaster);
 window.addEventListener('focus',checkDailyMaster);
 window.addEventListener('visibilitychange',()=>{if(!document.hidden)checkDailyMaster()});
 setInterval(()=>{checkDailyMaster();theme();sync();if(currentPage==='home'&&!document.hidden)status()},60000);if('serviceWorker'in navigator)navigator.serviceWorker.register('sw.js',{updateViaCache:'none'}).then(r=>r.update()).catch(()=>{})}catch(e){notice('Local storage unavailable: '+e.message)}})();