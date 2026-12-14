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
async function api(q){if(!validConfig(cfg.url,cfg.key))throw Error('Configure backend first');const controller=new AbortController(),t=setTimeout(()=>controller.abort(),120000);try{const r=await fetch(cfg.url,{method:'POST',headers:{'Content-Type':'text/plain;charset=UTF-8'},body:JSON.stringify({...q,key:cfg.key}),credentials:'omit',redirect:'follow',signal:controller.signal,cache:'no-store'});if(!r.ok)throw Error('Backend HTTP '+r.status);const data=await r.json();if(!data.ok)throw Error(data.error||'Backend rejected request');return data}finally{clearTimeout(t)}}
function el(tag,text,cls){let n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(cls)n.className=cls;return n}
const settingsIcon=$('ribbon').querySelector('[data-go="settings"] .navIcon').innerHTML,backIcon=$('back').innerHTML;
$('period').onchange=()=>status();
$('profile').onclick=()=>{$('settings').querySelector('details').open=true;$('name').focus()};
$('form').addEventListener('invalid',e=>{const d=e.target.closest('details');if(d)d.open=true},true);
let currentPage='home',scrollPositions={};function go(id){++filterRequest;const scan=id==="scan";if(scan)id="barcode";if(!$(id))return;scrollPositions[currentPage]=document.querySelector("main").scrollTop;currentPage=id;document.body.dataset.screen=id;$('openCamera').hidden=id!=='barcode';if(id==='barcode')renderSearch();document.querySelectorAll('.screen').forEach(s=>{s.hidden=s.id!==id;s.classList.remove('enter')});$(id).classList.add('enter');document.querySelectorAll('nav button').forEach(b=>b.classList.toggle('active',b.dataset.go===(scan?'scan':id)));$('pageTitle').textContent=({home:'Cloth O Fit',sample:'Create Sample',barcode:'Barcode Master',library:'Samples',masters:'Masters & sync',settings:'Settings'})[id];$('logo').hidden=id!=='home';$('subtitle').hidden=id!=='home';$('back').hidden=id==='home';$('back').innerHTML=id==='settings'?settingsIcon:backIcon;$('theme').hidden=id==='settings';$('notifications').hidden=true;document.querySelector("main").scrollTop=scan?0:(scrollPositions[id]||0);if(scan)$('scanner').click();if(id==='library'&&db)renderSamples().catch(e=>notice('Samples unavailable: '+e.message));if(id==='home'||id==='masters')status().catch(e=>notice('Storage: '+e.message))}
document.querySelectorAll('[data-go]').forEach(b=>b.onclick=()=>go(b.dataset.go));
function theme(){let light=cfg.mode==='Light'||cfg.mode==='Adaptive'&&new Date().getHours()>=6&&new Date().getHours()<18;document.body.classList.toggle('light',light);document.querySelector('meta[name=theme-color]').content=light?'#faf5ee':'#1b1918'}
$('theme').onclick=async()=>{cfg.mode=document.body.classList.contains('light')?'Dark':'Light';$('mode').value=cfg.mode;theme();await store('settings','config',cfg)};
$('mode').onchange=async()=>{cfg.mode=$('mode').value;theme();await store('settings','config',cfg)};
let countedMaster,vendorCount=0;
async function status(){if(!db)return;let allRows=await all('samples'),now=new Date(),rows=$('period').selectedIndex===0?allRows.filter(r=>new Date(r.sample.capturedAt)>=new Date(now.getFullYear(),now.getMonth(),1)):allRows,pending=allRows.filter(r=>!r.synced).length,connected=validConfig(cfg.url,cfg.key),vendors=countedMaster===master?vendorCount:new Set(master.map(r=>val(r,'vendor')).filter(Boolean)).size;countedMaster=master;vendorCount=vendors;$('profileName').textContent=$('greeting').textContent=cfg.name||'Your workspace';$('connection').textContent=connected?'Configured':'Setup required';$('masterStatus').textContent=master.length.toLocaleString();$('totalSamples').textContent=rows.length;$('vendorCount').textContent=vendors;$('pending').textContent=rows.filter(r=>!r.synced).length;$('sampleStatus').textContent=pending?pending+' samples pending sync':'All samples synced';$('masterConnection').textContent=connected?'Connection configured':'Setup required';$('masterPending').textContent=pending+' pending samples';$('noticeSync').textContent=pending?pending+' samples pending sync':'No pending samples'}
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
function applyField(k,x){$('f_'+k).value=x;if(k==='division')for(const n of ['section','vendor','category2','dept'])$('f_'+n).value='';if(k==='section')for(const n of ['vendor','category2','dept'])$('f_'+n).value='';if(k==='vendor'){$('f_category2').value='';$('sizes').value=''}updateLists()}
function clearDetails(){$('notes').value='';photoToken++;$('dgn').value=$('sizes').value=$('colors').value=$('rate').value=$('photo').value='';for(const [,k] of detailFields)$('f_'+k).value='';photo=thumb='';$('preview').hidden=true;updateLists()}
$('clear').onclick=()=>{if(!confirm('Clear current sample fields? Saved samples are not affected.'))return;for(const [,k] of fields)$('f_'+k).value='';clearDetails();updateLists()};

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
async function refreshMaster(manual=true){
 if(busy)return;
 if(!db){notice('Local storage is not ready');return}
 if(!validConfig(cfg.url,cfg.key)){if(manual)notice('Configure backend first');return}
 if(!navigator.onLine){if(manual)notice('Offline — using cached master');return}
 busy=true;$('refresh').disabled=true;
 let stage='Checking master';
 try{
 $('progress').textContent=stage+'…';
 const m=(await api({action:'masters'})).masters.item;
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
$('photo').onchange=async()=>{const token=++photoToken,f=$('photo').files[0];photo=thumb='';$('preview').hidden=true;if(!f)return;$('save').disabled=true;let u=URL.createObjectURL(f);try{const i=new Image;i.src=u;await i.decode();if(token!==photoToken)return;let a=photoJPEG(i,1400,.82);if(a.length>2400000)a=photoJPEG(i,1200,.55);if(a.length>2400000)throw Error('Photo too large');photo=a.split(',')[1];thumb=photoJPEG(i,360,.60).split(',')[1];$('preview').src=a;$('preview').hidden=false}catch(e){notice(e.message);$('photo').value=''}finally{URL.revokeObjectURL(u);$('save').disabled=false}};
const split=s=>[...new Set(s.split(',').map(trim).filter(Boolean))];
$('form').onsubmit=async e=>{e.preventDefault();if($('save').disabled)return;$('save').disabled=true;try{const [division,section,vendor,brand,dept]=fields.map(([,k])=>selected(k)),dgn=trim($('dgn').value),sizes=split($('sizes').value),colors=split($('colors').value),rate=Number($('rate').value);if(![division,section,vendor,brand,dept,dgn].every(Boolean)||!sizes.length||!colors.length||sizes.length>50||colors.length>50||sizes.length*colors.length>200||!$('rate').value||!Number.isFinite(rate)||rate<0)throw Error('Complete required fields and valid rate (max 200 combinations)');if(master.length){for(const k of ['division','section','dept'])if(!valuesFor(k).includes(selected(k)))throw Error('Select '+k+' from Item Master')}const sample={notes:trim($('notes').value),id:crypto.randomUUID(),Division:division,Section:section,Vendor:vendor,Brand:brand,Dept:dept,Category:dept,Design:dgn,category1:dgn,category2:brand,Rate:rate,sizes,colors,capturedAt:new Date().toISOString(),category5:selected('category5'),string_desc1:selected('stringdesc1'),string_desc4:selected('stringdesc4'),string_desc3:selected('stringdesc3')};const record={sample,photo,thumbnail:thumb,synced:false,backend:cfg.url};await store('samples',sample.id,record);clearDetails();notice('Sample saved locally');status();sync()}catch(e){notice(e.message)}finally{$('save').disabled=false}};
async function sync(){if(syncing||!navigator.onLine||!validConfig(cfg.url,cfg.key))return;syncing=true;$('sync').disabled=true;try{for(const r of await all('samples')){if(r.synced)continue;if(r.backend&&r.backend!==cfg.url){r.error='Different backend — restore original connection';await store('samples',r.sample.id,r);continue}try{let result=await api({action:'sample',sample:r.sample,photo:r.photo,thumbnail:r.thumbnail});if(result.id!==r.sample.id||result.rows!==r.sample.sizes.length*r.sample.colors.length)throw Error('Incomplete server confirmation');r.synced=true;r.error='';await store('samples',r.sample.id,r)}catch(e){r.error=e.message;await store('samples',r.sample.id,r);break}}}finally{syncing=false;$('sync').disabled=false;status();if(!$('library').hidden)renderSamples()}}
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
$('find').oninput=()=>renderSearch();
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
$('connect').onclick=async()=>{const u=trim($('url').value),k=trim($('key').value);if(!validConfig(u,k)){notice('Enter a valid Apps Script URL and private access key');return}if(cfg.url&&cfg.url!==u&&(await all('samples')).some(r=>!r.synced)&&!confirm('Pending samples belong to the original connection. Change backend anyway?'))return;try{const r=await fetch(u,{method:'POST',headers:{'Content-Type':'text/plain;charset=UTF-8'},body:JSON.stringify({action:'masters',key:k}),credentials:'omit',redirect:'follow',cache:'no-store'});const data=await r.json();if(!data.ok)throw Error(data.error||'Connection rejected');}catch(e){notice('Connection could not be verified: '+e.message);return}Object.assign(cfg,{url:u,key:k,name:trim($('name').value)});await store('settings','config',cfg);notice('Connection saved locally');status();sync();refreshMaster(false)};
$('qr').onchange=async()=>{try{const f=$('qr').files[0];if(!f)return;if(!('BarcodeDetector'in window))throw Error('QR image recognition is not supported here; enter URL and key manually');const bm=await createImageBitmap(f);let results;try{results=await new BarcodeDetector({formats:['qr_code']}).detect(bm)}finally{bm.close()}const q=JSON.parse(results[0]?.rawValue||'{}');if(q.type!=='cloth-o-fit-setup'||q.version!==1||!validConfig(q.url,q.key))throw Error('Invalid setup QR');$('url').value=q.url;$('key').value=q.key;notice('QR imported. Confirm Save connection.')}catch(e){notice(e.message)}};

const barcodeFilters={};let pickerState=null;
function openPicker(title,values,selectedValues,multi,custom,apply){pickerState={values:[...new Set(values.filter(Boolean))],chosen:new Set(selectedValues),multi,custom,apply};$('pickerTitle').textContent='Select '+title;$('pickerQuery').value='';$('picker').hidden=false;$('pickerApply').hidden=!multi;document.body.style.overflow='hidden';renderPicker()}
function closePicker(){$('picker').hidden=true;document.body.style.overflow='';document.activeElement?.blur();pickerState=null}
function renderPicker(){let p=pickerState;if(!p)return;const raw=trim($('pickerQuery').value),q=raw.toLowerCase(),matches=q?p.values.filter(x=>x.toLowerCase().includes(q)):p.values;$('pickerCount').textContent=matches.length.toLocaleString()+' options';let f=document.createDocumentFragment();for(const x of matches.slice(0,250)){const b=el('button',x);b.type='button';if(p.multi)b.append(el('span',p.chosen.has(x)?'✓':'○'));b.onclick=()=>{if(p.multi){p.chosen.has(x)?p.chosen.delete(x):p.chosen.add(x);b.lastElementChild.textContent=p.chosen.has(x)?'✓':'○';$('pickerApply').textContent='Apply ('+p.chosen.size+')'}else{p.apply(x);closePicker()}};f.append(b)}$('pickerList').replaceChildren(f);$('pickerAdd').replaceChildren();if(p.custom&&raw&&raw.length<=200&&!p.values.some(x=>x.toLowerCase()===q)){const b=el('button','Add new: '+raw);b.type='button';b.onclick=()=>{if(p.multi){p.values.push(raw);p.chosen.add(raw);$('pickerQuery').value='';renderPicker()}else{p.apply(raw);closePicker()}};$('pickerAdd').append(b)}$('pickerApply').textContent='Apply ('+p.chosen.size+')'}
let pickerFrame=0; $('pickerQuery').oninput=()=>{cancelAnimationFrame(pickerFrame);pickerFrame=requestAnimationFrame(renderPicker)};$('pickerClose').onclick=closePicker;$('picker').onclick=e=>{if(e.target===$('picker'))closePicker()};$('pickerApply').onclick=()=>{if(pickerState){pickerState.apply([...pickerState.chosen]);closePicker()}};
function openFieldPicker(label,k){const custom=!['division','section','dept'].includes(k);openPicker(label,valuesFor(k),[selected(k)],false,custom,x=>applyField(k,x))}
$('sizes').readOnly=true;$('sizes').onclick=()=>openPicker('Size',valuesFor('category4'),split($('sizes').value),true,true,v=>$('sizes').value=v.join(', '));
$('colors').readOnly=true;$('colors').onclick=()=>openPicker('Colour',['Black','White','Blue','Red','Green','Grey','Pink','Yellow','Beige','Brown','Navy','Maroon','Orange','Purple','Cream','Multicolour'],split($('colors').value),true,true,v=>$('colors').value=v.join(', '));
$('photoTile').onclick=()=>{if(photo&&confirm('Remove current photo?')){photoToken++;photo=thumb='';$('photo').value='';$('preview').hidden=true}else $('photo').click()};
function matchFilters(r,except){return Object.entries(barcodeFilters).every(([k,v])=>k===except||val(r,k).toLowerCase()===v.toLowerCase()||k==='code'&&trim(r.itemcode)===v)}
function paintFilters(){for(const k of ['code','category1','category2','mrp'])$('filter_'+k).textContent=barcodeFilters[k]||'Select / search'}
let filterRequest=0;
document.querySelectorAll('[data-filter]').forEach(b=>b.onclick=async()=>{
const token=++filterRequest,rows=master,k=b.dataset.filter,values=new Set,collator=new Intl.Collator(undefined,{numeric:true});
let n=0;for(const r of rows){
if(++n%1000===0){await new Promise(done=>setTimeout(done,0));if(token!==filterRequest||rows!==master)return}
if(matchFilters(r,k)){let v=val(r,k);if(v)values.add(v);if(k==='code'&&r.itemcode)values.add(r.itemcode)}}openPicker(b.querySelector('small').textContent,[...values].sort(collator.compare),[barcodeFilters[k]],false,k==='code',x=>{barcodeFilters[k]=x;paintFilters();renderSearch()})});
$('clearFilters').onclick=()=>{$('find').value='';deptFilter='All';++filterRequest;for(const k of Object.keys(barcodeFilters))delete barcodeFilters[k];paintFilters();renderSearch()};$('lookup').onclick=renderSearch;
$('scanner').onclick=()=>{if(!('BarcodeDetector'in window)){notice('Camera recognition is unavailable on this Safari version. Use Barcode / Item Code search.');return}$('scanner').classList.add('open');$('scanImage').click()};
$('scanImage').onchange=async()=>{try{const f=$('scanImage').files[0];if(!f)return;const image=await createImageBitmap(f);let result;try{result=await new BarcodeDetector().detect(image)}finally{image.close()}if(!result.length)throw Error('No barcode found');for(const k of Object.keys(barcodeFilters))delete barcodeFilters[k];$('find').value='';deptFilter='All';barcodeFilters.code=result[0].rawValue;paintFilters();renderSearch()}catch(e){notice(e.message)}finally{$('scanner').classList.remove('open');$('scanImage').value=''}};
$('back').onclick=()=>go('home');$('bell').onclick=()=>{$('notifications').hidden=!$('notifications').hidden};$('headerRefresh').onclick=()=>{$('refresh').click();go('masters')};$('masterSync').onclick=sync;$('checkWebUpdate').onclick=async()=>{try{const r=await navigator.serviceWorker?.getRegistration();await r?.update();const response=await fetch('../update.json?t='+Date.now(),{cache:'no-store'});if(!response.ok)throw Error('Version unavailable');const release=await response.json();if(!Number.isInteger(release.versionCode))throw Error('Invalid version');if(release.versionCode>50){notice('New version '+release.versionName+' available. Save your work and reopen the app.')}else{notice('Cloth O Fit 3.4.1 is up to date')}}catch(e){notice('Update unavailable offline')}};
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

go("home");try{updateLists();theme()}catch(e){notice('Interface initialization: '+e.message)}
(async()=>{try{db=await openDB();Object.assign(cfg,await get('settings','config')||{});let m=await get('master','item');if(m){master=m.rows;groups=m.groups;masterMeta=m.meta}$('url').value=cfg.url;$('key').value=cfg.key;$('name').value=cfg.name;$('mode').value=cfg.mode;theme();updateLists();go('home');welcome();sync();if(currentPage==='barcode')renderSearch();if(master.length)$('progress').textContent='Ready · '+master.length.toLocaleString()+' cached items';if(!master.length||!masterMeta?.modified||Date.now()-Number((await get('settings','masterCheck'))||0)>86400000){refreshMaster(false).then(()=>{if(master.length)store('settings','masterCheck',Date.now()).catch(()=>{})})}setInterval(()=>{theme();sync()},60000);if('serviceWorker'in navigator)navigator.serviceWorker.register('sw.js',{updateViaCache:'none'}).then(r=>r.update()).catch(()=>{})}catch(e){notice('Local storage unavailable: '+e.message)}})();