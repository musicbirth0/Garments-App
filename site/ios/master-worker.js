
'use strict';
const norm=s=>String(s||'').toLowerCase().replace(/[^a-z0-9]/g,''),trim=s=>String(s||'').trim();
const detailFields=[['Style 1','category5'],['Style 2','stringdesc1'],['Neck','stringdesc4'],['Fabric','stringdesc3']];
const alias={division:['division','div','divisionname'],section:['section','sec','sectionname'],vendor:['vendor','vendorname','supplier','suppliername'],dept:['dept','department','product'],code:['barcode','itembarcode','itemcode']};
const val=(r,k)=>{for(const x of alias[k]||[k])if(trim(r[x]))return trim(r[x]);return ''};
const vendorHeaders=['vendorname','suppliername','vendornamefull','partyname','accountname','vendor','supplier','party','name'];
function csvRows(text,vendors=false){const first=text.split(/\r?\n/,20);const candidates=[',',';','\t','|'];let delimiter=',',best=-1;for(const line of first){if(vendors?!/vendor|supplier|party|name/i.test(line):!/barcode|item[ _-]*code/i.test(line))continue;for(const d of candidates){let n=line.split(d).length;if(n>best){best=n;delimiter=d}}}let rows=[],row=[],cell='',quoted=false,keysItem=null;
const items=new Map(), pool=new Map();
function compact(x){
 if(!x)return '';
 if(pool.has(x))return pool.get(x);
 if(pool.size<32000)pool.set(x,x);
 return x
}
let codeColumns;
function consume(r){
 if(vendors){rows.push(r);return}
 if(!keysItem){
  if(r.some(x=>['barcode','itembarcode','itemcode'].includes(norm(x)))){
   keysItem=r.map(norm);
   codeColumns=alias.code.map(k=>keysItem.lastIndexOf(k)).filter(i=>i>=0)
  }
  return
 }
 const code=codeColumns.map(i=>trim(r[i])).find(Boolean);
 if(code)items.set(code,keysItem.map((k,i)=>k?compact(r[i]):''))
}
for(let i=0;i<text.length;i++){const c=text[i];if(c==='"'){if(quoted&&text[i+1]==='"'){cell+='"';i++}else quoted=!quoted}else if(!quoted&&c===delimiter){row.push(cell);cell=''}else if(!quoted&&(c==='\n'||c==='\r')){if(c==='\r'&&text[i+1]==='\n')i++;row.push(cell);if(row.some(x=>x.trim()))consume(row);row=[];cell=''}else {
 let start=i;
 while(i+1<text.length&&text[i+1]!=='"'&&(quoted||(text[i+1]!==delimiter&&text[i+1]!=='\r'&&text[i+1]!=='\n')))i++;
 cell+=text.slice(start,i+1)
}}if(quoted)throw Error('Unclosed CSV quote');if(cell||row.length){row.push(cell);consume(row)}if(vendors){
 const h=rows.findIndex(row=>row.some(k=>vendorHeaders.includes(norm(k))));
 if(h<0)throw Error('Vendor CSV needs a Vendor Name or Supplier Name column');
 const keys=rows[h].map(norm);
 if(keys.some(k=>['barcode','itembarcode','itemcode'].includes(k))&&keys.includes('division'))throw Error('Received Item Master instead of Vendor Master');
 const columns=vendorHeaders.map(k=>keys.indexOf(k)).filter(i=>i>=0);
 let records=0,blank=0;const names=new Map();
 for(let i=h+1;i<rows.length;i++){
  const row=rows[i];if(!row.some(x=>x.trim()))continue;
  if(row.length!==keys.length)throw Error('Unexpected columns in vendor record '+(i+1));
  const name=columns.map(j=>trim(row[j])).find(v=>v&&!/^null$/i.test(v));
  if(!name){blank++;continue}
  records++;
  const key=name.toLowerCase().replace(/\s+/g,' ');
  if(!names.has(key))names.set(key,name)
 }
 if(!names.size)throw Error('Vendor Master has no names');
 return {names:Array.from(names.values()).sort((a,b)=>a.localeCompare(b,undefined,{numeric:true,sensitivity:'base'})),records,blank}
}
if(!keysItem)throw Error('CSV requires Barcode or Item Code');
if(!items.size)throw Error('Master is empty');return {keys:keysItem,items}}
function indexRows(rows){const g={divisions:new Set,sections:Object.create(null),vendor:Object.create(null),dept:Object.create(null),category2:Object.create(null),category4:Object.create(null),category5:Object.create(null),stringdesc1:Object.create(null),stringdesc4:Object.create(null),stringdesc3:Object.create(null)};const add=(o,k,v)=>{if(v)(o[k]||(o[k]=new Set)).add(v)};for(const r of rows){let d=val(r,'division'),s=val(r,'section'),v=val(r,'vendor'),p=val(r,'dept');if(d)g.divisions.add(d);add(g.sections,d,s);add(g.vendor,JSON.stringify([d,s]),v);add(g.dept,JSON.stringify([d,s]),p);for(const k of ['category2','category4'])add(g[k],v,val(r,k));for(const [,k] of detailFields)add(g[k],JSON.stringify([d,s,p]),val(r,k))}const sorter=new Intl.Collator(undefined,{numeric:true,sensitivity:'base'});const sorted=set=>Array.from(set).sort(sorter.compare);g.divisions=sorted(g.divisions);for(const k of Object.keys(g))if(k!=='divisions')for(const x of Object.keys(g[k]))g[k][x]=sorted(g[k][x]);return g}

self.onmessage=async e=>{
 try {
 const bytes=new Uint8Array(await (e.data.blob||e.data).arrayBuffer());
 let encoding=bytes[0]===255&&bytes[1]===254?'utf-16le':bytes[0]===254&&bytes[1]===255?'utf-16be':'utf-8';
 if(encoding==='utf-8'&&bytes.length>8){if(bytes[1]===0&&bytes[3]===0)encoding='utf-16le';else if(bytes[0]===0&&bytes[2]===0)encoding='utf-16be'}
 const text=new TextDecoder(encoding).decode(bytes);
 self.postMessage({stage:'Importing CSV'});
 if(e.data.kind==='vendor'){self.postMessage(csvRows(text,true));return}
 const {keys,items}=csvRows(text);
 function* records(){
   const row=Object.create(null);
   for(const [code,values] of items){
     for(let i=0;i<keys.length;i++)if(keys[i])row[keys[i]]=values[i];
     row.code=code;
     yield row
   }
 }
 self.postMessage({stage:'Indexing '+items.size.toLocaleString()+' items'});
 const groups=indexRows(records());
 if(!groups.divisions.length)throw Error('Item Master has no Division column values. Check CSV headers.');
 const count=items.size;
 let batch=[];
 for(const [code,values] of items){
   values.push(code);
   batch.push(values);
   items.delete(code);
   if(batch.length===1024){self.postMessage({page:JSON.stringify(batch)});batch=[]}
 }
 if(batch.length)self.postMessage({page:JSON.stringify(batch)});
 self.postMessage({keys:[...keys,'code'],count,groups});
 }catch(e){self.postMessage({error:e.message||'Master import failed'})}
};