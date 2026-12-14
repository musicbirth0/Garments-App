// Cloth O Fit v2. Configure private folder IDs and access key in Script Properties.
function props(){return PropertiesService.getScriptProperties();}
function setup(){
  const p=props();
  for(const k of ['FOLDER_ID','PHOTO_FOLDER_ID','VENDORS_FOLDER_ID','ACCESS_KEY']) if(!p.getProperty(k))throw new Error('Missing '+k);
  if(p.getProperty('ACCESS_KEY').length<32)throw new Error('ACCESS_KEY must be at least 32 characters');
  for(const k of ['FOLDER_ID','PHOTO_FOLDER_ID','VENDORS_FOLDER_ID'])DriveApp.getFolderById(p.getProperty(k)).getName();
  console.log('Cloth O Fit v2 configuration verified');
}
function json(x){return ContentService.createTextOutput(JSON.stringify(x)).setMimeType(ContentService.MimeType.JSON);}
function doGet(){return json({ok:true,app:'Cloth O Fit',version:10,status:'API Connected'});}
function safe(x){let a=String(x==null?'':x).trim().slice(0,2000);return /^[=+@\-\t\r\n]/.test(a)?"'"+a:a;}
function required(x,name){const a=String(x==null?'':x).trim();if(!a||a.length>200)throw new Error('Invalid '+name);return a;}
function choices(a,name){if(!Array.isArray(a))throw new Error('Select '+name);const v=[...new Set(a.map(x=>required(x,name)))];if(!v.length||v.length>50)throw new Error('Invalid '+name);return v;}
function hash(s){return Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256,s,Utilities.Charset.UTF_8).map(b=>('0'+((b+256)%256).toString(16)).slice(-2)).join('');}
function folder(parent,name){const a=parent.getFoldersByName(name);if(!a.hasNext())return parent.createFolder(name);const f=a.next();if(a.hasNext())throw new Error('Duplicate date folders');return f;}
function workbook(dir,name){
  const a=dir.getFilesByName(name);let f=null;
  while(a.hasNext()){const x=a.next();if(x.getMimeType()===MimeType.GOOGLE_SHEETS){if(f)throw new Error('Duplicate vendor workbooks');f=x;}}
  if(f)return SpreadsheetApp.openById(f.getId());
  const ss=SpreadsheetApp.create(name);DriveApp.getFileById(ss.getId()).moveTo(dir);return ss;
}
function productSheet(ss,vendor,brand,dept,date){
  // Brand suffix only when required to keep the header accurate.
  const base=dept.replace(/[\[\]:*?\/\\]/g,' ').trim().slice(0,85)||'Product';
  let name=base, sh=ss.getSheetByName(name);
  if(sh&&(sh.getRange('C1').getDisplayValue()!==vendor||sh.getRange('J1').getDisplayValue()!==brand||sh.getRange('C2').getDisplayValue()!==dept)){
    name=base.slice(0,65)+' - '+brand.replace(/[\[\]:*?\/\\]/g,' ').slice(0,20)+' '+hash(dept+'|'+brand).slice(0,8);sh=ss.getSheetByName(name);
  }
  if(sh){if(sh.getRange('C1').getDisplayValue()!==vendor||sh.getRange('J1').getDisplayValue()!==brand||sh.getRange('C2').getDisplayValue()!==dept)throw new Error('Sheet identity conflict');sh.getRange('C3:J3').setValues([['dept','category1','category4','string_desc5','category5','string_desc1','string_desc4','string_desc3']]);return sh;}
  const all=ss.getSheets();sh=all.length===1&&all[0].getLastRow()===0?all[0].setName(name):ss.insertSheet(name);
  sh.getRange('B1').setValue('Vendor Name');sh.getRange('C1:H1').merge().setNumberFormat('@').setValue(safe(vendor));
  sh.getRange('I1').setValue('Brand');sh.getRange('J1:L1').merge().setNumberFormat('@').setValue(safe(brand));
  sh.getRange('M1').setValue('Date');sh.getRange('N1:P1').merge().setNumberFormat('@').setValue(date);
  sh.getRange('C2').setNumberFormat('@').setValue(safe(dept));
  sh.getRange('C3:J3').setValues([['dept','category1','category4','string_desc5','category5','string_desc1','string_desc4','string_desc3']]);
  sh.getRange('B4:K4').setValues([['Photo','Product (Dept)','Dgn no','Size','Colour','Style 1','Style 2','Neck','Fab','Rate']]);
  sh.getRange('B1:P1').setBackground('#30164b').setFontColor('#ffffff').setFontWeight('bold');
  sh.getRange('B3:K3').setBackground('#e8d9f6').setFontColor('#4c3267');
  sh.getRange('B4:K4').setBackground('#7542a2').setFontColor('#ffffff').setFontWeight('bold').setHorizontalAlignment('center');
  sh.setColumnWidth(2,190);sh.setColumnWidths(3,9,115);sh.setFrozenRows(4);sh.hideColumns(1);return sh;
}
function masters(p){
  const files=DriveApp.getFolderById(p.getProperty('FOLDER_ID')).getFiles(), result={};
  while(files.hasNext()){const f=files.next(),n=f.getName(),t=/^im\b.*\.csv$/i.test(n)?'item':/^vendor master.*\.csv$/i.test(n)?'vendor':null;if(!t)continue;const modified=f.getLastUpdated().getTime();if(!result[t]||result[t].modified<modified)result[t]={name:n,id:f.getId(),modified:modified,size:f.getSize()};}
  return result;
}
function saveSample(p,q,ctx){
  const s=q.sample||{},id=String(s.id||'');
  if(!/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id))throw new Error('Invalid sample ID');
  const vendor=required(s.Vendor,'vendor'),brand=required(s.Brand,'brand'),dept=required(s.Dept,'department');
  const sizes=choices(s.sizes,'sizes'),colors=choices(s.colors,'colours');
  if(sizes.length*colors.length>200)throw new Error('Maximum 200 combinations per submission');
  const rate=Number(s.Rate);if(s.Rate==null||String(s.Rate).trim()===''||!Number.isFinite(rate)||rate<0)throw new Error('Invalid rate');
  const captured=new Date(s.capturedAt);if(!Number.isFinite(captured.getTime()))throw new Error('Invalid capture date');
  const date=Utilities.formatDate(captured,'Asia/Kolkata','dd-MM-yyyy');
  const photoText=q.photo==null?'':q.photo;
  if(typeof photoText!=='string'||photoText.length>2600000)throw new Error('Compressed JPEG required (under 1.95 MB)');
  function jpeg(encoded,limit){if(typeof encoded!=='string'||encoded.length>limit)throw new Error('Invalid JPEG size');const data=Utilities.base64Decode(encoded);if(data.length<4||(data[0]&255)!==255||(data[1]&255)!==216)throw new Error('JPEG required');return data;}
  const bytes=photoText?jpeg(photoText,2600000):null;
  const thumbnail=bytes&&q.thumbnail?jpeg(q.thumbnail,180000):null;
  const lock=ctx?null:LockService.getScriptLock();if(lock)lock.waitLock(25000);
  try{
    const division=String(s.Division||'').trim()?required(s.Division,'division'):'Unassigned Division';
    const dateDir=once(ctx,'date:'+date,()=>folder(DriveApp.getFolderById(p.getProperty('VENDORS_FOLDER_ID')),date));
    const dir=once(ctx,JSON.stringify(['division',date,division]),()=>folder(dateDir,division));
    // A retry of a sample partially written before this migration must reuse its original workbook.
    const legacyKey=JSON.stringify(['legacy',date,vendor]);
    const legacy=once(ctx,legacyKey,()=>{
      const files=dateDir.getFilesByName(vendor);let book=null;
      while(files.hasNext()){const f=files.next();if(f.getMimeType()===MimeType.GOOGLE_SHEETS){if(book)throw new Error('Duplicate vendor workbooks');book=SpreadsheetApp.openById(f.getId());}}
      return book;
    });
    let oldSheet=null;
    if(legacy){
      for(const sheet of legacy.getSheets()){
        if(sheet.getLastRow()<5)continue;
        const match=sheet.getRange(5,1,sheet.getLastRow()-4,1).createTextFinder(id+'|').matchCase(true).findNext();
        if(match&&match.getDisplayValue().startsWith(id+'|')){oldSheet=sheet;break;}
      }
    }
    const ss=oldSheet?legacy:once(ctx,JSON.stringify(['book',date,division,vendor]),()=>workbook(dir,vendor));
    const sh=oldSheet||once(ctx,JSON.stringify(['sheet',date,division,vendor,brand,dept]),()=>productSheet(ss,vendor,brand,dept,date));
    let blob=null;
    if(bytes){
      const root=DriveApp.getFolderById(p.getProperty('PHOTO_FOLDER_ID'));
      const photoDate=once(ctx,JSON.stringify(['photoDate',date]),()=>folder(root,date));
      const photos=once(ctx,JSON.stringify(['photos',date,division,vendor]),()=>folder(folder(photoDate,division),vendor));
      const prefix=dept.trim().toLowerCase().replace(/[^a-z0-9]+/g,'_').replace(/^_+|_+$/g,'').slice(0,80)||'product_'+hash(dept).slice(0,8);
      let photo=null,max=0;
      const inventory=once(ctx,'inventory:'+photos.getId(),()=>{
        const list=[];const files=photos.getFiles();
        while(files.hasNext()){const file=files.next();list.push({file,name:file.getName(),description:file.getDescription()});}
        return list;
      });
      for(const item of inventory){
        const name=item.name;
        if(item.description==='ClothOFit:'+id)photo=item.file;
        if(name.startsWith(prefix+' ')){const m=name.slice(prefix.length+1).match(/^(\d+)\.jpg$/i);if(m)max=Math.max(max,Number(m[1]));}
      }
      if(!photo){
        const legacy=root.getFilesByName(id+'.jpg');
        const name=prefix+' '+(max+1)+'.jpg';
        let existing=legacy.hasNext()?legacy.next():null;
        // Recover only this sample's earlier photo on retry; leave unrelated historical files untouched.
        if(!existing){
          const oldFolders=photoDate.getFoldersByName(vendor);
          while(oldFolders.hasNext()&&!existing){
            const oldFolder=oldFolders.next();
            if(oldFolder.getId()===photos.getId())continue;
            const oldFiles=oldFolder.getFiles();
            while(oldFiles.hasNext()){
              const f=oldFiles.next();
              if(f.getDescription()==='ClothOFit:'+id||f.getName()===id+'.jpg'){existing=f;break;}
            }
          }
        }
        if(existing){photo=existing;photo.setDescription('ClothOFit:'+id);photo.moveTo(photos);photo.setName(name);}
        else{photo=photos.createFile(Utilities.newBlob(bytes,'image/jpeg',id+'.jpg'));photo.setDescription('ClothOFit:'+id);photo.setName(name);}
      }
      if(photo.getName()===id+'.jpg')photo.setName(prefix+' '+(max+1)+'.jpg');
      if(!inventory.some(x=>x.description==='ClothOFit:'+id))inventory.push({file:photo,name:photo.getName(),description:'ClothOFit:'+id});
      blob=thumbnail?Utilities.newBlob(thumbnail,'image/jpeg','thumbnail.jpg'):photo.getBlob();
    }
    let total=0;
    const last=sh.getLastRow(),keys=last>=5?sh.getRange(5,1,last-4,1).getDisplayValues():[];
    const lookup=new Map(keys.map((r,i)=>[r[0],i+5]));
    const images=blob?new Set(sh.getImages().filter(im=>im.getAnchorCell().getColumn()===2).map(im=>im.getAnchorCell().getRow())):new Set();
    const additions=[],targets=[];let next=Math.max(5,last+1);
    const hasContext=!!(s.Division||s.Section);
    if(hasContext)once(ctx,'context:'+ss.getId()+':'+sh.getSheetId(),()=>sh.getRange('L4:M4').setValues([['Division','Section']]).setBackground('#7542a2').setFontColor('#ffffff').setFontWeight('bold'));
    for(const colour of colors)for(const size of sizes){
      const key=id+'|'+hash(JSON.stringify([size,colour])).slice(0,24);
      let row=lookup.get(key);
      if(!row){row=next++;const data=[key,'',safe(dept),safe(s.category1??s.Cat1),safe(size),safe(colour),safe(s.category5??s.cat5),safe(s.string_desc1??s.Des2),safe(s.string_desc4??s.Des4),safe(s.string_desc3??s.des3),rate];if(hasContext)data.push(safe(s.Division),safe(s.Section));additions.push(data);}
      targets.push(row);
    }
    if(next-1>sh.getMaxRows())sh.insertRowsAfter(sh.getMaxRows(),Math.max(50,next-1-sh.getMaxRows()));
    if(additions.length){
      const first=next-additions.length;
      sh.getRange(first,3,additions.length,8).setNumberFormat('@');
      if(hasContext)sh.getRange(first,12,additions.length,2).setNumberFormat('@');
      sh.getRange(first,1,additions.length,hasContext?13:11).setValues(additions);
      sh.setRowHeights(first,additions.length,blob?170:42);
      sh.getRange(first,2,additions.length,hasContext?12:10).setVerticalAlignment('middle').setWrap(true).setBorder(true,true,true,true,true,true,'#ddd1e8',SpreadsheetApp.BorderStyle.SOLID);
      sh.getRange(first,11,additions.length,1).setNumberFormat('0.00');
    }
    for(const row of targets){
      if(blob&&!images.has(row)){const im=sh.insertImage(blob,2,row);const w=im.getWidth(),h=im.getHeight(),scale=Math.min(175/Math.max(1,w),155/Math.max(1,h));im.setWidth(Math.max(1,Math.round(w*scale))).setHeight(Math.max(1,Math.round(h*scale))).setAnchorCellXOffset(5).setAnchorCellYOffset(5);}
      total++;
    }
    if(!ctx)SpreadsheetApp.flush();return {ok:true,id:id,rows:total,workbook:ss.getId(),sheet:sh.getName()};
  }finally{if(lock)lock.releaseLock();}
}
function once(ctx,key,create){if(!ctx)return create();if(!ctx.has(key))ctx.set(key,create());return ctx.get(key);}
function saveBatch(p,q){
  if(!Array.isArray(q.samples)||!q.samples.length||q.samples.length>5)throw new Error('Invalid batch');
  const count=q.samples.reduce((n,x)=>n+(Array.isArray(x.sample?.sizes)?x.sample.sizes.length:0)*(Array.isArray(x.sample?.colors)?x.sample.colors.length:0),0);
  if(count>200)throw new Error('Maximum 200 combinations per batch');
  const lock=LockService.getScriptLock();lock.waitLock(25000);
  try{
    const ctx=new Map(),results=[];
    for(const sample of q.samples){
      try{results.push(saveSample(p,sample,ctx));}
      catch(e){console.error(String(e));results.push({ok:false,id:String(sample.sample?.id||''),error:'Sample save failed — retry or inspect Apps Script Executions'});ctx.clear();}
    }
    SpreadsheetApp.flush();return {ok:true,results};
  }finally{lock.releaseLock();}
}
function doPost(e){
  try{
    const p=props(),q=JSON.parse(e.postData.contents),key=p.getProperty('ACCESS_KEY');
    if(!key||key.length<32||q.key!==key)return json({ok:false,error:'Unauthorized'});
    if(q.action==='masters')return json({ok:true,masters:masters(p)});
    if(q.action==='web_master_info')return json({ok:true,chunkSize:2097152});
    if(q.action==='web_master'){
      const m=masters(p)[q.kind];
      if(!m||String(q.id)!==m.id||Number(q.modified)!==m.modified)throw new Error('Invalid master selection');
      const offset=Number(q.offset),limit=Number(q.limit)===2097152?2097152:262144;
      if(!Number.isSafeInteger(offset)||offset<0||offset>=m.size||offset%limit!==0)throw new Error('Invalid master offset');
      const f=DriveApp.getFileById(m.id);
      if(f.getLastUpdated().getTime()!==m.modified)throw new Error('Master changed; retry');
      const response=UrlFetchApp.fetch('https://www.googleapis.com/drive/v3/files/'+encodeURIComponent(m.id)+'?alt=media',{headers:{Authorization:'Bearer '+ScriptApp.getOAuthToken(),Range:'bytes='+offset+'-'+Math.min(m.size-1,offset+limit-1)},muteHttpExceptions:true});
      if(response.getResponseCode()!==206&&!(response.getResponseCode()===200&&offset===0&&m.size<=limit))throw new Error('Master chunk unavailable');
      const bytes=response.getContent();
      if(bytes.length!==Math.min(limit,m.size-offset))throw new Error('Invalid master chunk');
      return json({ok:true,offset:offset,data:Utilities.base64Encode(bytes),next:offset+bytes.length,size:m.size});
    }
    if(q.action==='sample')return json(saveSample(p,q));
    if(q.action==='sample_batch')return json(saveBatch(p,q));
    return json({ok:false,error:'Unknown action'});
  }catch(err){console.error(String(err));const m=String(err);const reason=/permission|access|authoriz/i.test(m)?'Backend permission denied — check Drive and Sheets authorization':/quota|limit|too many|timeout|lock/i.test(m)?'Backend busy or quota exceeded — retry shortly':/Invalid |Select |Maximum |JPEG |Compressed /i.test(m)?'Sample validation failed — check fields and photo':/duplicate|identity conflict/i.test(m)?'Backend folder or sheet identity conflict — check duplicate names':'Backend save failed — inspect Apps Script Executions log';return json({ok:false,error:reason});}
}
