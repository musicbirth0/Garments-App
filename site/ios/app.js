'use strict';
const $=id=>document.getElementById(id), cfg={url:'',key:'',name:'',mode:'Light'};
let db,master=[],groups={},photo='',thumb='',busy=false,syncing=false,pageSize=30,searchToken=0,photoToken=0,masterMeta=null;
const norm=s=>String(s||'').toLowerCase().replace(/[^a-z0-9]/g,''), trim=s=>String(s||'').trim();
const fields=[['Division','division'],['Section','section'],['Vendor','vendor'],['Brand','category2'],['Product','dept']];
const detailFields=[['Style 1','category5'],['Style 2','stringdesc1'],['Neck','stringdesc4'],['Fabric','stringdesc3']];
const alias={division:['division','div','divisionname'],section:['section','sec','sectionname'],vendor:['vendor','vendorname','supplier','suppliername'],dept:['dept','department','product'],code:['barcode','itembarcode','itemcode']};
const val=(r,k)=>{for(const x of alias[k]||[k])if(trim(r[x]))return trim(r[x]);return ''};
function notice(s){$('notice').textContent=s;$('notice').style.display='block';clearTimeout(notice.t);notice.t=setTimeout(()=>$('notice').style.display='none',3500)}
function openDB(){return new Promise((res,rej)=>{let r=indexedDB.open('cloth-o-fit-ios',1);r.onupgradeneeded=()=>{for(const s of ['settings','master','samples'])r.result.createObjectStore(s)};r.onsuccess=()=>res(r.result);r.onerror=()=>rej(r.error)})}
function store(s,k,v){return new Promise((res,rej)=>{const t=db.transaction(s,'readwrite');t.objectStore(s).put(v,k);t.oncomplete=res;t.onerror=()=>rej(t.error);t.onabort=()=>rej(t.error)})}
function get(s,k){return new Promise((res,rej)=>{const r=db.transaction(s).objectStore(s).get(k);r.onsuccess=()=>res(r.result);r.onerror=()=>rej(r.error)})}
function all(s){return new Promise((res,rej)=>{const r=db.transaction(s).objectStore(s).getAll();r.onsuccess=()=>res(r.result);r.onerror=()=>rej(r.error)})}
function validConfig(u,k){return /^https:\/\/script\.google\.com\/macros\/s\/[A-Za-z0-9_-]+\/exec$/.test(u)&&k.length>=32&&k.length<=512}
async function api(q,connection=cfg){if(!validConfig(connection.url,connection.key))throw Error('Configure backend first');const controller=new AbortController(),t=setTimeout(()=>controller.abort(),120000);try{const r=await fetch(connection.url,{method:'POST',headers:{'Content-Type':'text/plain;charset=UTF-8'},body:JSON.stringify({...q,key:connection.key}),credentials:'omit',redirect:'follow',signal:controller.signal,cache:'no-store'});if(!r.ok)throw Error('Backend HTTP '+r.status);const data=await r.json();if(!data.ok)throw Error(data.error||'Backend rejected request');return data}finally{clearTimeout(t)}}
function el(tag,text,cls){let n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(cls)n.className=cls;return n}
const settingsIcon=$('ribbon').querySelector('[data-go="settings"] .navIcon').innerHTML,backIcon=$('back').innerHTML;
$('period').onchange=()=>status();
$('profile').onclick=()=>{$('settings').querySelector('details').open=true;$('name').focus()};
$('form').addEventListener('invalid',e=>{const d=e.target.closest('details');if(d)d.open=true},true);
let currentPage='home',scrollPositions={};function go(id){if(currentPage==="settings")stopSetup();if(currentPage==="sample")flushDraft();if(currentPage==="barcode")stopLive();++filterRequest;const scan=id==="scan";if(scan)id="barcode";if(!$(id))return;scrollPositions[currentPage]=document.querySelector("main").scrollTop;currentPage=id;document.body.dataset.screen=id;$('openCamera').hidden=id!=='barcode';if(id==='barcode')renderSearch();document.querySelectorAll('.screen').forEach(s=>{s.hidden=s.id!==id;s.classList.remove('enter')});$(id).classList.add('enter');document.querySelectorAll('nav button').forEach(b=>b.classList.toggle('active',b.dataset.go===(scan?'scan':id)));$('pageTitle').textContent=({home:'Cloth O Fit',sample:'Create Sample',barcode:'Barcode Master',library:'Samples',masters:'Masters & sync',settings:'Settings'})[id];$('logo').hidden=id!=='home';$('subtitle').hidden=id!=='home';$('back').hidden=id==='home';$('back').innerHTML=id==='settings'?settingsIcon:backIcon;$('theme').hidden=id==='settings';$('notifications').hidden=true;document.querySelector("main").scrollTop=scan?0:(scrollPositions[id]||0);if(scan)$('scanner').click();if(id==='library'&&db)renderSamples().catch(e=>notice('Samples unavailable: '+e.message));if(id==='home'||id==='masters')status().catch(e=>notice('Storage: '+e.message))}
document.querySelectorAll('[data-go]').forEach(b=>b.onclick=()=>go(b.dataset.go));
const cities={"Off": "", "Howrah": "22.59,88.31", "Kolkata": "22.57,88.36", "Siliguri": "26.73,88.43", "Durgapur": "23.52,87.31", "Asansol": "23.68,86.98", "Delhi": "28.61,77.21", "Mumbai": "19.08,72.88", "Bengaluru": "12.97,77.59", "Chennai": "13.08,80.27", "Hyderabad": "17.39,78.49", "Ahmedabad": "23.02,72.57", "Jaipur": "26.91,75.79", "Surat": "21.17,72.83", "Pune": "18.52,73.86"},days={"01-01": "New Year", "01-26": "Republic Day", "08-15": "Independence Day", "12-25": "Christmas", "2026-03-04": "Holi", "2026-11-08": "Diwali", "2027-03-22": "Holi", "2027-10-29": "Diwali", "2026-10-17": "Durga Puja", "2026-10-18": "Durga Puja", "2026-10-19": "Durga Puja", "2026-10-20": "Durga Puja", "2027-10-05": "Durga Puja", "2027-10-06": "Durga Puja", "2027-10-07": "Durga Puja", "2027-10-08": "Durga Puja", "2027-10-09": "Durga Puja"};
const badges={Gold:['',''],Moon:['☾','#756597'],Sunny:['☀','#c47513'],Cloudy:['☁','#63758b'],Rain:['☂','#267ba4'],Snow:['❄','#247e85'],Festival:['✦','#bc3958']};
function forecastKind(s){
 if(/snow|sleet/.test(s))return 'Snow';
 if(/rain|thunder/.test(s))return 'Rain';
 if(/cloud|fog/.test(s))return 'Cloudy';
 return s.includes('night')?'Moon':'Sunny'
}
function celebration(d){
 const md=[d.getMonth()+1,d.getDate()].map(n=>String(n).padStart(2,'0')).join('-');
 return days[d.getFullYear()+'-'+md]||days[md]
}
function seasonRead(key){try{return JSON.parse(localStorage.getItem('cloth.scene.'+key))}catch{return null}}
function seasonWrite(key,val){try{localStorage.setItem('cloth.scene.'+key,JSON.stringify(val))}catch{}}
let activeScene='',skyAttempt={};
function renderSeason(){
 const mode=$('scene').value||'Automatic',city=$('weatherCity').value,auto=mode==='Automatic',live=auto&&Object.hasOwn(cities,city)&&cities[city];
 $('cityPanel').hidden=!auto;
 const now=Date.now(),fest=auto&&celebration(new Date()),saved=live&&seasonRead(city),sky=saved&&now>=saved.time&&now-saved.time<86400000&&Object.hasOwn(badges,saved.name)?saved:null;
 const name=auto?(fest?'Festival':sky?.name||(document.body.classList.contains('light')?'Gold':'Moon')):mode;
 const [glyph,color]=badges[name];
 const info=[auto?fest:name,sky&&city+' '+sky.temp+'°C'+(now-sky.time>=3600000?' · cached':'')].filter(Boolean).join(' · ');
 $('sceneNote').textContent=info?glyph+' '+info:'';
 $('cityStatus').textContent=info||(live?'No forecast yet':'Weather off');
 if(activeScene!==name){
  activeScene=name;document.body.dataset.scene=name;
  document.body.style.setProperty('--season',color||'#b67621');
  $('seasonBadge').textContent=glyph;$('seasonBadge').hidden=!glyph;
  const img=$('seasonMark');
  const paint=()=>{
   if(activeScene!==name||!img.naturalWidth)return;
   const canvas=document.createElement('canvas');canvas.width=canvas.height=256;
   const c=canvas.getContext('2d');c.drawImage(img,0,0,256,256);
   if(glyph){c.fillStyle=color;c.beginPath();c.arc(186,185,44,0,Math.PI*2);c.fill();c.strokeStyle='#ffe4a5';c.lineWidth=5;c.stroke();c.fillStyle='white';c.font='54px sans-serif';c.textAlign='center';c.fillText(glyph,186,203)}
   $('siteIcon').href=canvas.toDataURL()
  };
  if(img.complete)paint();else img.onload=paint
 }
 if(!live||document.hidden||navigator.onLine===false||now-Math.max(skyAttempt[city]||0,seasonRead('attempt'+city)||0)<3600000)return;
 skyAttempt[city]=now;seasonWrite('attempt'+city,now);
 const [lat,lon]=live.split(','),ctl=new AbortController(),timer=setTimeout(()=>ctl.abort(),12000);
 fetch('https://api.met.no/weatherapi/locationforecast/2.0/compact?lat='+lat+'&lon='+lon,{signal:ctl.signal,credentials:'omit',referrerPolicy:'origin'}).then(async r=>{
  if(!r.ok)return;
  const d=(await r.json()).properties.timeseries[0].data,temp=Math.round(d.instant.details.air_temperature),name=forecastKind(d.next_1_hours.summary.symbol_code);
  if(Number.isFinite(temp)){seasonWrite(city,{time:now,name,temp});renderSeason()}
 }).catch(()=>{}).finally(()=>clearTimeout(timer))
}
function startSeasons(){
 for(const [id,values] of [['scene',['Automatic',...Object.keys(badges)]],['weatherCity',Object.keys(cities)]]){
  const field=$(id);for(const value of values)field.append(new Option(value,value));
  const old=seasonRead(id);field.value=values.includes(old)?old:values[0];
  field.onchange=()=>{seasonWrite(id,field.value);renderSeason()}
 }
 document.addEventListener('visibilitychange',()=>{if(!document.hidden)theme()})
}

function theme(){let light=cfg.mode==='Light'||cfg.mode==='Adaptive'&&new Date().getHours()>=6&&new Date().getHours()<18;document.body.classList.toggle('light',light);document.querySelector('meta[name=theme-color]').content=light?'#faf5ee':'#1b1918';renderSeason()}
$('theme').onclick=async()=>{cfg.mode=document.body.classList.contains('light')?'Dark':'Light';$('mode').value=cfg.mode;theme();await store('settings','config',cfg)};
$('mode').onchange=async()=>{cfg.mode=$('mode').value;theme();await store('settings','config',cfg)};
let countedMaster,vendorCount=0;
async function status(){if(!db)return;let allRows=await all('samples'),now=new Date(),rows=$('period').selectedIndex===0?allRows.filter(r=>new Date(r.sample.capturedAt)>=new Date(now.getFullYear(),now.getMonth(),1)):allRows,pending=allRows.filter(r=>!r.synced).length,connected=validConfig(cfg.url,cfg.key),vendors=countedMaster===master?vendorCount:new Set(master.map(r=>val(r,'vendor')).filter(Boolean)).size;daily(allRows);countedMaster=master;vendorCount=vendors;$('profileName').textContent=$('greeting').textContent=cfg.name||'Your workspace';$('connection').textContent=connected?'Configured':'Setup required';$('masterStatus').textContent=master.length.toLocaleString();$('totalSamples').textContent=rows.length;$('vendorCount').textContent=vendors;$('pending').textContent=rows.filter(r=>!r.synced).length;$('sampleStatus').textContent=pending?pending+' samples pending sync':'All samples synced';$('masterConnection').textContent=connected?'Connection configured':'Setup required';$('masterPending').textContent=pending+' pending samples';$('noticeSync').textContent=pending?pending+' samples pending sync':'No pending samples'}
function makeField(label,key){const l=el('div',undefined,'field'),i=el('input'),d=el('datalist'),b=el('button',undefined,'field');i.id='f_'+key;i.type='hidden';d.id='l_'+key;b.type='button';b.id='b_'+key;b.append(el('small',label),el('span','Select'));b.onclick=()=>openFieldPicker(label,key);l.style.display='contents';l.append(i,d,b);return l}
for(const [label,key] of fields)$('fields').append(makeField(label,key));
for(const [label,key] of detailFields)$('details').append(makeField(label,key));
function selected(k){return trim($('f_'+k).value)}
function valuesFor(k){const div=selected('division'),sec=selected('section'),vendor=selected('vendor'),dept=selected('dept');let arr;
if(k==='division')arr=groups.divisions||[];
else if(k==='section')arr=groups.sections?.[div]||[];
else if(k==='vendor'||k==='dept')arr=groups[k]?.[JSON.stringify([div,sec])]||[];
else if(k==='category2'||k==='category4')arr=groups[k]?.[vendor]||[];
else arr=groups[k]?.[JSON.stringify([div,sec,dept])]||[];
return arr}
function options(k,target,query=''){const a=valuesFor(k),q=query.toLowerCase();const frag=document.createDocumentFragment();let n=0;for(const x of a){if(!q||x.toLowerCase().includes(q)){const o=el('option');o.value=x;frag.append(o);if(++n>=200)break}}$(target).replaceChildren(frag)}
function updateLists(){for(const [label,k] of [...fields,...detailFields]){const b=$('b_'+k);b.querySelector('span').textContent=selected(k)||'Select';b.disabled=k==='section'?!selected('division'):['vendor','dept'].includes(k)?!selected('section'):k==='category2'?!selected('vendor'):detailFields.some(x=>x[1]===k)?!selected('dept'):false}options('category4','sizeList');$('sizes').placeholder='Select sizes';$('colors').placeholder='Select colours'}
function applyField(k,x){editDraft();$('f_'+k).value=x;if(k==='division')for(const n of ['section','vendor','category2','dept'])$('f_'+n).value='';if(k==='section')for(const n of ['vendor','category2','dept'])$('f_'+n).value='';if(k==='vendor'){$('f_category2').value='';$('sizes').value=''}updateLists();queueHistory()}
function clearDetails(){clearTimeout(draftTimer);changed=false;historyRev++;clearTimeout(historyTimer);$("duplicate").hidden=true;$("draftFlag").hidden=true;$("comparison").hidden=true;$("paid").value="";$('notes').value='';photoToken++;$('dgn').value=$('sizes').value=$('colors').value=$('rate').value=$('photo').value='';for(const [,k] of detailFields)$('f_'+k).value='';photo=thumb='';$('preview').hidden=true;updateLists()}
$('clear').onclick=()=>{if(!confirm('Clear current sample fields? Saved samples are not affected.'))return;for(const [,k] of fields)$('f_'+k).value='';forgetDraft();clearDetails();updateLists()};

async function importBlob(blob,meta){
 if(!blob.size)throw Error('Master file is empty');
 $('progress').textContent='Importing CSV…';
 const worker=new Worker('./master-worker.js?v=5');
 try{
 const result=await new Promise((resolve,reject)=>{
  const timeout=setTimeout(()=>reject(Error('Master indexing timed out')),240000);
  worker.onmessage=e=>{let d=e.data;if(d.stage){$('progress').textContent=d.stage+'…';return}clearTimeout(timeout);d.error?reject(Error(d.error)):resolve(d)};
  worker.onerror=e=>{clearTimeout(timeout);reject(Error(e.message||'Could not start master importer'))};
  worker.postMessage(blob);
 });
 $('progress').textContent='Saving offline master…';
 await store('master','item',{rows:result.rows,groups:result.groups,meta});
 master=result.rows;groups=result.groups;masterMeta=meta;
 // The previous master and indexes are now unreachable; Safari manages physical reclamation.
 result.rows=null;result.groups=null;
 if(navigator.storage&&navigator.storage.estimate){
   try{const usage=await navigator.storage.estimate();if(Number.isFinite(usage.usage))$('progress').dataset.storageUsage=(usage.usage/1048576).toFixed(1)+' MB total website storage'}catch(_){}
 }
 updateLists();await status();
 $('progress').textContent='Ready · '+master.length.toLocaleString()+' items · '+groups.divisions.length+' divisions'+($('progress').dataset.storageUsage?' · '+$('progress').dataset.storageUsage:'');
 notice('Master loaded successfully');
 }finally{worker.terminate()}
}
async function refreshMaster(manual=true,verifiedItem=null){
 if(busy)return;
 if(!db){notice('Local storage is not ready');return}
 if(!validConfig(cfg.url,cfg.key)){if(manual)notice('Configure backend first');return}
 if(!navigator.onLine){if(manual)notice('Offline — using cached master');return}
 busy=true;$('refresh').disabled=true;
 let stage='Checking master';
 try{
 $('progress').textContent=stage+'…';
 const m=verifiedItem||(await api({action:'masters'})).masters.item;
 if(!m||!m.size)throw Error('No Item Master CSV found');
 if(masterMeta?.id===m.id&&masterMeta?.modified===m.modified&&master.length&&groups.divisions?.length){
 $('progress').textContent='Ready · '+master.length.toLocaleString()+' cached items';if(manual)notice('Master is current');return;
 }
 if(m.size>80*1024*1024)throw Error('Master exceeds web edition limit (80 MB); use smaller CSV');
 let chunks=[],offset=0,block=262144;
 // V10 supports larger range requests; V9 remains a compatible fallback.
 try{const info=await api({action:'web_master_info'});if(info.chunkSize===2097152)block=info.chunkSize}catch(e){}
 stage='Downloading';
 while(offset<m.size){
 $('progress').textContent='Downloading '+Math.floor(offset/m.size*100)+'% · '+(offset/1048576).toFixed(1)+' / '+(m.size/1048576).toFixed(1)+' MB';
 let r=await api({action:'web_master',kind:'item',id:m.id,modified:m.modified,offset,limit:block});
 if(r.offset!==offset||r.next<=offset||r.next>m.size||r.size!==m.size)throw Error('Invalid master response');
 const decoded=atob(r.data),bytes=new Uint8Array(decoded.length);
 for(let i=0;i<decoded.length;i++)bytes[i]=decoded.charCodeAt(i);
 if(bytes.length!==r.next-offset)throw Error('Incomplete download chunk');
 chunks.push(bytes);offset=r.next;
 }
 stage='Importing / indexing';
 const blob=new Blob(chunks);chunks=[];
 if(blob.size!==m.size)throw Error('Incomplete master download');
 await importBlob(blob,m);
 }catch(e){
 $('progress').textContent=stage+' failed: '+e.message+' · '+(master.length?'Existing master retained.':'No cached master. Import CSV manually.');
 notice(stage+' failed: '+e.message);
 }finally{busy=false;$('refresh').disabled=false}
}
$('csv').onchange=async()=>{if(busy)return;const f=$('csv').files[0];if(!f)return;busy=true;$('refresh').disabled=true;try{await importBlob(f,null)}catch(e){$('progress').textContent='Import failed: '+e.message;notice(e.message)}finally{busy=false;$('refresh').disabled=false;$('csv').value=''}};
$('refresh').onclick=()=>refreshMaster(true);
function photoJPEG(image,max,q){const scale=Math.min(1,max/Math.max(image.width,image.height)),c=document.createElement('canvas');c.width=Math.max(1,Math.round(image.width*scale));c.height=Math.max(1,Math.round(image.height*scale));const x=c.getContext('2d');x.fillStyle='#fff';x.fillRect(0,0,c.width,c.height);x.drawImage(image,0,0,c.width,c.height);return c.toDataURL('image/jpeg',q)}
$('photo').onchange=async()=>{const token=++photoToken,f=$('photo').files[0];photo=thumb='';$('preview').hidden=true;if(!f)return;$('save').disabled=true;let u=URL.createObjectURL(f);try{const i=new Image;i.src=u;await i.decode();if(token!==photoToken)return;let a=photoJPEG(i,1400,.82);if(a.length>2400000)a=photoJPEG(i,1200,.55);if(a.length>2400000)throw Error('Photo too large');photo=a.split(',')[1];thumb=photoJPEG(i,360,.60).split(',')[1];$('preview').src=a;$('preview').hidden=false}catch(e){notice(e.message);$('photo').value=''}finally{URL.revokeObjectURL(u);editDraft();$('save').disabled=false}};
const split=s=>[...new Set(s.split(',').map(trim).filter(Boolean))];
$('form').onsubmit=async e=>{e.preventDefault();if($('save').disabled||!draftReady)return;$('save').disabled=true;await flushDraft();committing=true;$('form').inert=true;try{const [division,section,vendor,brand,dept]=fields.map(([,k])=>selected(k)),dgn=trim($('dgn').value),sizes=split($('sizes').value),colors=split($('colors').value),rate=Number($('rate').value);if(![division,section,vendor,brand,dept,dgn].every(Boolean)||!sizes.length||!colors.length||sizes.length>50||colors.length>50||sizes.length*colors.length>200||!$('rate').value||!Number.isFinite(rate)||rate<0)throw Error('Complete required fields and valid rate (max 200 combinations)');if(master.length){for(const k of ['division','section','dept'])if(!valuesFor(k).includes(selected(k)))throw Error('Select '+k+' from Item Master')}const prior=latestQuote(await all('samples'),vendor,dgn);
if(prior&&!confirm(vendor+' · '+dgn+' is already saved at ₹'+prior.Rate+'. Save another sample?'))return;
const sample={notes:trim($('notes').value),id:crypto.randomUUID(),Division:division,Section:section,Vendor:vendor,Brand:brand,Dept:dept,Category:dept,Design:dgn,category1:dgn,category2:brand,Rate:rate,sizes,colors,capturedAt:new Date().toISOString(),category5:selected('category5'),string_desc1:selected('stringdesc1'),string_desc4:selected('stringdesc4'),string_desc3:selected('stringdesc3')};const record={sample,photo,thumbnail:thumb,synced:false,backend:cfg.url};await saveRecord(record);clearDetails();notice('Sample saved locally');status();sync()}catch(e){notice(e.message)}finally{committing=false;$('form').inert=false;$('save').disabled=false}};
async function sync(){if(verifyingQR||syncing||!navigator.onLine||!validConfig(cfg.url,cfg.key))return;syncing=true;$('sync').disabled=true;try{for(const r of await all('samples')){if(r.synced)continue;if(r.backend&&r.backend!==cfg.url){r.error='Different backend — restore original connection';await store('samples',r.sample.id,r);continue}try{let result=await api({action:'sample',sample:r.sample,photo:r.photo,thumbnail:r.thumbnail});if(result.id!==r.sample.id||result.rows!==r.sample.sizes.length*r.sample.colors.length)throw Error('Incomplete server confirmation');r.synced=true;r.error='';await store('samples',r.sample.id,r)}catch(e){r.error=e.message;await store('samples',r.sample.id,r);break}}}finally{syncing=false;$('sync').disabled=false;status();if(!$('library').hidden)renderSamples()}}
$('sync').onclick=sync;window.addEventListener('online',sync);
async function renderSamples(){let list=(await all('samples')).sort((a,b)=>b.sample.capturedAt.localeCompare(a.sample.capturedAt)),frag=document.createDocumentFragment();for(const r of list.slice(0,pageSize)){const a=el('article');a.append(el('h3',r.sample.Design),el('p',[r.sample.Division,r.sample.Vendor,r.sample.Dept].join(' · ')),el('p','₹'+r.sample.Rate+' · '+(r.synced?'Synced':'Pending'+(r.error?' — '+r.error:''))));frag.append(a)}if(!list.length){const a=el('article');a.append(el('h3','No samples yet'),el('p','Create your first garment sample.'));frag.append(a)}$('samples').replaceChildren(frag);$('more').hidden=list.length<=pageSize}
$('more').onclick=()=>{pageSize+=30;renderSamples()};
let deptFilter='All',catalogueSource=null;
const categoryText=r=>[r.dept,r.product,r.department,r.description,r.itemname,r.itemdescription].filter(Boolean).join(' ').toLowerCase();
async function countChips(rows){
 if(catalogueSource===rows)return;
 catalogueSource=rows;
 const counts={All:rows.length,Shirt:0,Trousers:0,Jacket:0};
 for(let i=0;i<rows.length;i++){
  if(i%1200===1199){await new Promise(resolve=>setTimeout(resolve,0));if(master!==rows)return}
  const d=categoryText(rows[i]);if(d.includes('shirt'))counts.Shirt++;if(d.includes('trousers'))counts.Trousers++;if(d.includes('jacket'))counts.Jacket++;
 }
 document.querySelectorAll('[data-dept]').forEach(b=>{const x=b.dataset.dept;b.textContent=x+' ('+counts[x].toLocaleString()+')'});
}
$('refine').onclick=()=>{$('refinements').hidden=!$('refinements').hidden};
$('find').oninput=()=>{if(recentCodes.includes(barcodeFilters.code)){delete barcodeFilters.code;paintFilters()}renderSearch()};
document.querySelectorAll('[data-dept]').forEach(b=>b.onclick=()=>{deptFilter=b.dataset.dept;renderSearch()});
function renderSearch(){
countChips(master);
const term=trim($('find').value).toLowerCase();
document.querySelectorAll('[data-dept]').forEach(b=>b.classList.toggle('selected',b.dataset.dept===deptFilter));
const token=++searchToken;setTimeout(async()=>{if(token!==searchToken)return;let matches=[],n=0;const rows=master;for(const r of rows){if(++n%1000===0){await new Promise(done=>setTimeout(done,0));if(token!==searchToken||rows!==master)return}if(matchFilters(r,'')&&(!term||Object.values(r).some(v=>String(v).toLowerCase().includes(term)))&&(deptFilter==='All'||categoryText(r).includes(deptFilter.toLowerCase()))){matches.push(r);if(matches.length>200)break}}let frag=document.createDocumentFragment();for(const r of matches.slice(0,200)){const a=el('article'),d=el('details'),sum=el('summary'),name=r.itemname||r.description||r.itemdescription||val(r,'dept')||val(r,'category2'),art=/jacket/i.test(name)?'coat':/trouser|pant/i.test(name)?'pants':/shirt/i.test(name)?'shirt':'';
if(art){const img=el('img');img.src=art+'.png';img.alt='Category illustration';img.loading='lazy';sum.append(img)}
const label=el('span');label.append(el('b',val(r,'category1')||r.code),document.createTextNode(name),el('small','▥  '+r.code));
const stock=r.stock??r.currentstock??r.stockqty,known=trim(stock)!==''&&Number.isFinite(Number(stock)),available=Number(stock)>0;
sum.append(label,el('em',known?(available?'In Stock':'Out of Stock'):'•••',known?(available?'available':'empty'):''));d.append(sum);d.addEventListener('toggle',()=>{if(d.open&&d.children.length===1){const dl=el('dl');for(const [key,value] of Object.entries(r))if(value)dl.append(el('dt',key),el('dd',value));d.append(dl)}});a.append(d);frag.append(a)}$('results').replaceChildren(frag);$('resultCount').textContent=!rows.length?'Import or refresh Item Master in Sync Data to see garments.':matches.length>200?'200+ matches · narrow filters':matches.length?'':'No matching items'},60)}
$('connect').onclick=async()=>{if(verifyingQR)return;const u=trim($('url').value),k=trim($('key').value);if(!validConfig(u,k)){notice('Enter a valid Apps Script URL and private access key');return}if(cfg.url&&cfg.url!==u&&(await all('samples')).some(r=>!r.synced)&&!confirm('Pending samples belong to the original connection. Change backend anyway?'))return;try{const r=await fetch(u,{method:'POST',headers:{'Content-Type':'text/plain;charset=UTF-8'},body:JSON.stringify({action:'masters',key:k}),credentials:'omit',redirect:'follow',cache:'no-store'});const data=await r.json();if(!data.ok)throw Error(data.error||'Connection rejected');}catch(e){notice('Connection could not be verified: '+e.message);return}Object.assign(cfg,{url:u,key:k,name:trim($('name').value)});await store('settings','config',cfg);notice('Connection saved locally');status();sync();refreshMaster(false)};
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
  const m=(await api({action:'masters'},next)).masters?.item;
  if(!m?.id||!(m.size>0)||!m.modified||prev!==cfg.url||busy||syncing)throw Error();
  await store('settings','config',{...cfg,...next});
  Object.assign(cfg,next);$('url').value=next.url;$('key').value=next.key;
  $('qrHelp').textContent='Connection verified';go('masters');notice('Connected · Loading master data');
  await refreshMaster(true,m);await status()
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
 try{
  const feed=await navigator.mediaDevices.getUserMedia({audio:false,video:{facingMode:{ideal:'environment'},width:{ideal:1280},height:{ideal:960}}});
  if(token!==setupEpoch){feed.getTracks().forEach(t=>t.stop());return}
  setupFeed=feed;$('qrCamera').hidden=false;v.srcObject=feed;await v.play();
  if(token!==setupEpoch)return;
  $('qrHelp').textContent='Centre the complete setup QR in the camera.';
  function tick(){
   if(token!==setupEpoch)return;
   try{const raw=v.readyState>=2&&decodeSetupFrame(v,960);if(raw){stopSetup();activateQR(raw);return}}
   catch{stopSetup();qrMessage('QR reader unavailable. Reopen the app.');return}
   setupFrame=setTimeout(tick,220)
  }
  tick()
 }catch{if(token===setupEpoch){stopSetup();qrMessage('Allow camera access or import a saved QR image.')}}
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
$('qrSection').addEventListener('toggle',()=>{if(!$('qrSection').open)stopSetup()});
document.addEventListener('visibilitychange',()=>{if(document.hidden)stopSetup()});


const barcodeFilters={};let pickerState=null;
function openPicker(title,values,selectedValues,multi,custom,apply){pickerState={values:[...new Set(values.filter(Boolean))],chosen:new Set(selectedValues),multi,custom,apply};$('pickerTitle').textContent='Select '+title;$('pickerQuery').value='';$('picker').hidden=false;$('pickerApply').hidden=!multi;document.body.style.overflow='hidden';renderPicker()}
function closePicker(){$('picker').hidden=true;document.body.style.overflow='';document.activeElement?.blur();pickerState=null}
function renderPicker(){let p=pickerState;if(!p)return;const raw=trim($('pickerQuery').value),q=raw.toLowerCase(),matches=q?p.values.filter(x=>x.toLowerCase().includes(q)):p.values;$('pickerCount').textContent=matches.length.toLocaleString()+' options';let f=document.createDocumentFragment();for(const x of matches.slice(0,250)){const b=el('button',x);b.type='button';if(p.multi)b.append(el('span',p.chosen.has(x)?'✓':'○'));b.onclick=()=>{if(p.multi){p.chosen.has(x)?p.chosen.delete(x):p.chosen.add(x);b.lastElementChild.textContent=p.chosen.has(x)?'✓':'○';$('pickerApply').textContent='Apply ('+p.chosen.size+')'}else{p.apply(x);closePicker()}};f.append(b)}$('pickerList').replaceChildren(f);$('pickerAdd').replaceChildren();if(p.custom&&raw&&raw.length<=200&&!p.values.some(x=>x.toLowerCase()===q)){const b=el('button','Add new: '+raw);b.type='button';b.onclick=()=>{if(p.multi){p.values.push(raw);p.chosen.add(raw);$('pickerQuery').value='';renderPicker()}else{p.apply(raw);closePicker()}};$('pickerAdd').append(b)}$('pickerApply').textContent='Apply ('+p.chosen.size+')'}
let pickerFrame=0; $('pickerQuery').oninput=()=>{cancelAnimationFrame(pickerFrame);pickerFrame=requestAnimationFrame(renderPicker)};$('pickerClose').onclick=closePicker;$('picker').onclick=e=>{if(e.target===$('picker'))closePicker()};$('pickerApply').onclick=()=>{if(pickerState){pickerState.apply([...pickerState.chosen]);closePicker()}};
function openFieldPicker(label,k){const custom=!['division','section','dept'].includes(k);openPicker(label,valuesFor(k),[selected(k)],false,custom,x=>applyField(k,x))}
$('sizes').readOnly=true;$('sizes').onclick=()=>openPicker('Size',valuesFor('category4'),split($('sizes').value),true,true,v=>{$('sizes').value=v.join(', ');editDraft()});
$('colors').readOnly=true;$('colors').onclick=()=>openPicker('Colour',['Black','White','Blue','Red','Green','Grey','Pink','Yellow','Beige','Brown','Navy','Maroon','Orange','Purple','Cream','Multicolour'],split($('colors').value),true,true,v=>{$('colors').value=v.join(', ');editDraft()});
$('photoTile').onclick=()=>{if(photo&&confirm('Remove current photo?')){photoToken++;photo=thumb='';$('photo').value='';$('preview').hidden=true;editDraft()}else $('photo').click()};
function matchFilters(r,except){return Object.entries(barcodeFilters).every(([k,v])=>k===except||val(r,k).toLowerCase()===v.toLowerCase()||k==='code'&&trim(r.itemcode)===v)}
function paintFilters(){for(const k of ['code','category1','category2','mrp'])$('filter_'+k).textContent=barcodeFilters[k]||'Select / search'}
let filterRequest=0;
document.querySelectorAll('[data-filter]').forEach(b=>b.onclick=async()=>{
const token=++filterRequest,rows=master,k=b.dataset.filter,values=new Set,collator=new Intl.Collator(undefined,{numeric:true});
let n=0;for(const r of rows){
if(++n%1000===0){await new Promise(done=>setTimeout(done,0));if(token!==filterRequest||rows!==master)return}
if(matchFilters(r,k)){let v=val(r,k);if(v)values.add(v);if(k==='code'&&r.itemcode)values.add(r.itemcode)}}openPicker(b.querySelector('small').textContent,[...values].sort(collator.compare),[barcodeFilters[k]],false,k==='code',x=>{barcodeFilters[k]=x;paintFilters();renderSearch()})});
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
function stopLive(){
 ++scanSession;clearTimeout(scanTimer);
 stream?.getTracks().forEach(track=>track.stop());stream=null;
 $('liveVideo').srcObject=null;$('liveCamera').hidden=true;
}
function useCode(code){
 for(const key of Object.keys(barcodeFilters))delete barcodeFilters[key];
 $('find').value='';deptFilter='All';barcodeFilters.code=code;paintFilters();renderSearch();
 $('lastRead').textContent=code;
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
  stream=feed;const video=$('liveVideo');$('liveCamera').hidden=false;video.srcObject=stream;await video.play();
  async function step(){
   if(id!==scanSession)return;
   let code='';try{if(video.readyState>=2)code=await readCode(video)}catch{}
   if(id!==scanSession)return;
   if(code){
    const now=Date.now();
    if(code!==lastCode||now-lastSeen>1800){
     lastCode=code;useCode(code);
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
$('back').onclick=()=>go('home');$('bell').onclick=()=>{$('notifications').hidden=!$('notifications').hidden};$('headerRefresh').onclick=()=>{$('refresh').click();go('masters')};$('masterSync').onclick=sync;$('checkWebUpdate').onclick=async()=>{try{const r=await navigator.serviceWorker?.getRegistration();await r?.update();const response=await fetch('../update.json?t='+Date.now(),{cache:'no-store'});if(!response.ok)throw Error('Version unavailable');const release=await response.json();if(!Number.isInteger(release.versionCode))throw Error('Invalid version');if(release.versionCode>53){notice('New version '+release.versionName+' available. Save your work and reopen the app.')}else{notice('Cloth O Fit 3.5.1 is up to date')}}catch(e){notice('Update unavailable offline')}};
function clock(){let n=new Date,h=n.getHours();$('clock').textContent=n.toLocaleTimeString([], {hour:'numeric',minute:'2-digit'});$('today').textContent=n.toLocaleDateString([],{weekday:'long',day:'numeric',month:'short'});$('salute').textContent=h<12?'Good Morning':h<17?'Good Afternoon':'Good Evening'}clock();setInterval(clock,30000);
// Native button clicks remain the primary navigation mechanism.
// Capture only after an intentional horizontal drag; never capture an ordinary tap.
const ribbon=$('ribbon');let drag=false,startX=0,startY=0,hover=null,activePointer=null,suppressClick=false;
function ribbonAt(x){const r=ribbon.getBoundingClientRect(),bs=[...ribbon.querySelectorAll('button')];return bs[Math.max(0,Math.min(4,Math.floor((x-r.left)/r.width*5)))]}
ribbon.addEventListener('pointerdown',e=>{if(e.button!==0)return;activePointer=e.pointerId;startX=e.clientX;startY=e.clientY;drag=false;suppressClick=false;hover=null});
ribbon.addEventListener('pointermove',e=>{if(activePointer!==e.pointerId)return;if(!drag&&Math.abs(e.clientX-startX)>10&&Math.abs(e.clientX-startX)>Math.abs(e.clientY-startY)){drag=true;try{ribbon.setPointerCapture(e.pointerId)}catch(_){}}
if(drag){if(hover)hover.classList.remove('hover');hover=ribbonAt(e.clientX);hover.classList.add('hover')}});
function finishRibbon(e,cancel){if(activePointer!==e.pointerId)return;activePointer=null;if(hover)hover.classList.remove('hover');hover=null;if(drag&&!cancel){suppressClick=true;go(ribbonAt(e.clientX).dataset.go);setTimeout(()=>suppressClick=false,350)}drag=false}
ribbon.addEventListener('pointerup',e=>finishRibbon(e,false));ribbon.addEventListener('pointercancel',e=>finishRibbon(e,true));
ribbon.addEventListener('click',e=>{if(suppressClick){e.preventDefault();e.stopImmediatePropagation();suppressClick=false}},true);
function welcome(){if(!cfg.name||matchMedia('(prefers-reduced-motion: reduce)').matches)return;$('welcomeName').textContent=cfg.name;$('startup').hidden=false;setTimeout(()=>$('startup').hidden=true,110)}

// Local draft, purchase references and sample history
const clean=v=>trim(v).replace(/\s+/g,' ').toLowerCase();
const pairKey=(vendor,design)=>JSON.stringify([clean(vendor),clean(design)]);
const paidKey=()=> 'paid.v1.'+pairKey(selected('vendor'),$('dgn').value);
const todayRow=r=>new Date(r.sample.capturedAt).toDateString()===new Date().toDateString();
const formKeys=[...fields,...detailFields].map(([,k])=>'f_'+k).concat(['dgn','sizes','colors','rate','notes']);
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
 const rates=new Set();let i=0;
 for(const r of master){
  if(++i%1800===0){await new Promise(resolve=>setTimeout(resolve,0));if(rev!==historyRev)return {}}
  if(clean(r.category1||r.dgnno||r.designno||r.design)!==clean(d)||clean(val(r,'vendor'))!==clean(v))continue;
  const raw=trim(r.lastpurchaserate||r.previouspurchaserate||r.purchaserate||r.lastpurchaseprice).replace(/[,₹]/g,'').trim();
  if(/^\d+(\.\d+)?$/.test(raw))rates.add(Number(raw));
 }
 return rates.size===1?{rate:[...rates][0],source:'Item Master'}:{multiple:rates.size>1};
}
let reference={},historyKey='';
function updateDelta(){
 const price=$('rate').value,base=reference.rate;
 $('delta').textContent='';
 if(!price||!Number.isFinite(base))return;
 const diff=Number(price)-base,sign=diff>0?'+':'';
 $('delta').textContent='Difference  '+sign+diff.toFixed(2)+' INR'+(base>0?'  ('+sign+(100*diff/base).toFixed(1)+'%)':'');
}
function queueHistory(){
 clearTimeout(historyTimer);const rev=++historyRev,v=selected('vendor'),d=trim($('dgn').value);
 $('duplicate').hidden=true;$('comparison').hidden=!v||!d;reference={};updateDelta();
 if(historyKey!==paidKey())$('paid').value='';
 historyKey=paidKey();$('paidStatus').textContent='Checking history…';
 if(!v||!d||!db)return;
 historyTimer=setTimeout(async()=>{
  try{
   const prev=latestQuote(await all('samples'),v,d);
   if(rev!==historyRev)return;
   if(prev){$('duplicate').textContent='Already sampled · '+new Date(prev.capturedAt).toLocaleDateString()+' · Last quote ₹'+prev.Rate;$('duplicate').hidden=false}
   const ref=await previousPaid(v,d,rev);if(rev!==historyRev)return;
   reference=ref;$('paidStatus').textContent=ref.source?'Previous purchase ₹'+ref.rate+' · '+ref.source:ref.multiple?'Multiple purchase rates in master':'No verified purchase rate';
   $('useMaster').hidden=ref.source!=='entered locally';updateDelta();
  }catch(e){notice('Unable to read rate history')}
 },300);
}
$('form').addEventListener('input',e=>{
 if(e.target.id==='paid')return;
 if(e.target.id==='dgn')queueHistory();
 if(e.target.id==='rate')updateDelta();
 editDraft();
});
$('storePaid').onclick=async()=>{
 const value=$('paid').value;
 if(!value||!Number.isFinite(Number(value))||Number(value)<0)return notice('Enter a valid purchase rate');
 try{await store('settings',paidKey(),value);$('paid').value='';queueHistory()}catch(e){notice('Unable to store rate')}
};
$('useMaster').onclick=async()=>{await store('settings',paidKey(),null);queueHistory()};
$('discardDraft').onclick=()=>$('clear').click();
window.addEventListener('pagehide',()=>{flushDraft();stopLive()});
document.addEventListener('visibilitychange',()=>{if(document.hidden){flushDraft();stopLive()}});
function daily(rows){
 const list=rows.filter(todayRow),v=new Set(list.map(r=>clean(r.sample.Vendor)).filter(Boolean));
 const variants=list.reduce((n,r)=>n+(r.sample.sizes?.length||1)*(r.sample.colors?.length||1),0);
 $('daily').textContent='Today · '+list.length+' samples';
 $('dailyDetail').textContent=v.size+' vendors · '+variants+' variants · '+list.filter(r=>!r.synced).length+' pending';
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
  const rows=(await all('samples')).filter(r=>!$('todayOnly').checked||todayRow(r)).sort((a,b)=>b.sample.capturedAt.localeCompare(a.sample.capturedAt));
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

go("home");try{updateLists();theme()}catch(e){notice('Interface initialization: '+e.message)}
(async()=>{try{db=await openDB();Object.assign(cfg,await get('settings','config')||{});let m=await get('master','item');if(m){master=m.rows;groups=m.groups;masterMeta=m.meta}$('url').value=cfg.url;$('key').value=cfg.key;$('name').value=cfg.name;$('mode').value=cfg.mode;startSeasons();theme();updateLists();await loadDraft();go('home');welcome();sync();if(currentPage==='barcode')renderSearch();if(master.length)$('progress').textContent='Ready · '+master.length.toLocaleString()+' cached items';if(!master.length||!masterMeta?.modified||Date.now()-Number((await get('settings','masterCheck'))||0)>86400000){refreshMaster(false).then(()=>{if(master.length)store('settings','masterCheck',Date.now()).catch(()=>{})})}setInterval(()=>{theme();sync();if(currentPage==='home'&&!document.hidden)status()},60000);if('serviceWorker'in navigator)navigator.serviceWorker.register('sw.js',{updateViaCache:'none'}).then(r=>r.update()).catch(()=>{})}catch(e){notice('Local storage unavailable: '+e.message)}})();