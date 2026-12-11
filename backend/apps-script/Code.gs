// Cloth O Fit master metadata and sample upload backend.
// Configure Script Properties before deployment. Never commit actual credentials.
function setup() {
  const p=PropertiesService.getScriptProperties();
  for(const k of ['FOLDER_ID','ACCESS_KEY','SHEET_ID','PHOTO_FOLDER_ID']) if(!p.getProperty(k)) throw new Error('Set '+k+' in Script Properties');
  DriveApp.getFolderById(p.getProperty('FOLDER_ID'));
  DriveApp.getFolderById(p.getProperty('PHOTO_FOLDER_ID'));
  const ss=SpreadsheetApp.openById(p.getProperty('SHEET_ID'));
  if(!ss.getSheetByName('Samples')) ss.insertSheet('Samples').appendRow(['ID','Received UTC','Vendor','Category','Rate','Design','Fabric','Notes','Photo URL']);
}
function json(x){return ContentService.createTextOutput(JSON.stringify(x)).setMimeType(ContentService.MimeType.JSON);}
function doPost(e){
  try{
    const p=PropertiesService.getScriptProperties(), q=JSON.parse(e.postData.contents), key=p.getProperty('ACCESS_KEY');
    if(!key||key.length<32||q.key!==key)return json({ok:false,error:'Unauthorized'});
    const folder=DriveApp.getFolderById(p.getProperty('FOLDER_ID'));
    if(q.action==='masters'){
      const files=folder.getFiles(), result={};
      while(files.hasNext()){
        const f=files.next(),n=f.getName(),t=/^im\b.*\.csv$/i.test(n)?'item':/^vendor master.*\.csv$/i.test(n)?'vendor':null;
        if(!t)continue;
        const modified=f.getLastUpdated().getTime();
        if(!result[t]||result[t].modified<modified)result[t]={name:n,id:f.getId(),modified:modified,size:f.getSize()};
      }
      return json({ok:true,masters:result});
    }
    if(q.action==='sample'){
      const s=q.sample||{},id=String(s.id||'');
      if(!/^[a-f0-9-]{36}$/i.test(id))return json({ok:false,error:'Invalid sample ID'});
      const lock=LockService.getScriptLock();lock.waitLock(20000);
      try{
        const sheet=SpreadsheetApp.openById(p.getProperty('SHEET_ID')).getSheetByName('Samples');
        if(sheet.getRange('A:A').createTextFinder(id).matchEntireCell(true).findNext())return json({ok:true,id:id});
        let url='';
        if(q.photo){
          if(typeof q.photo!=='string'||q.photo.length>2800000)return json({ok:false,error:'Photo too large'});
          let dir=DriveApp.getFolderById(p.getProperty('PHOTO_FOLDER_ID'));
          let existing=dir.getFilesByName(id+'.jpg');
          let file=existing.hasNext()?existing.next():dir.createFile(Utilities.newBlob(Utilities.base64Decode(q.photo),'image/jpeg',id+'.jpg'));
          url=file.getUrl();
        }
        const safe=x=>{let a=String(x==null?'':x).slice(0,2000);return /^[=+@\-\t\r\n]/.test(a)?"'"+a:a;};
        sheet.appendRow([id,new Date().toISOString(),safe(s.Vendor),safe(s.Category),safe(s.Rate),safe(s.Design),safe(s.Fabric),safe(s.Notes),url]);
        return json({ok:true,id:id});
      }finally{lock.releaseLock();}
    }
    return json({ok:false,error:'Unknown action'});
  }catch(err){return json({ok:false,error:'Request failed; check configuration and quotas'});}
}
