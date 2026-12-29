package com.garments.app;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends androidx.activity.ComponentActivity {
    private int WHITE=0xfffaf4ff, MUTED=0xffd5c5eb; private static final int PURPLE=0xff6153ad;
    private static final int ITEM=101,VENDOR=102,PHOTO=103;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ExecutorService lookupIo=Executors.newSingleThreadExecutor();
    private final ExecutorService metricsIo=Executors.newSingleThreadExecutor();
    private final ExecutorService sampleIo=Executors.newSingleThreadExecutor();
    private final ExecutorService imageIo=Executors.newSingleThreadExecutor();
    private int photoRequest=0;
    private final ExecutorService uploadIo=Executors.newSingleThreadExecutor();
    private final ExecutorService pickerIo=Executors.newSingleThreadExecutor();
    private volatile String sampleUploadStatus="Samples saved locally; ready to sync";
    private final java.util.concurrent.atomic.AtomicLong preloadRevision=new java.util.concurrent.atomic.AtomicLong();
    private SQLiteDatabase db;
    private LinearLayout root, body;
    private TextView status;
    private EditText rate; private String selectedVendor="", selectedBrand="", selectedDept=""; private final Map<String,String> attributes=new LinkedHashMap<>(); private final Set<String> sizes=new LinkedHashSet<>(), colours=new LinkedHashSet<>(); private LinearLayout sampleFields; private boolean syncing=false; private int formGeneration=0;
    private ImageView photoView;
    private Bitmap photo, originalPhoto;
    private EditText scanCode;
    private Runnable scanLookup;
    private android.content.SharedPreferences sources;
    private volatile boolean refreshing=false;
    private final ExecutorService updateIo=Executors.newSingleThreadExecutor();
    private boolean checkingUpdate,downloadingUpdate,checkingSetup;
    private long lastUpdateCheck;
    private File pendingUpdate;
    private final android.os.Handler refreshTimer=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refreshTick=new Runnable(){public void run(){refreshMasters(false);syncSamples();refreshTimer.postDelayed(this,15*60*1000L);}};
    private boolean light=false;
    private String page="Home";
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);if(b!=null)pendingCapture=(File)b.getSerializable("capture");

        getWindow().setStatusBarColor(0xff191a29);
        getWindow().setNavigationBarColor(0xff191a29);
        db=openOrCreateDatabase("cloth_fit_v1.db",MODE_PRIVATE,null);
        db.enableWriteAheadLogging();
        db.execSQL("CREATE TABLE IF NOT EXISTS studio_draft(id INTEGER PRIMARY KEY,data TEXT NOT NULL,photo BLOB)");
        db.execSQL("CREATE TABLE IF NOT EXISTS items (code TEXT PRIMARY KEY, data TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS vendors (id INTEGER PRIMARY KEY, data TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS samples (id INTEGER PRIMARY KEY, data TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS sample_options (grp TEXT NOT NULL, value TEXT NOT NULL COLLATE NOCASE, PRIMARY KEY(grp,value)) WITHOUT ROWID");
        db.execSQL("CREATE TABLE IF NOT EXISTS sample_index_meta (id INTEGER PRIMARY KEY, version INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS barcode_search (code TEXT PRIMARY KEY, dgn TEXT COLLATE NOCASE, brand TEXT COLLATE NOCASE, mrp TEXT COLLATE NOCASE, itemcode TEXT COLLATE NOCASE)");
        db.execSQL("CREATE INDEX IF NOT EXISTS bs_dgn ON barcode_search(dgn)");
        db.execSQL("CREATE INDEX IF NOT EXISTS bs_brand ON barcode_search(brand)");
        db.execSQL("CREATE INDEX IF NOT EXISTS bs_mrp ON barcode_search(mrp)");
        db.execSQL("CREATE INDEX IF NOT EXISTS bs_itemcode ON barcode_search(itemcode)");
        sources=getSharedPreferences("master_sources",MODE_PRIVATE);
        sources.edit().remove("entry_division").remove("entry_section").remove("entry_vendor").remove("entry_dept").remove("entry_category2").apply();
        currentScreen=new java.lang.ref.WeakReference<>(this);
        light=resolveTheme(themeMode());
        applySystemBars();
        show("Home");
        if(b==null) openShortcut(getIntent());
        warmVendorOptions();
        refreshMasters(false);
        refreshTimer.postDelayed(refreshTick,15*60*1000L);
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        openShortcut(intent);
    }
    private void openShortcut(Intent intent){
        String action=intent.getAction();
        if("com.garments.app.CREATE".equals(action))navigate("New Sample");
        if("com.garments.app.SCAN".equals(action))navigate("Scan");
    }
    public String userName(){return sources.getString("user_display_name","");}
    public boolean saveUserName(String raw){String n=raw.trim();if(n.isEmpty()||n.length()>80)return false;sources.edit().putString("user_display_name",n).apply();return true;}
    public String themeMode(){return sources.getString("theme_mode",sources.getBoolean("light_theme",true)?"Light":"Dark");}
    private boolean resolveTheme(String mode){
        if("Adaptive".equals(mode)){int hour=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);return hour>=6&&hour<18;}
        return "Light".equals(mode);
    }
    public void setThemeMode(String mode){
        if(!Arrays.asList("Light","Dark","Adaptive").contains(mode))return;
        sources.edit().putString("theme_mode",mode).apply();applyPreferredTheme();
    }
    private void applyPreferredTheme(){
        light=resolveTheme(themeMode());
        WHITE=light?0xff12283d:0xfff2faff;MUTED=light?0xff526b80:0xffb4cddd;
        sources.edit().putBoolean("light_theme",light).apply();
        applySystemBars();ComposeWorkspace.changeTheme(this,light);
    }
    private final Runnable themeTick=new Runnable(){public void run(){
        if(sources!=null&&"Adaptive".equals(themeMode())&&resolveTheme("Adaptive")!=light)applyPreferredTheme();
        refreshTimer.postDelayed(this,60000L);
    }};
    private void applySystemBars(){
        getWindow().setStatusBarColor(light?0xfffaf5ee:0xff1b1918);
        getWindow().setNavigationBarColor(light?0xfffaf5ee:0xff1b1918);
        if(android.os.Build.VERSION.SDK_INT>=29){getWindow().setStatusBarContrastEnforced(false);getWindow().setNavigationBarContrastEnforced(false);}
        androidx.core.view.WindowInsetsControllerCompat controller=androidx.core.view.WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(light);controller.setAppearanceLightNavigationBars(light);
    }
    private static final int TEAL=0xff865417;
    private int surface(){return light?0xfffffbf6:0xffdce1eb;}
    private int outline(){return light?0xffe4d7c5:0xfff0f3fa;}
    private GradientDrawable panel(int fill,int edge,int radius){
        GradientDrawable d=new GradientDrawable();if(!light&&fill==surface()){d.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);d.setColors(new int[]{0xffead7b7,0xffdde3ed});}else d.setColor(fill);d.setCornerRadius(dp(radius));if(edge!=0)d.setStroke(dp(1),edge);return d;
    }
    private android.graphics.drawable.Drawable glass(boolean accent){
        if(accent)return panel(TEAL,0,13);
        GradientDrawable base=panel(surface(),outline(),16);
        GradientDrawable shine=new GradientDrawable();shine.setColor(light?0xffffffff:0xd9ffffff);shine.setCornerRadius(dp(3));
        android.graphics.drawable.LayerDrawable layers=new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{base,shine});
        layers.setLayerGravity(1,Gravity.TOP|Gravity.FILL_HORIZONTAL);layers.setLayerHeight(1,dp(3));layers.setLayerInset(1,dp(9),dp(4),dp(9),0);
        return layers;
    }
    private android.graphics.drawable.Drawable ripple(int fill,int border,int radius){
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x2275cfc5),panel(fill,border,radius),null);
    }
    private TextView heading(String text,int size){TextView t=label(text,size,WHITE);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
    private void section(String text){add(body,heading(text,17),22);}
    private Button secondary(String text,Runnable action){Button b=button(text,action);b.setTextColor(light?WHITE:0xff302c38);b.setBackground(ripple(surface(),outline(),12));return b;}
    private Button selector(String text,Runnable action){Button b=secondary(text+"   ›",action);b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);b.setPadding(dp(16),dp(10),dp(14),dp(10));return b;}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setClipChildren(false);l.setClipToPadding(false);return l;}
    private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private void add(LinearLayout l,View v,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);l.addView(v,p);}
    private Button button(String s,Runnable a){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(light?WHITE:0xff302c38);b.setTextSize(14);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setBackground(ripple(surface(),outline(),12));b.setMinHeight(dp(50));b.setMinimumHeight(dp(50));b.setPadding(dp(14),dp(10),dp(14),dp(10));b.setStateListAnimator(null);b.setElevation(dp(3));b.setOnTouchListener((v,event)->{int action=event.getActionMasked();if(action==android.view.MotionEvent.ACTION_DOWN||action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL){float tapScale=action==android.view.MotionEvent.ACTION_DOWN?.97f:1f;v.animate().cancel();v.animate().scaleX(tapScale).scaleY(tapScale).setDuration(70).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();}return false;});b.setOnClickListener(v->a.run());return b;}
    private LinearLayout card(String title,String subtitle){LinearLayout c=vertical();c.setPadding(dp(18),dp(16),dp(18),dp(16));c.setBackground(glass(false));c.setElevation(dp(light?5:7));TextView cardTitle=heading(title,18);if(!light)cardTitle.setTextColor(0xff302c38);c.addView(cardTitle);TextView detail=label(subtitle,13,light?MUTED:0xff48424a);detail.setLineSpacing(dp(3),1);add(c,detail,6);add(body,c,12);return c;}
    private void show(String p){
        dismissPicker();page=p;WHITE=light?0xff12283d:0xfff2faff;MUTED=light?0xff526b80:0xffb4cddd;
        scanCode=null;scanLookup=null;status=null;
        ComposeWorkspace.mount(this,p,light);
    }
    private final ArrayDeque<String> trail=new ArrayDeque<>();
    public Map<String,String> duplicateRow;
    public String libraryScope="All",libraryStart="",libraryFocus="";
    public void openLibrary(String scope,String start,String id){
        libraryScope=scope;libraryStart=start;libraryFocus=id;
        navigate("Samples");
    }
    public void backPage(){show(trail.isEmpty()?"Home":trail.removeLast());}
    private void rememberPage(String next){
        if(next.equals("Home"))trail.clear();
        else if(!page.equals(next)){
            trail.remove(page);trail.addLast(page);
            if(trail.size()>10)trail.removeFirst();
        }
    }
    public void navigate(String p){if(!page.equals(p)){rememberPage(p);show(p);}}
    public boolean connectedNetwork(){return online();}
    public String lastUpload(){
        long ts=sources.getLong("lastUploaded",0L);
        return ts==0?"No upload recorded":android.text.format.DateUtils.getRelativeTimeSpanString(ts).toString();
    }
    public void scanTone(){
        try{
            android.media.ToneGenerator t=new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC,42);
            t.startTone(android.media.ToneGenerator.TONE_PROP_BEEP,90);
            refreshTimer.postDelayed(t::release,180);
        }catch(RuntimeException ignored){}
    }
    public String recentChoices(String field){return sources.getString("choices_"+field,"[]");}
    public void rememberChoice(String field,String value){
        try{
            JSONArray old=new JSONArray(recentChoices(field)),next=new JSONArray().put(value);
            for(int i=0;i<old.length()&&next.length()<5;i++)if(!value.equals(old.optString(i)))next.put(old.optString(i));
            sources.edit().putString("choices_"+field,next.toString()).apply();
        }catch(Exception ignored){}
    }
    public void navigateFromRibbon(String p){if(page.equals(p))return;rememberPage(p);dismissPicker();page=p;WHITE=light?0xff12283d:0xfff2faff;MUTED=light?0xff526b80:0xffb4cddd;scanCode=null;scanLookup=null;status=null;ComposeWorkspace.mountRibbon(this,p,light);}
    public String metric(String table){return number(table.equals("pending")?pending():count(table));}
    public void loadMetrics(java.util.function.Consumer<Map<String,String>> callback){metricsIo.execute(()->{Map<String,String> m=new HashMap<>();for(String t:new String[]{"samples","vendors","items","pending"})m.put(t,metric(t));runOnUiThread(()->{if(!isDestroyed())callback.accept(m);});});}
    // A local Home preference only. The sample library and upload queue use all rows.
    public long recentCutoff(){return sources.getLong("recent_hidden_through",0L);}
    public void setRecentCutoff(long id){sources.edit().putLong("recent_hidden_through",id).apply();}
    public void studioMetrics(boolean month,java.util.function.Consumer<Map<String,String>> done){
        metricsIo.execute(()->{
            java.time.Instant start=java.time.LocalDate.now().withDayOfMonth(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant();
            java.time.LocalDate today=java.time.LocalDate.now();
            Set<String> dailyVendors=new HashSet<>();long daily=0,unsent=0,variants=0;
            long total=0,waiting=0,allPending=0;
            Map<String,String> m=new HashMap<>();
            m.put("draft",count("studio_draft")>0?"yes":"no");
            Set<String> vendorsInRange=new HashSet<>();
            int[] days=new int[7];int recent=0;
            try(Cursor c=db.rawQuery("SELECT data,id FROM samples ORDER BY id DESC",null)){
                while(c.moveToNext())try{
                    JSONObject row=new JSONObject(c.getString(0));
                    if(recent<3){
                        m.put("recentId"+recent,Long.toString(c.getLong(1)));
                        m.put("design"+recent,row.optString("Design","Sample"));
                        m.put("photo"+recent,row.optString("Photo",""));recent++;
                    }
                    java.time.Instant captured=java.time.Instant.parse(row.optString("capturedAt"));
                    long ago=today.toEpochDay()-captured.atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay();
                    if(ago>=0&&ago<7)days[6-(int)ago]++;
                    if(ago==0){
                        daily++;if(!row.optBoolean("synced"))unsent++;
                        String name=cleanKey(row.optString("Vendor"));if(!name.isEmpty())dailyVendors.add(name);
                        JSONArray sz=row.optJSONArray("sizes"),cl=row.optJSONArray("colors");
                        variants+=Math.max(1,sz==null?1:sz.length())*Math.max(1,cl==null?1:cl.length());
                    }
                    if(!row.optBoolean("synced"))allPending++;if(month&&captured.isBefore(start))continue;
                    total++;vendorsInRange.add(cleanKey(row.optString("Vendor")));
                    if(!row.optBoolean("synced"))waiting++;
                }catch(Exception ignored){}
            }
            for(int i=0;i<7;i++)m.put("day"+i,Integer.toString(days[i]));
            m.put("today",number(daily));m.put("vendorsToday",number(dailyVendors.size()));m.put("pendingToday",number(unsent));m.put("variants",number(variants));
            m.put("allPending",number(allPending));vendorsInRange.remove("");m.put("rangeVendors",number(vendorsInRange.size()));m.put("range",Boolean.toString(month));m.put("samples",number(total));m.put("pending",number(waiting));m.put("items",metric("items"));
            runOnUiThread(()->{if(!isDestroyed())done.accept(m);});
        });
    }
    public String masterStatus(int req){return refreshLabel(req);}
    public boolean configured(){return !sources.getString("api_url","").isEmpty();}
    public String versionLabel(){return Updates.currentName(this);}
    public String transitionName(){String s=sources.getString("nav_transition","Silk Glide");return "Zoom Flow".equals(s)?"Cross Fade":s;}
    public void setTransition(String name){sources.edit().putString("nav_transition",name).apply();}
    public String connectionUrl(){return sources.getString("api_url","");}
    public boolean saveConnection(String u,String k){
        if(!u.matches("https://script\\.google\\.com/macros/s/[A-Za-z0-9_-]+/exec")||(k.isEmpty()?sources.getString("api_key","").length()<32:k.length()<32)||k.length()>512)return false;
        android.content.SharedPreferences.Editor e=sources.edit().putString("api_url",u);if(!k.isEmpty())e.putString("api_key",k);e.apply();refreshMasters(true);syncSamples();return true;
    }
    private Updates.Release availableUpdate;
    public boolean hasUpdate(){return availableUpdate!=null;}
    public String updateMessage(){return availableUpdate==null?"No newer published update detected.":"Update available: "+availableUpdate.name+" — "+availableUpdate.notes;}
    public void installAvailableUpdate(){if(availableUpdate!=null)downloadUpdate(availableUpdate);}
    private static final String DOWNLOAD_PAGE="https://musicbirth0.github.io/Garments-App/";
    public void shareDownload(){
        Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT,"Cloth O Fit")
            .putExtra(Intent.EXTRA_TEXT,"Get Cloth O Fit for Android and iPhone\n"+DOWNLOAD_PAGE);
        try{startActivity(Intent.createChooser(share,"Share app link"));}
        catch(ActivityNotFoundException e){
            new AlertDialog.Builder(this).setTitle("Share app link").setMessage(DOWNLOAD_PAGE)
                .setPositiveButton("Copy link",(d,w)->{
                    ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                    if(clipboard!=null){clipboard.setPrimaryClip(ClipData.newPlainText("Cloth O Fit",DOWNLOAD_PAGE));toast("App link copied");}
                }).setNegativeButton("Cancel",null).show();
        }
    }

    public void action(String name){
        switch(name){
            case "theme":setThemeMode(light?"Dark":"Light");break;
            case "setup":scanSetup();break;case "share":showSetupQr();break;case "configure":navigate("Connection");break;
            case "update":checkUpdates(true);break;case "item":pick(ITEM);break;case "vendor":pick(VENDOR);break;
            case "refresh":refreshMasters(true);break;case "sync":syncSamples();break;
        }
    }
    public View legacyContent(String p){
        body=vertical();body.setPadding(dp(16),dp(8),dp(16),dp(24));
        switch(p){case "Barcode":barcode();break;case "Samples":samples();break;case "New Sample":newSample();break;}
        return body;
    }
    private void warmVendorOptions(){lookupIo.execute(()->{try{
        boolean migration=!persistentIndexReady();
        if(migration&&!refreshing)progress(0,"Preparing offline master index…",true,false);
        ensureSampleIndex();
        options("vendor","","","");
        if(migration&&!refreshing)progress(100,"Offline master index ready",false,false);
    }catch(Exception e){if(!refreshing)progress(0,"Master index: "+e.getMessage(),false,true);}});}
    public void loadOptions(String field,String vendor,String brand,String dept,java.util.function.Consumer<List<String>> success,java.util.function.Consumer<String> failure){
        List<String> ready=readyOptions(field,vendor,brand,dept);if(ready!=null){success.accept(ready);return;}
        lookupIo.execute(()->{try{List<String> list=options(field,vendor,brand,dept);runOnUiThread(()->{if(!isDestroyed())success.accept(list);});}catch(Exception e){runOnUiThread(()->{if(!isDestroyed())failure.accept(e.getMessage());});}});
    }
    public void beginComposeSample(){
        photoRequest++;formGeneration++;selectedVendor="";selectedBrand="";selectedDept="";attributes.clear();sizes.clear();colours.clear();clearCut();photo=null;originalPhoto=null;photoView=null;
    }
    private CutoutEditor.Edit edit;
    private CutoutEditor.Detector quickDetector;
    private void clearCut(){
        edit=null;
        if(quickDetector!=null){quickDetector.cancel();quickDetector=null;}
    }
    public int quickBackground(){return edit==null||edit.mask==null?0:edit.color;}
    public void quickPhoto(int choice,Runnable finished){
        if(photo==null||quickDetector!=null){finished.run();return;}
        final int request=++photoRequest,generation=formGeneration;
        CutoutEditor.Edit prior=edit;
        Bitmap input=prior==null?photo:prior.source;
        int color=choice==0?(prior==null?Color.WHITE:prior.color):choice;
        float tilt=prior==null?0:prior.angle;
        java.util.function.BiConsumer<Bitmap,String> render=(mask,message)->{
            quickDetector=null;
            if(isDestroyed()||request!=photoRequest||generation!=formGeneration){finished.run();return;}
            if(mask==null){toast(message);finished.run();return;}
            imageIo.execute(()->{
                CutoutEditor.Edit next=new CutoutEditor.Edit(input,mask,color,tilt,prior==null?new Matrix():prior.frame);
                runOnUiThread(()->{
                    if(!isDestroyed()&&request==photoRequest&&generation==formGeneration&&page.equals("New Sample")){
                        edit=next;photo=next.flat;
                        if(composePhotoChanged!=null)composePhotoChanged.run();
                    }
                    finished.run();
                });
            });
        };
        if(choice!=0&&prior!=null&&prior.mask!=null)render.accept(prior.mask,"");
        else{
            quickDetector=new CutoutEditor.Detector(this,input,imageIo,render);
            quickDetector.start();
        }
    }
    private Runnable composePhotoChanged;
    public void watchPhoto(Runnable callback){composePhotoChanged=callback;}
    public Bitmap currentPhoto(){return photo;}
    public void removeComposePhoto(){photoRequest++;clearCut();photo=null;originalPhoto=null;if(composePhotoChanged!=null)composePhotoChanged.run();}
    private File pendingCapture;
    public void captureComposePhoto(boolean gallery){
        photoRequest++;
        if(gallery){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,104);}
        else if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0){
            requestPermissions(new String[]{android.Manifest.permission.CAMERA},309);
        }else try{
            File dir=new File(getCacheDir(),"capture");
            dir.mkdirs();
            pendingCapture=File.createTempFile("garment-", ".jpg",dir);
            Uri output=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".updates",pendingCapture);
            Intent take=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,output);
            take.setClipData(ClipData.newRawUri("Photo",output));
            take.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(take,PHOTO);
        }catch(Exception e){
            if(pendingCapture!=null)pendingCapture.delete();
            pendingCapture=null;toast("Camera unavailable");
        }
    }
    private void loadGarment(Uri uri,File capture){
        int request=++photoRequest,generation=formGeneration;
        imageIo.execute(()->{
            try{
                ImageDecoder.Source input=capture!=null?ImageDecoder.createSource(capture):ImageDecoder.createSource(getContentResolver(),uri);
                Bitmap decoded=ImageDecoder.decodeBitmap(input,(decoder,info,src)->{
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    float scale=Math.min(1f,1400f/Math.max(w,h));
                    decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
                });
                runOnUiThread(()->{
                    if(isDestroyed()||request!=photoRequest||generation!=formGeneration||!page.equals("New Sample"))return;
                    clearCut();photo=originalPhoto=decoded;
                    if(photoView!=null)photoView.setImageBitmap(photo);
                    if(composePhotoChanged!=null)composePhotoChanged.run();
                });
            }catch(Exception e){runOnUiThread(()->{if(!isDestroyed()&&request==photoRequest)toast("Photo could not be opened");});}
            finally{if(capture!=null)capture.delete();}
        });
    }
    public void editComposePhoto(){editBackground();}
    public void saveComposeSample(String vendor,String brand,String dept,Map<String,String> values,Set<String> selectedSizes,Set<String> selectedColours,String price){
        selectedVendor=vendor;selectedBrand=brand;selectedDept=dept;attributes.clear();attributes.putAll(values);sizes.clear();sizes.addAll(selectedSizes);colours.clear();colours.addAll(selectedColours);
        rate=new EditText(this);rate.setText(price);saveSample();
    }
    // One local, recoverable form per device. The form and the saved sample
    // change in the same SQLite transaction so a crash cannot replay a save.
    private Bitmap cachedDraftImage;
    private byte[] cachedDraftBytes;
    public void restoreForm(java.util.function.Consumer<Map<String,String>> ready){
        int epoch=formGeneration,request=photoRequest;
        sampleIo.execute(()->{
            Map<String,String> form=new HashMap<>();
            Bitmap decoded=null;
            try(Cursor c=db.rawQuery("SELECT data,photo FROM studio_draft WHERE id=1",null)){
                if(c.moveToFirst()){
                    JSONObject obj=new JSONObject(c.getString(0));
                    Iterator<String> keys=obj.keys();
                    while(keys.hasNext()){String k=keys.next();form.put(k,obj.optString(k));}
                    if(!c.isNull(1)){
                        byte[] b=c.getBlob(1);decoded=BitmapFactory.decodeByteArray(b,0,b.length);
                        cachedDraftImage=decoded;cachedDraftBytes=b;
                    }
                }
            }catch(Exception e){toast("Draft could not be read");}
            final Bitmap restored=decoded;
            runOnUiThread(()->{
                if(isDestroyed()||epoch!=formGeneration||!page.equals("New Sample"))return;
                if(request==photoRequest){clearCut();photo=restored;originalPhoto=restored;}
                ready.accept(form);
            });
        });
    }
    public void stashForm(Map<String,String> data,Bitmap image){
        if(sampleIo.isShutdown())return;
        sampleIo.execute(()->{
            try{
                if(data.isEmpty()&&image==null){
                    db.delete("studio_draft",null,null);cachedDraftImage=null;cachedDraftBytes=null;return;
                }
                if(cachedDraftImage!=image){
                    if(image==null)cachedDraftBytes=null;
                    else{
                        ByteArrayOutputStream out=new ByteArrayOutputStream();
                        if(!image.compress(Bitmap.CompressFormat.JPEG,84,out))throw new IOException();
                        if(out.size()>1700000){out.reset();image.compress(Bitmap.CompressFormat.JPEG,55,out);}
                        if(out.size()>1800000)throw new IOException();
                        cachedDraftBytes=out.toByteArray();
                    }
                    cachedDraftImage=image;
                }
                ContentValues cv=new ContentValues();cv.put("id",1);cv.put("data",new JSONObject(data).toString());
                cv.put("photo",cachedDraftBytes);
                if(db.replace("studio_draft",null,cv)<0)throw new IOException();
            }catch(Exception ex){toast("Draft could not be saved. Check storage and photo size.");}
        });
    }
    private static String cleanKey(String v){return v.trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);}
    private String purchaseKey(String vendor,String design){
        return "paid.v1."+new JSONArray(Arrays.asList(cleanKey(vendor),cleanKey(design))).toString();
    }
    public void rememberPurchase(String vendor,String design,String raw){
        String key=purchaseKey(vendor,design);
        if(raw.isEmpty())sources.edit().remove(key).apply();else sources.edit().putString(key,raw).apply();
    }
    private JSONObject lastQuote(String vendor,String design){
        try(Cursor c=db.rawQuery("SELECT data FROM samples ORDER BY id DESC",null)){
            while(c.moveToNext()){
                JSONObject row=new JSONObject(c.getString(0));
                if(cleanKey(vendor).equals(cleanKey(row.optString("Vendor")))&&cleanKey(design).equals(cleanKey(row.optString("Design"))))return row;
            }
        }catch(Exception e){throw new IllegalStateException("Sample history unavailable",e);}
        return null;
    }
    public void history(String vendor,String design,java.util.function.Consumer<Map<String,String>> ready){
        metricsIo.execute(()->{
            Map<String,String> result=new HashMap<>();
            try{
                JSONObject last=lastQuote(vendor,design);
                if(last!=null){
                    result.put("quote",last.optString("Rate"));
                    result.put("date",last.optString("capturedAt").split("T")[0]);
                }
                String paid=sources.getString(purchaseKey(vendor,design),"");
                if(!paid.isEmpty()){result.put("paid",paid);result.put("source","entered locally");}
                else{
                    Set<String> rates=new HashSet<>();
                    try(Cursor c=db.rawQuery("SELECT i.data FROM barcode_search b JOIN items i ON b.code=i.code WHERE b.dgn=? COLLATE NOCASE",new String[]{design.trim()})){
                        while(c.moveToNext()){
                            JSONObject r=new JSONObject(c.getString(0));
                            if(!cleanKey(vendor).equals(cleanKey(val(r,"vendor","vendorname","supplier","suppliername"))))continue;
                            String raw=val(r,"lastpurchaserate","previouspurchaserate","purchaserate","lastpurchaseprice").replace(",","").replace("₹","").trim();
                            if(raw.matches("[0-9]+(\\.[0-9]+)?"))rates.add(new java.math.BigDecimal(raw).stripTrailingZeros().toPlainString());
                        }
                    }
                    if(rates.size()==1){result.put("paid",rates.iterator().next());result.put("source","Item Master");}
                    if(rates.size()>1)result.put("mixed","yes");
                }
            }catch(Exception e){result.put("error","Rate history unavailable");}
            runOnUiThread(()->{if(!isDestroyed())ready.accept(result);});
        });
    }
    private static String localDate(JSONObject row){
        try{return java.time.Instant.parse(row.optString("capturedAt")).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString();}
        catch(Exception e){return "";}
    }
    private static boolean matchesSample(JSONObject o,String id,Map<String,String> filter){
        String scope=filter.getOrDefault("scope","All");
        if(scope.equals("Synced")&&!o.optBoolean("synced")||scope.equals("Pending")&&o.optBoolean("synced"))return false;
        String from=filter.getOrDefault("from",""),to=filter.getOrDefault("to","");
        if(!from.isEmpty()||!to.isEmpty()){
            String d=localDate(o);
            if(d.isEmpty()||d.compareTo(from)<0||!to.isEmpty()&&d.compareTo(to)>0)return false;
        }
        String q=filter.getOrDefault("q","").trim().toLowerCase(Locale.ROOT);
        if(!q.isEmpty()){
            StringBuilder text=new StringBuilder();
            for(String key:new String[]{"Design","Vendor","Brand","Dept","Category","Section","Division"})text.append(o.optString(key)).append(' ');
            String hay=text.toString().toLowerCase(Locale.ROOT);
            for(String term:q.split("\\s+"))if(!hay.contains(term))return false;
        }
        return true;
    }
    public void catalogue(Uri uri,Map<String,String> filter,Set<String> chosen){
        if(uri==null)return;
        toast("Preparing photo catalogue…");
        io.execute(()->{
            java.time.LocalDate date=java.time.LocalDate.now();
            String sql="SELECT data,id FROM samples ORDER BY id DESC";
            android.graphics.pdf.PdfDocument pdf=new android.graphics.pdf.PdfDocument();
            try(Cursor rows=db.rawQuery(sql,null)){
                Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
                android.graphics.pdf.PdfDocument.Page sheet=null;
                int n=0;
                while(rows.moveToNext()){
                    JSONObject r=new JSONObject(rows.getString(0));
                    String id=rows.getString(1);
                    if(!chosen.isEmpty()?!chosen.contains(id):!matchesSample(r,id,filter))continue;
                    if(n%4==0){
                        if(sheet!=null)pdf.finishPage(sheet);
                        sheet=pdf.startPage(new android.graphics.pdf.PdfDocument.PageInfo.Builder(595,842,n/4+1).create());
                        Canvas c=sheet.getCanvas();c.drawColor(0xfffffbf5);
                        p.setColor(0xff35291f);p.setFakeBoldText(true);p.setTextSize(22);c.drawText("Cloth O Fit",30,40,p);
                        p.setTextSize(11);p.setFakeBoldText(false);c.drawText("SAMPLE CATALOGUE    /    "+date+(chosen.isEmpty()?"    /    "+filter.get("scope"):"    /    Selection"),30,62,p);
                        c.drawText("Page "+(n/4+1),516,40,p);
                    }
                    Canvas c=sheet.getCanvas();int y=83+184*(n%4);
                    p.setColor(0xffefe1cd);c.drawRoundRect(28,y,567,y+170,12,12,p);
                    p.setColor(Color.WHITE);c.drawRoundRect(29,y+1,566,y+169,11,11,p);
                    String path=r.optString("Photo","");Bitmap bmp=null;
                    if(!path.isEmpty()&&new File(path).getCanonicalPath().startsWith(getFilesDir().getCanonicalPath()+"/")){
                        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeFile(path,opt);
                        opt.inSampleSize=1;while(Math.max(opt.outHeight,opt.outWidth)/opt.inSampleSize>640)opt.inSampleSize*=2;
                        opt.inJustDecodeBounds=false;bmp=BitmapFactory.decodeFile(path,opt);
                    }
                    if(bmp!=null){
                        float scale=Math.min(139f/bmp.getWidth(),146f/bmp.getHeight());
                        float w=bmp.getWidth()*scale,h=bmp.getHeight()*scale;
                        c.drawBitmap(bmp,null,new RectF(110-w/2,y+85-h/2,110+w/2,y+85+h/2),p);
                        bmp.recycle();
                    }else{p.setColor(0xff796246);p.setTextSize(11);c.drawText("No photo",80,y+85,p);}
                    String[] lines={r.optString("Design"),r.optString("Vendor")+"  ·  "+r.optString("Brand"),r.optString("Dept",r.optString("Category"))+"  ·  "+r.optString("Division"),"Sizes   "+joined(r,"sizes"),"Colours   "+joined(r,"colors"),"Sample rate   ₹"+r.optString("Rate")+"     /     "+r.optString("capturedAt").split("T")[0]};
                    for(int i=0;i<lines.length;i++){
                        android.text.TextPaint ink=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
                        ink.setTextSize(i==0?17:12);ink.setFakeBoldText(i==0||i==5);ink.setColor(i==5?0xff89531a:0xff292427);
                        c.drawText(android.text.TextUtils.ellipsize(lines[i],ink,348,android.text.TextUtils.TruncateAt.END).toString(),198,y+30+i*23,ink);
                    }
                    n++;
                }
                if(sheet==null){toast("No samples for this period");return;}
                pdf.finishPage(sheet);
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){pdf.writeTo(out);}
                toast("PDF saved · "+n+" samples");
            }catch(Exception e){toast("Catalogue export failed. Check storage and try again.");}finally{try{pdf.close();}catch(Exception ignored){}}
        });
    }
    private static String joined(JSONObject r,String key)throws JSONException{
        JSONArray a=r.optJSONArray(key);return a==null?r.optString(key):a.join(", ").replace("\"","");
    }
    private static boolean isToday(JSONObject r,java.time.LocalDate d){
        try{return java.time.Instant.parse(r.optString("capturedAt")).atZone(java.time.ZoneId.systemDefault()).toLocalDate().equals(d);}catch(Exception ignored){return false;}
    }
    public void saveEntrySample(boolean approved,Map<String,String> values,Set<String> selectedSizes,Set<String> selectedColours,String price,java.util.function.Consumer<Boolean> done){
        String div=values.getOrDefault("division",""),sec=values.getOrDefault("section",""),vendor=values.getOrDefault("vendor",""),dept=values.getOrDefault("dept",""),brand=values.getOrDefault("category2","").trim(),design=values.getOrDefault("category1","").trim();
        Bitmap captured=photo;
        if(div.isEmpty()||sec.isEmpty()||vendor.isEmpty()||dept.isEmpty()||design.isEmpty()||selectedSizes.isEmpty()||selectedColours.isEmpty()||brand.isEmpty()){toast("Complete division, section, vendor, brand, product, DGN, size and colour");done.accept(false);return;}
        final double amount;
        try{amount=Double.parseDouble(price);if(!Double.isFinite(amount)||amount<0||selectedSizes.size()>50||selectedColours.size()>50||selectedSizes.size()*selectedColours.size()>200)throw new Exception();}
        catch(Exception e){toast("Enter a valid rate and maximum 200 combinations");done.accept(false);return;}
        sampleIo.execute(()->{
            boolean ok=false;String msg="✓  Sample saved locally";
            File f=null;
            try{
                if(!approved&&lastQuote(vendor,design)!=null){
                    runOnUiThread(()->{
                        if(isDestroyed()||isFinishing()||!page.equals("New Sample"))return;
                        new AlertDialog.Builder(this).setTitle("Possible duplicate")
                            .setMessage(vendor+" · "+design+" is already saved. Save another sample for this design?")
                            .setPositiveButton("Save another",(dialog,which)->saveEntrySample(true,values,selectedSizes,selectedColours,price,done))
                            .setNegativeButton("Review",(dialog,which)->done.accept(false))
                            .setOnCancelListener(dialog->done.accept(false)).show();
                    });
                    return;
                }
                JSONObject o=new JSONObject();String id=UUID.randomUUID().toString();
                o.put("id",id);o.put("Division",div);o.put("Section",sec);o.put("Vendor",vendor);o.put("Brand",brand);o.put("Dept",dept);o.put("Category",dept);o.put("Design",design);o.put("Rate",amount);
                for(Map.Entry<String,String> e:values.entrySet())if(!Arrays.asList("division","section","vendor","dept").contains(e.getKey()))o.put(e.getKey(),e.getValue());
                o.put("sizes",new JSONArray(selectedSizes));o.put("colors",new JSONArray(selectedColours));o.put("capturedAt",java.time.Instant.now().toString());o.put("synced",false);
                if(captured!=null){f=new File(getFilesDir(),id+".jpg");ByteArrayOutputStream bytes=new ByteArrayOutputStream();Bitmap image=captured;float scale=Math.min(1f,1400f/Math.max(image.getWidth(),image.getHeight()));if(scale<1)image=Bitmap.createScaledBitmap(image,Math.max(1,Math.round(image.getWidth()*scale)),Math.max(1,Math.round(image.getHeight()*scale)),true);
                image.compress(Bitmap.CompressFormat.JPEG,82,bytes);if(bytes.size()>1800000){bytes.reset();image.compress(Bitmap.CompressFormat.JPEG,55,bytes);}if(bytes.size()>1800000)throw new IOException("Photo too large");
                try(FileOutputStream out=new FileOutputStream(f)){bytes.writeTo(out);}o.put("Photo",f.getAbsolutePath());}
                ContentValues cv=new ContentValues();cv.put("data",o.toString());db.beginTransaction();
                try{db.insertOrThrow("samples",null,cv);db.delete("studio_draft",null,null);db.setTransactionSuccessful();}
                finally{db.endTransaction();}
                cachedDraftBytes=null;cachedDraftImage=null;ok=true;
            }catch(Exception e){if(f!=null)f.delete();msg="Save failed: "+e.getMessage();}
            final boolean success=ok;final String message=msg;runOnUiThread(()->{if(isDestroyed())return;if(success){photoRequest++;clearCut();photo=null;originalPhoto=null;storeSampleDefaults(values);if(composePhotoChanged!=null)composePhotoChanged.run();}done.accept(success);toast(message);if(success)syncSamples();});
        });
    }
    private void more(){
        card("Workspace settings","Manage your connection, appearance and app version.");
        section("Device setup");
        add(body,selector("Scan setup QR",()->scanSetup()),8);
        add(body,selector("Show setup QR",()->showSetupQr()),8);
        add(body,selector("Backend connection",()->configureApi()),8);
        section("Appearance");
        add(body,selector("Theme  •  "+(light?"Light":"Dark"),()->{light=!light;sources.edit().putBoolean("light_theme",light).apply();show("More");}),8);
        section("App updates");
        card("Cloth ‘O’ Fit", "Installed version "+Updates.currentName(this));
        add(body,button("Check for updates",()->checkUpdates(true)),8);
        add(body,secondary("Masters & Sync",()->show("Masters")),8);
    }
    private long count(String table){return android.database.DatabaseUtils.queryNumEntries(db,table);}
    private void tile(LinearLayout row,String icon,String title,String value,boolean accent,Runnable action){
        LinearLayout c=vertical();c.setBackground(glass(accent));c.setPadding(dp(14),dp(12),dp(12),dp(12));c.setMinimumHeight(dp(116));
        int ink=accent?Color.WHITE:WHITE;int kind=title.contains("Vendor")?5:title.contains("Samples")?1:title.contains("Sync")?6:2;c.addView(new IconView(kind,ink),new LinearLayout.LayoutParams(dp(29),dp(29)));add(c,label(title,14,ink),6);TextView num=label(value,26,ink);num.setTypeface(null,Typeface.BOLD);c.addView(num);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(4),0,dp(4),0);row.addView(c,lp);c.setOnClickListener(v->action.run());
    }
    private String number(long n){return java.text.NumberFormat.getIntegerInstance(new Locale("en","IN")).format(n);}
    private void shortcut(LinearLayout row,String icon,String name,Runnable action){
        LinearLayout t=vertical();t.setGravity(Gravity.CENTER);t.setPadding(dp(4),dp(13),dp(4),dp(13));t.setBackground(glass(false));t.addView(new IconView(name.contains("Barcode")?2:name.contains("Vendor")?5:3,WHITE),new LinearLayout.LayoutParams(dp(26),dp(26)));TextView tx=label(name,12,WHITE);tx.setGravity(Gravity.CENTER);add(t,tx,5);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(4),0,dp(4),0);row.addView(t,lp);t.setOnClickListener(v->action.run());
    }
    private void actionTile(LinearLayout row,String title,String sub,int kind,int fill,int ink,Runnable action){
        LinearLayout t=vertical();t.setBackground(ripple(fill,0,18));t.setPadding(dp(16),dp(16),dp(14),dp(14));t.setMinimumHeight(dp(119));t.addView(new IconView(kind,ink),new LinearLayout.LayoutParams(dp(30),dp(30)));TextView name=label(title,16,ink);name.setTypeface(Typeface.create("sans-serif-medium",0));add(t,name,10);add(t,label(sub,12,ink),4);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(4),0,dp(4),0);row.addView(t,lp);t.setOnClickListener(v->action.run());
    }
    private void home(){
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        add(body,heading(hour<12?"Good morning":hour<17?"Good afternoon":"Good evening",27),14);
        add(body,label("Your garment workspace",14,MUTED),4);
        section("Quick actions");
        LinearLayout a=new LinearLayout(this);
        actionTile(a,"Barcode Master","Find an item",2,0xffe8e3fc,0xff4e3c92,()->show("Barcode"));
        actionTile(a,"New Sample","Capture a garment",1,0xffe0e8fb,0xff364e89,()->show("New Sample"));add(body,a,10);
        LinearLayout b=new LinearLayout(this);
        actionTile(b,"Masters & Sync","Manage master files",3,0xfff6e2d4,0xff8a4d24,()->show("Masters"));
        actionTile(b,"Samples","Browse saved samples",1,0xffdcefe8,0xff326957,()->show("Samples"));add(body,b,10);
        section("Workspace overview");
        LinearLayout first=new LinearLayout(this);tile(first,"","Total Vendors",number(count("vendors")),false,()->show("Masters"));tile(first,"","Total Samples",number(count("samples")),false,()->show("Samples"));add(body,first,10);
        LinearLayout second=new LinearLayout(this);tile(second,"","Pending Sync",number(pending()),false,()->show("Masters"));tile(second,"","Item Master",number(count("items")),false,()->show("Barcode"));add(body,second,10);
        LinearLayout c=card("Sync status",pending()==0?"No pending samples":"Pending samples: "+number(pending()));
        add(c,label("Item master  •  "+refreshLabel(ITEM),12,MUTED),8);add(c,secondary("Open sync workspace",()->show("Masters")),10);
    }
    private EditText field(String hint){EditText e=new EditText(this);e.setTextColor(WHITE);e.setHintTextColor(MUTED);e.setHint(hint);e.setSingleLine(true);e.setPadding(dp(14),dp(12),dp(14),dp(12));e.setBackground(glass(false));e.setElevation(dp(2));add(body,e,10);return e;}
    private final ExecutorService barcodeIo=Executors.newSingleThreadExecutor();
    private final ExecutorService barcodeOptionIo=Executors.newSingleThreadExecutor();
    private final android.util.LruCache<String,List<String>> barcodeOptionsCache=new android.util.LruCache<>(64);
    private final android.util.LruCache<String,List<Map<String,String>>> barcodeResultsCache=new android.util.LruCache<>(8);
    private final java.util.concurrent.atomic.AtomicLong barcodeResultGeneration=new java.util.concurrent.atomic.AtomicLong();
    private String searchCacheKey(String field,Map<String,String> filters,String query){
        return itemGeneration.get()+":"+field+":"+new JSONObject(new java.util.TreeMap<>(filters)).toString()+":"+query;
    }
    private final java.util.concurrent.atomic.AtomicLong barcodeOptionGeneration=new java.util.concurrent.atomic.AtomicLong();
    private java.util.function.Consumer<String> scanResult;
    public void watchBarcodeScan(java.util.function.Consumer<String> listener){scanResult=listener;}
    public void launchBarcodeScan(){
        try{new com.google.zxing.integration.android.IntentIntegrator(this).setCaptureActivity(PortraitScannerActivity.class).setPrompt("Align the barcode inside the frame").setBeepEnabled(false).setOrientationLocked(true).initiateScan();}
        catch(Exception e){if(scanResult!=null)scanResult.accept("");toast("Scanner unavailable: "+e.getMessage());}
    }
    private static void indexBarcode(android.database.sqlite.SQLiteStatement stmt,String code,JSONObject o){
        Map<String,String> row=new HashMap<>();Iterator<String> keys=o.keys();
        while(keys.hasNext()){String key=keys.next(),value=o.optString(key,"").trim();if(!value.isEmpty()&&!value.equalsIgnoreCase("null"))row.put(norm(key),value);}
        String mrp=firstValue(row,"mrp","maximumretailprice","retailprice");
        try{if(!mrp.isEmpty())mrp=new java.math.BigDecimal(mrp.replace(",","")).stripTrailingZeros().toPlainString();}catch(Exception ignored){}
        stmt.clearBindings();stmt.bindString(1,code);stmt.bindString(2,firstValue(row,"category1","dgnno","designno","design"));stmt.bindString(3,firstValue(row,"category2","brand"));stmt.bindString(4,mrp);stmt.bindString(5,firstValue(row,"itemcode","itemid","barcode"));stmt.executeInsert();
    }
    private String barcodeColumn(String field){switch(field){case "DGN No.":return "dgn";case "Brand":return "brand";case "MRP":return "mrp";default:return "code";}}
    private void barcodeWhere(Map<String,String> filters,String exclude,List<String> args,StringBuilder sql){
        for(Map.Entry<String,String> e:filters.entrySet()){
            if(e.getKey().equals(exclude)||e.getValue().isEmpty())continue;
            if(e.getKey().startsWith("_"))continue;String col=barcodeColumn(e.getKey());
            if(col.equals("code")){sql.append(" AND (code=? COLLATE NOCASE OR itemcode=? COLLATE NOCASE)");args.add(e.getValue());args.add(e.getValue());}
            else{sql.append(" AND "+col+"=?");args.add(e.getValue());}
        }
    }
    public void barcodeOptions(String field,Map<String,String> filters,String query,java.util.function.Consumer<List<String>> success,java.util.function.Consumer<String> failure){
        final long token=barcodeOptionGeneration.incrementAndGet();
        barcodeOptionIo.execute(()->{if(token!=barcodeOptionGeneration.get())return;try{
            ensureSampleIndex();String cacheKey=searchCacheKey(field,filters,query.trim().toLowerCase(Locale.ROOT));List<String> cached=barcodeOptionsCache.get(cacheKey);if(cached!=null){runOnUiThread(()->{if(!isDestroyed()&&token==barcodeOptionGeneration.get())success.accept(cached);});return;}String col=barcodeColumn(field);
            List<String> args=new ArrayList<>();StringBuilder where=new StringBuilder(" WHERE 1=1");barcodeWhere(filters,field,args,where);
            String q=query.trim().toLowerCase(Locale.ROOT);
            String order=col.equals("mrp")?"CAST(value AS REAL),value":"value COLLATE NOCASE";
            String sql;
            if(col.equals("code")){
                String w=where.toString();
                sql="SELECT DISTINCT value FROM (SELECT code AS value FROM barcode_search"+w+" UNION ALL SELECT itemcode AS value FROM barcode_search"+w+") WHERE value<>'' AND instr(lower(value),?)>0 ORDER BY "+order+" LIMIT 150";
                args.addAll(new ArrayList<>(args));args.add(q);
            }else{
                sql="SELECT DISTINCT "+col+" AS value FROM barcode_search"+where+" AND "+col+"<>'' AND instr(lower("+col+"),?)>0 ORDER BY "+order+" LIMIT 150";args.add(q);
            }
            List<String> list=new ArrayList<>();try(Cursor c=db.rawQuery(sql,args.toArray(new String[0]))){while(c.moveToNext())list.add(c.getString(0));}
            barcodeOptionsCache.put(cacheKey,Collections.unmodifiableList(list));
            runOnUiThread(()->{if(!isDestroyed()&&token==barcodeOptionGeneration.get())success.accept(list);});
        }catch(Exception e){runOnUiThread(()->{if(!isDestroyed()&&token==barcodeOptionGeneration.get())failure.accept(e.getMessage()==null?"Search failed":e.getMessage());});}});
    }
    public void barcodeTotal(java.util.function.Consumer<String> done){
        metricsIo.execute(()->{
            long gen=itemGeneration.get();
            String total=number(count("items"));
            runOnUiThread(()->{if(!isDestroyed()&&gen==itemGeneration.get())done.accept(total);});
        });
    }
    public void searchBarcodes(Map<String,String> filters,java.util.function.Consumer<List<Map<String,String>>> success,java.util.function.Consumer<String> failure){
        final long token=barcodeResultGeneration.incrementAndGet();
        barcodeIo.execute(()->{if(token!=barcodeResultGeneration.get())return;try{
            ensureSampleIndex();String cacheKey=searchCacheKey("results",filters,"");List<Map<String,String>> cached=barcodeResultsCache.get(cacheKey);if(cached!=null){runOnUiThread(()->{if(!isDestroyed()&&token==barcodeResultGeneration.get())success.accept(cached);});return;}List<String> args=new ArrayList<>();StringBuilder where=new StringBuilder(" WHERE 1=1");barcodeWhere(filters,"",args,where);
            List<Map<String,String>> rows=new ArrayList<>();String q=filters.get("_text"),dept=filters.get("_dept");
            if(q!=null&&!q.isEmpty()){where.append(" AND (instr(lower(i.code),lower(?))>0 OR instr(lower(i.data),lower(?))>0)");args.add(q);args.add(q);}
            if(dept!=null&&!dept.isEmpty()){
                String[] terms=dept.split("[|]");
                where.append(" AND (");
                for(int n=0;n<terms.length;n++){
                    if(n>0)where.append(" OR ");
                    where.append("instr(lower(i.data),lower(?))>0");args.add(terms[n]);
                }
                where.append(")");
            }
            String sql="SELECT i.code,i.data FROM barcode_search b JOIN items i ON i.code=b.code"+where.toString().replace(" AND (code="," AND (b.code=")+" ORDER BY b.code LIMIT 201";
            if(filters.containsKey("_offset")){sql+=" OFFSET ?";args.add(filters.get("_offset"));}
            try(Cursor c=db.rawQuery(sql,args.toArray(new String[0]))){while(c.moveToNext()){JSONObject o=new JSONObject(c.getString(1));Map<String,String> row=new LinkedHashMap<>();row.put("_lookup_code",c.getString(0));Iterator<String> keys=o.keys();while(keys.hasNext()){String key=keys.next();row.put(key,o.optString(key,""));}rows.add(row);}}
            barcodeResultsCache.put(cacheKey,Collections.unmodifiableList(rows));
            runOnUiThread(()->{if(!isDestroyed()&&token==barcodeResultGeneration.get())success.accept(rows);});
        }catch(Exception e){runOnUiThread(()->{if(!isDestroyed()&&token==barcodeResultGeneration.get())failure.accept(e.getMessage()==null?"Lookup failed":e.getMessage());});}});
    }
    private void barcode(){
        card("Barcode Master","Scan or type a barcode to view all item details.");
        add(body,secondary("▥  Scan Barcode",()->{new com.google.zxing.integration.android.IntentIntegrator(this).setCaptureActivity(PortraitScannerActivity.class).setPrompt("Align the barcode inside the frame").setBeepEnabled(false).setOrientationLocked(true).initiateScan();}),8);
        EditText code=field("Enter barcode / item code");code.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        LinearLayout results=vertical();
        Runnable lookup=()->{results.removeAllViews();String key=code.getText().toString().trim();if(key.isEmpty())return;
            try(Cursor c=db.rawQuery("SELECT data FROM items WHERE code=?",new String[]{key})){
                if(!c.moveToFirst()){add(results,label("Item not found. Import or refresh the Item Master.",16,MUTED),15);return;}
                JSONObject item=new JSONObject(c.getString(0));LinearLayout detail=vertical();detail.setPadding(dp(16),dp(14),dp(16),dp(14));detail.setBackground(glass(false));detail.setElevation(dp(4));add(results,detail,8);add(detail,heading("Item details",19),0);add(detail,label(key,14,MUTED),4);Iterator<String> k=item.keys();
                while(k.hasNext()){String n=k.next();LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.TOP);row.setPadding(0,dp(9),0,dp(9));TextView name=label(n.replace("_"," "),12,light?MUTED:0xff48424a);TextView value=label(item.optString(n),14,light?WHITE:0xff302c38);row.addView(name,new LinearLayout.LayoutParams(0,-2,1));row.addView(value,new LinearLayout.LayoutParams(0,-2,1.2f));View line=new View(this);line.setBackgroundColor(outline());detail.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));detail.addView(row);}
            }catch(Exception e){add(results,label("Lookup failed: "+e.getMessage(),14,MUTED),8);}
        };
        scanCode=code;scanLookup=lookup;add(body,secondary("Search Item Master",lookup),12);code.setOnEditorActionListener((t,a,e)->{lookup.run();return true;});add(body,results,12);
    }
    private void masters(){
        boolean configured=!sources.getString("api_url","").isEmpty();
        LinearLayout connection=card("Backend connection",configured?"Connection configured":"Not configured — activate a device or enter settings");
        add(connection,secondary("Configure connection",()->configureApi()),10);
        add(connection,secondary("Scan setup QR",()->scanSetup()),8);
        add(connection,secondary("Show setup QR for another device",()->showSetupQr()),8);
        section("Master data");
        LinearLayout item=card("Item Master",number(count("items"))+" records  •  "+refreshLabel(ITEM));
        add(item,secondary("Import Item Master CSV",()->pick(ITEM)),10);
        LinearLayout vendor=card("Vendor Master",number(count("vendors"))+" records  •  "+refreshLabel(VENDOR));
        add(vendor,secondary("Import Vendor Master CSV",()->pick(VENDOR)),10);
        add(body,button("Refresh linked master files",()->refreshMasters(true)),16);
        add(body,secondary("Sync pending samples",()->syncSamples()),8);
        status=label((refreshing?"Refreshing…  ":"")+"Masters refresh after midnight when online. Cached data remains available offline.",13,MUTED);add(body,status,16);
    }
    private void pick(int req){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,req);}
    private static String norm(String s){StringBuilder b=new StringBuilder(s.length());for(int i=0;i<s.length();i++){char c=Character.toLowerCase(s.charAt(i));if((c>='a'&&c<='z')||(c>='0'&&c<='9'))b.append(c);}return b.toString();}
    private String val(JSONObject o,String... names){for(String name:names){Iterator<String> it=o.keys();while(it.hasNext()){String k=it.next();if(norm(k).equals(norm(name))){String v=o.optString(k,"").trim();if(!v.isEmpty()&&!v.equalsIgnoreCase("null"))return v;}}}return "";}
    private String vendorName(JSONObject o){return val(o,"vendor_name","vendor","supplier_name","supplier","name","vendorname","vendor_name_full");}
    private String vendorCode(JSONObject o){return val(o,"vendor_code","vendor_id","supplier_code","supplier_id","code");}
    private Set<String> vendorKeys(String vendor){Set<String> keys=new HashSet<>();keys.add(vendor.toLowerCase(Locale.ROOT));try(Cursor c=db.rawQuery("SELECT data FROM vendors",null)){while(c.moveToNext()){JSONObject o=new JSONObject(c.getString(0));if(vendorName(o).equalsIgnoreCase(vendor)){String code=vendorCode(o);if(!code.isEmpty())keys.add(code.toLowerCase(Locale.ROOT));}}}catch(Exception e){throw new IllegalStateException(e);}return keys;}
    // Immutable, grouped distinct values. Build once per Item Master generation,
    // then serve all sample pickers without parsing rows or scanning the database.
    private static final String[] SAMPLE_FIELDS={"category1","category4","string_desc5","category5","string_desc1","string_desc4","string_desc3"};
    private final Map<String,List<String>> optionCache=new LinkedHashMap<String,List<String>>(32,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,List<String>> e){return size()>64;}
    };
    private final java.util.concurrent.atomic.AtomicLong itemGeneration=new java.util.concurrent.atomic.AtomicLong();
    private volatile boolean indexReady=false;
    private static String groupPart(String s){return s.trim().toLowerCase(Locale.ROOT);}
    private static String groupKey(String field,String v,String b,String d){
        return field+"\u0001"+groupPart(v)+"\u0001"+groupPart(b)+"\u0001"+groupPart(d);
    }
    private static String optionKey(String field,String v,String b,String d){
        return field.equals("vendor")?groupKey(field,"","",""):field.equals("category2")?groupKey(field,v,"",""):field.equals("dept")?groupKey(field,v,b,""):groupKey(field,v,b,d);
    }
    private static String firstValue(Map<String,String> row,String... keys){
        for(String key:keys){String v=row.get(key);if(v!=null&&!v.isEmpty())return v;}return "";
    }
    private static void indexValue(android.database.sqlite.SQLiteStatement stmt,String group,String value){
        if(value.isEmpty())return;
        stmt.clearBindings();stmt.bindString(1,group);stmt.bindString(2,value);stmt.executeInsert();
    }
    private static void entryIndex(android.database.sqlite.SQLiteStatement stmt,Set<String> recent,String div,String sec,String vendor,String dept,String[] detail){
        if(!vendor.isEmpty())fastIndex(stmt,recent,groupKey("entry_vendor_size",vendor,"",""),detail[1]);
        fastIndex(stmt,recent,groupKey("entry_division","","",""),div);
        if(div.isEmpty())return;
        fastIndex(stmt,recent,groupKey("entry_section",div,"",""),sec);
        if(sec.isEmpty())return;
        fastIndex(stmt,recent,groupKey("entry_vendor",div,sec,""),vendor);
        fastIndex(stmt,recent,groupKey("entry_dept",div,sec,""),dept);
        for(int i=0;i<SAMPLE_FIELDS.length;i++)fastIndex(stmt,recent,groupKey("entry_"+SAMPLE_FIELDS[i],div,sec,dept),detail[i]);
    }
    private static String entryKey(String f,String div,String sec,String dept){
        if(f.equals("vendor_size"))return groupKey("entry_vendor_size",div,"","");
        if(f.equals("vendor_brand"))return groupKey("category2",div,"","");
        return groupKey("entry_"+f,f.equals("division")?"":div,f.equals("division")||f.equals("section")?"":sec,f.equals("division")||f.equals("section")||f.equals("vendor")||f.equals("dept")?"":dept);
    }
    public List<String> readyEntryOptions(String f,String div,String sec,String dept){synchronized(optionCache){List<String> list=optionCache.get(entryKey(f,div,sec,dept));return list!=null&&f.equals("vendor_brand")?mergeVendorBrands(list,div):list;}}
    private List<String> entryOptions(String f,String div,String sec,String dept)throws Exception{
        ensureSampleIndex();String key=entryKey(f,div,sec,dept);long generation=itemGeneration.get();
        synchronized(optionCache){List<String> c=optionCache.get(key);if(c!=null)return f.equals("vendor_brand")?mergeVendorBrands(c,div):c;}
        List<String> list=new ArrayList<>();try(Cursor c=db.rawQuery("SELECT value FROM sample_options WHERE grp=? ORDER BY value COLLATE NOCASE",new String[]{key})){while(c.moveToNext())list.add(c.getString(0));}
        synchronized(optionCache){if(generation==itemGeneration.get())optionCache.put(key,list);}return f.equals("vendor_brand")?mergeVendorBrands(list,div):list;
    }
    public void loadEntryOptions(String f,String div,String sec,String dept,java.util.function.Consumer<List<String>> success,java.util.function.Consumer<String> failure){
        List<String> ready=readyEntryOptions(f,div,sec,dept);if(ready!=null){success.accept(ready);return;}
        pickerIo.execute(()->{try{List<String> list=entryOptions(f,div,sec,dept);runOnUiThread(()->{if(!isDestroyed())success.accept(list);});}catch(Exception e){runOnUiThread(()->failure.accept(e.getMessage()));}});
    }
    private String brandPref(String vendor){return "custom_brands_"+vendor.trim().toLowerCase(Locale.ROOT);}
    public void rememberVendorBrand(String vendor,String brand){
        String key=brandPref(vendor);Set<String> all=new HashSet<>(sources.getStringSet(key,Collections.emptySet()));
        if(all.stream().noneMatch(x->x.equalsIgnoreCase(brand)))all.add(brand);
        sources.edit().putStringSet(key,all).apply();
        synchronized(optionCache){optionCache.remove(entryKey("vendor_brand",vendor,"",""));}
    }
    private List<String> mergeVendorBrands(List<String> master,String vendor){
        TreeSet<String> sorted=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);sorted.addAll(master);sorted.addAll(sources.getStringSet(brandPref(vendor),Collections.emptySet()));return new ArrayList<>(sorted);
    }
    public void preloadVendorBrands(String vendor){if(!vendor.isEmpty())lookupIo.execute(()->{try{entryOptions("vendor_brand",vendor,"","");}catch(Exception ignored){}});}
    public void preloadVendorSizes(String vendor){if(!vendor.isEmpty())lookupIo.execute(()->{try{entryOptions("vendor_size",vendor,"","");}catch(Exception ignored){}});}
    public void preloadEntryOptions(String div,String sec,String dept){long rev=preloadRevision.incrementAndGet();lookupIo.execute(()->{try{
        if(rev!=preloadRevision.get())return;
        entryOptions("division","","","");
        if(!div.isEmpty())entryOptions("section",div,"","");
        if(!sec.isEmpty()){entryOptions("vendor",div,sec,"");entryOptions("dept",div,sec,"");}
        if(!dept.isEmpty())for(String f:new String[]{"category5","string_desc1","string_desc4","string_desc3"}){if(rev!=preloadRevision.get())return;entryOptions(f,div,sec,dept);}
    }catch(Exception ignored){}});}
    // Keep common selections for this session. Unfinished forms are stored separately.
    private final Map<String,String> sessionSampleDefaults=new HashMap<>();
    public Map<String,String> sampleDefaults(){return new HashMap<>(sessionSampleDefaults);}
    public void storeSampleDefaults(Map<String,String> m){
        sessionSampleDefaults.clear();
        for(String f:new String[]{"division","section","vendor","dept","category2"}){
            String v=m.getOrDefault(f,"");if(!v.isEmpty())sessionSampleDefaults.put(f,v);
        }
    }
    public void clearSampleDraft(){
        stashForm(Collections.emptyMap(),null);sessionSampleDefaults.clear();preloadRevision.incrementAndGet();
        beginComposeSample();
        if(composePhotoChanged!=null)composePhotoChanged.run();
    }
    private static void indexRow(android.database.sqlite.SQLiteStatement stmt,JSONObject o,Set<String> recent){
        Map<String,String> normalized=new HashMap<>();
        Iterator<String> keys=o.keys();
        while(keys.hasNext()){String key=keys.next();String value=o.optString(key,"").trim();if(!value.isEmpty()&&!value.equalsIgnoreCase("null"))normalized.put(norm(key),value);}
        String v=firstValue(normalized,"vendor","vendorname","supplier","suppliername");
        String[] detail=new String[SAMPLE_FIELDS.length];for(int i=0;i<detail.length;i++)detail[i]=firstValue(normalized,norm(SAMPLE_FIELDS[i]));
        entryIndex(stmt,recent,firstValue(normalized,"division","div","divisionname"),firstValue(normalized,"section","sec","sectionname"),v,firstValue(normalized,"dept","department","product"),detail);
        if(v.isEmpty())return;
        String b=firstValue(normalized,"category2"),d=firstValue(normalized,"dept","department");
        indexValue(stmt,groupKey("vendor","","",""),v);
        indexValue(stmt,groupKey("category2",v,"",""),b);
        indexValue(stmt,groupKey("dept",v,b,""),d);
        for(String f:SAMPLE_FIELDS)indexValue(stmt,groupKey(f,v,b,d),firstValue(normalized,norm(f)));
    }
    private static String csvValue(List<String> row,int col){if(col<0)return "";String s=row.get(col).trim();return s.equalsIgnoreCase("null")?"":s;}
    private static void fastIndex(android.database.sqlite.SQLiteStatement stmt,Set<String> recent,String group,String value){
        if(value.isEmpty())return;
        String key=group+"\u0002"+value;
        if(recent.size()>=50000)recent.clear();
        if(recent.add(key))indexValue(stmt,group,value);
    }
    private boolean persistentIndexReady(){
        try(Cursor c=db.rawQuery("SELECT version FROM sample_index_meta WHERE id=1",null)){return c.moveToFirst()&&c.getInt(0)==4;}
    }
    private void invalidateOptionCache(){synchronized(optionCache){itemGeneration.incrementAndGet();optionCache.clear();barcodeOptionsCache.evictAll();barcodeResultsCache.evictAll();indexReady=true;}}
    // Called only inside a writer transaction; old data remains visible to readers until commit.
    private void rebuildPersistentIndex(int from,int to)throws Exception{
        db.delete("sample_options",null,null);
        db.delete("barcode_search",null,null);
        long total=count("items"),done=0;int last=-1;Set<String> recent=new HashSet<>();
        try(android.database.sqlite.SQLiteStatement stmt=db.compileStatement("INSERT OR IGNORE INTO sample_options(grp,value) VALUES(?,?)");android.database.sqlite.SQLiteStatement search=db.compileStatement("INSERT OR REPLACE INTO barcode_search(code,dgn,brand,mrp,itemcode) VALUES(?,?,?,?,?)");Cursor c=db.rawQuery("SELECT code,data FROM items",null)){
            while(c.moveToNext()){
                JSONObject o=new JSONObject(c.getString(1));indexRow(stmt,o,recent);indexBarcode(search,c.getString(0),o);done++;
                int pct=total==0?100:(int)(done*100/total);
                if(pct!=last){last=pct;progress(Math.min(99,from+(to-from)*pct/100),"Preparing dropdown index · "+pct+"% ("+done+"/"+total+")",true,false);}
            }
        }
        db.execSQL("INSERT OR REPLACE INTO sample_index_meta(id,version) VALUES(1,4)");
    }
    private synchronized void ensureSampleIndex()throws Exception{
        if(indexReady)return;
        if(persistentIndexReady()){indexReady=true;return;}
        db.beginTransactionNonExclusive();try{
            if(!persistentIndexReady())rebuildPersistentIndex(0,99);
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        invalidateOptionCache();
    }
    public List<String> readyOptions(String field,String v,String b,String d){
        synchronized(optionCache){return optionCache.get(optionKey(field,v,b,d));}
    }
    private List<String> options(String field,String v,String b,String d)throws Exception{
        ensureSampleIndex();
        String key=optionKey(field,v,b,d);
        long generation=itemGeneration.get();
        synchronized(optionCache){List<String> cached=optionCache.get(key);if(cached!=null)return cached;}
        List<String> result=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT value FROM sample_options WHERE grp=? ORDER BY value COLLATE NOCASE",new String[]{key})){while(c.moveToNext())result.add(c.getString(0));}
        if(field.equals("vendor")&&result.isEmpty())throw new IOException(count("items")==0?"Item Master is empty. Import or refresh Item Master first.":"No populated vendor column found in Item Master.");
        List<String> frozen=Collections.unmodifiableList(result);
        synchronized(optionCache){if(generation==itemGeneration.get())optionCache.put(key,frozen);}
        return frozen;
    }
    public void preloadSampleOptions(String vendor,String brand,String dept){
        lookupIo.execute(()->{try{
            if(vendor.isEmpty())options("vendor","","","");
            else if(brand.isEmpty())options("category2",vendor,"","");
            else if(dept.isEmpty())options("dept",vendor,brand,"");
            else for(String f:SAMPLE_FIELDS)options(f,vendor,brand,dept);
        }catch(Exception ignored){}});
    }
    private interface Selection {void accept(String value);}
    private PopupWindow activePicker;
    private int pickerGeneration;
    private void dismissPicker(){pickerGeneration++;if(activePicker!=null){activePicker.dismiss();activePicker=null;}}
    private void choose(View anchor,String title,String field,boolean custom,Set<String> multi,Selection callback){
        dismissPicker();
        final int request=pickerGeneration, generation=formGeneration;
        final String v=selectedVendor,b=field.equals("category2")?"":selectedBrand,d=field.equals("dept")||field.equals("category2")?"":selectedDept;
        final Set<String> draft=multi==null?null:new LinkedHashSet<>(multi);
        LinearLayout panel=vertical();panel.setPadding(dp(12),dp(10),dp(12),dp(12));panel.setBackground(panel(surface(),outline(),16));
        TextView caption=heading("Select "+title,16);add(panel,caption,0);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);search.setTextColor(WHITE);search.setHintTextColor(MUTED);search.setHint("Search "+title.toLowerCase(Locale.ROOT));search.setPadding(dp(12),dp(10),dp(12),dp(10));search.setBackground(panel(light?0xfff4f2f7:0xff202131,outline(),10));add(panel,search,8);
        TextView info=label("Loading master options…",12,MUTED);add(panel,info,8);
        ListView list=new ListView(this);list.setDivider(null);list.setSelector(new android.graphics.drawable.ColorDrawable(0x227f75cb));list.setVerticalScrollBarEnabled(true);list.setBackgroundColor(Color.TRANSPARENT);panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        Button plus=secondary("+ Add custom value",()->{});plus.setVisibility(View.GONE);add(panel,plus,4);
        Button done=button("Apply selection",()->{});if(draft!=null)add(panel,done,6);
        int screenWidth=getResources().getDisplayMetrics().widthPixels,screenHeight=getResources().getDisplayMetrics().heightPixels;
        PopupWindow popup=new PopupWindow(panel,Math.min(screenWidth-dp(28),Math.max(anchor.getWidth(),dp(270))),Math.min(dp(draft==null?350:400),(int)(screenHeight*0.48f)),true);
        activePicker=popup;popup.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));popup.setOutsideTouchable(true);popup.setElevation(dp(12));popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NEEDED);popup.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        panel.setFocusableInTouchMode(true);panel.requestFocus();popup.setOnDismissListener(()->{if(activePicker==popup)activePicker=null;});
        popup.showAsDropDown(anchor,0,dp(4));
        if(draft!=null)done.setOnClickListener(w->{multi.clear();multi.addAll(draft);popup.dismiss();renderSampleFields();});
        io.execute(()->{try{
            List<String> choices=options(field,v,b,d);
            runOnUiThread(()->{if(isDestroyed()||request!=pickerGeneration||generation!=formGeneration||!popup.isShowing())return;
                List<String> visible=new ArrayList<>();
                android.widget.BaseAdapter adapter=new android.widget.BaseAdapter(){
                    public int getCount(){return visible.size();}
                    public Object getItem(int i){return visible.get(i);}
                    public long getItemId(int i){return i;}
                    public View getView(int i,View recycled,android.view.ViewGroup parent){
                        String value=visible.get(i);boolean checked=draft!=null&&draft.contains(value);
                        LinearLayout row=new LinearLayout(MainActivity.this);row.setGravity(Gravity.CENTER_VERTICAL);row.setMinimumHeight(dp(44));row.setPadding(dp(8),dp(5),dp(8),dp(5));row.setBackground(panel(checked?(light?0xffe8e4fb:0xff393352):Color.TRANSPARENT,0,8));
                        TextView name=label(value,14,WHITE);row.addView(name,new LinearLayout.LayoutParams(0,-2,1));
                        if(draft!=null){TextView mark=label(checked?"✓":"○",17,checked?(light?TEAL:0xffc0b7ff):MUTED);row.addView(mark);}
                        return row;
                    }
                };
                list.setAdapter(adapter);
                Runnable filter=()->{String query=search.getText().toString().trim();visible.clear();boolean exact=false;for(String x:choices){if(x.equalsIgnoreCase(query))exact=true;if(x.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))visible.add(x);}
                    info.setText(choices.isEmpty()?(field.equals("vendor")?"No vendors. Import or refresh Vendor Master.":"No matching master data for your selections."):visible.isEmpty()?"No results":visible.size()+" options");plus.setVisibility(custom&&!query.isEmpty()&&!exact?View.VISIBLE:View.GONE);adapter.notifyDataSetChanged();if(draft!=null)done.setText("Apply selection ("+draft.size()+")");};
                search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence x,int a,int c,int f){}public void onTextChanged(CharSequence x,int a,int b,int c){filter.run();}public void afterTextChanged(android.text.Editable x){}});
                list.setOnItemClickListener((par,view,i,id)->{String value=visible.get(i);if(draft!=null){if(!draft.add(value))draft.remove(value);filter.run();}else{popup.dismiss();callback.accept(value);}});
                plus.setOnClickListener(w->{String value=search.getText().toString().trim();if(value.isEmpty())return;if(draft!=null){draft.add(value);if(!choices.contains(value))choices.add(value);search.setText("");filter.run();}else{popup.dismiss();callback.accept(value);}});
                filter.run();
            });
        }catch(Exception e){runOnUiThread(()->{if(popup.isShowing())info.setText("Master lookup failed. Refresh master data and retry.");});}});
    }
    private void newSample(){
        dismissPicker();formGeneration++;selectedVendor="";selectedBrand="";selectedDept="";attributes.clear();sizes.clear();colours.clear();
        add(body,heading("Create sample",24),8);add(body,label("Choose master values, add a garment photo and save.",13,MUTED),4);
        section("01  Product details");sampleFields=vertical();add(body,sampleFields,8);renderSampleFields();
        section("02  Garment image");clearCut();photo=null;originalPhoto=null;photoView=new ImageView(this);photoView.setAdjustViewBounds(true);photoView.setMaxHeight(dp(230));photoView.setBackground(glass(false));photoView.setMinimumHeight(dp(110));add(body,photoView,8);
        LinearLayout imageActions=new LinearLayout(this);
        Button camera=secondary("Camera",()->captureComposePhoto(false));
        Button gallery=secondary("Gallery",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,104);});
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1);left.rightMargin=dp(6);imageActions.addView(camera,left);imageActions.addView(gallery,new LinearLayout.LayoutParams(0,-2,1));add(body,imageActions,8);
        add(body,secondary("Edit photo background",()->editBackground()),6);
        section("03  Pricing");rate=field("Rate (INR)");rate.setInputType(8194);
        add(body,button("Save sample",()->saveSample()),14);
    }
    private void clearDetails(){attributes.clear();sizes.clear();colours.clear();}
    private View sampleDropdown(String title,String value,String field,boolean enabled,boolean custom,Set<String> multi,Selection callback){
        LinearLayout group=vertical();TextView caption=label(title,12,MUTED);add(group,caption,0);
        LinearLayout box=new LinearLayout(this);box.setGravity(Gravity.CENTER_VERTICAL);box.setPadding(dp(12),dp(8),dp(10),dp(8));box.setMinimumHeight(dp(46));box.setBackground(ripple(surface(),outline(),10));
        TextView text=label(value.isEmpty()?"Select "+title.toLowerCase(Locale.ROOT):value,14,value.isEmpty()?MUTED:WHITE);text.setMaxLines(2);text.setEllipsize(android.text.TextUtils.TruncateAt.END);box.addView(text,new LinearLayout.LayoutParams(0,-2,1));TextView chevron=label("⌄",20,MUTED);box.addView(chevron);add(group,box,5);
        box.setContentDescription(title+", "+(value.isEmpty()?"not selected":value));box.setFocusable(true);box.setAlpha(enabled?1f:0.58f);
        box.setOnClickListener(w->{if(!enabled){toast(field.equals("category2")?"Select vendor first":field.equals("dept")?"Select brand first":"Select product first");return;}choose(box,title,field,custom,multi,callback);});
        if(multi!=null&&!multi.isEmpty()){
            HorizontalScrollView scroll=new HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);LinearLayout chips=new LinearLayout(this);
            for(String x:new ArrayList<>(multi)){TextView chip=label(x+"  ×",12,light?TEAL:0xffddd5ff);chip.setPadding(dp(10),dp(6),dp(10),dp(6));chip.setBackground(panel(light?0xffe8e4fb:0xff37324e,0,16));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.rightMargin=dp(5);chips.addView(chip,lp);chip.setContentDescription("Remove "+x);chip.setOnClickListener(w->{multi.remove(x);renderSampleFields();});}
            scroll.addView(chips);add(group,scroll,6);
        }
        return group;
    }
    private void pair(LinearLayout parent,View a,View b){LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.TOP);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(10);row.addView(a,lp);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));add(parent,row,12);}
    private View attributeDropdown(String title,String key){
        Set<String> multi=key.equals("category4")?sizes:key.equals("string_desc5")?colours:null;
        String value=multi==null?attributes.getOrDefault(key,""):multi.isEmpty()?"":multi.size()+" selected";
        return sampleDropdown(title,value,key,!selectedDept.isEmpty(),true,multi,x->{attributes.put(key,x);renderSampleFields();});
    }
    private void renderSampleFields(){
        dismissPicker();sampleFields.removeAllViews();
        LinearLayout group=vertical();group.setBackground(glass(false));group.setPadding(dp(14),dp(14),dp(14),dp(14));add(sampleFields,group,0);
        add(group,sampleDropdown("Vendor",selectedVendor,"vendor",true,false,null,x->{if(!x.equals(selectedVendor)){selectedVendor=x;selectedBrand="";selectedDept="";clearDetails();}renderSampleFields();}),0);
        pair(group,sampleDropdown("Brand",selectedBrand,"category2",!selectedVendor.isEmpty(),false,null,x->{if(!x.equals(selectedBrand)){selectedBrand=x;selectedDept="";clearDetails();}renderSampleFields();}),sampleDropdown("Product",selectedDept,"dept",!selectedBrand.isEmpty(),false,null,x->{if(!x.equals(selectedDept)){selectedDept=x;clearDetails();}renderSampleFields();}));
        add(group,attributeDropdown("DGN No.","category1"),12);
        pair(group,attributeDropdown("Size","category4"),attributeDropdown("Colour","string_desc5"));
        pair(group,attributeDropdown("Style 1","category5"),attributeDropdown("Style 2","string_desc1"));
        pair(group,attributeDropdown("Neck","string_desc4"),attributeDropdown("Fabric","string_desc3"));
        add(group,label(sizes.size()+" sizes × "+colours.size()+" colours  •  "+(sizes.size()*colours.size())+" workbook rows",12,MUTED),12);
    }
    private void saveSample(){
        if(selectedVendor.isEmpty()||selectedBrand.isEmpty()||selectedDept.isEmpty()||attributes.getOrDefault("category1","").isEmpty()||sizes.isEmpty()||colours.isEmpty()||photo==null){toast("Select vendor, brand, product, design, sizes, colours and photo");return;}
        try{
            double amount=Double.parseDouble(rate.getText().toString());if(!Double.isFinite(amount)||amount<0||sizes.size()>50||colours.size()>50||sizes.size()*colours.size()>200){toast("Invalid rate or too many combinations");return;}
            JSONObject o=new JSONObject();String id=UUID.randomUUID().toString();o.put("id",id);o.put("Vendor",selectedVendor);o.put("Brand",selectedBrand);o.put("Dept",selectedDept);o.put("Category",selectedDept);o.put("Rate",amount);o.put("Design",attributes.get("category1"));for(Map.Entry<String,String> e:attributes.entrySet())o.put(e.getKey(),e.getValue());
            o.put("sizes",new JSONArray(sizes));o.put("colors",new JSONArray(colours));o.put("capturedAt",java.time.Instant.now().toString());o.put("synced",false);
            File f=new File(getFilesDir(),id+".jpg");ByteArrayOutputStream bytes=new ByteArrayOutputStream();Bitmap image=photo;float scale=Math.min(1f,1400f/Math.max(image.getWidth(),image.getHeight()));if(scale<1)image=Bitmap.createScaledBitmap(image,Math.max(1,Math.round(image.getWidth()*scale)),Math.max(1,Math.round(image.getHeight()*scale)),true);
            image.compress(Bitmap.CompressFormat.JPEG,82,bytes);if(bytes.size()>1800000){bytes.reset();image.compress(Bitmap.CompressFormat.JPEG,55,bytes);}if(bytes.size()>1800000)throw new IOException("Photo too large");
            try(FileOutputStream out=new FileOutputStream(f)){bytes.writeTo(out);}o.put("Photo",f.getAbsolutePath());
            ContentValues cv=new ContentValues();cv.put("data",o.toString());db.insertOrThrow("samples",null,cv);show("Samples");syncSamples();
        }catch(Exception e){toast("Save failed: "+e.getMessage());}
    }
    private long pending(){long n=0;try(Cursor c=db.rawQuery("SELECT data FROM samples",null)){while(c.moveToNext()){JSONObject o=new JSONObject(c.getString(0));if(!o.optBoolean("synced"))n++;}}catch(Exception ignored){}return n;}

    @Override protected void onSaveInstanceState(Bundle b){b.putSerializable("capture",pendingCapture);super.onSaveInstanceState(b);}
    private NearbySetup nearby;
    private NearbySetup nearbySetup(){if(nearby==null)nearby=new NearbySetup(this);return nearby;}
    private void scanSetup(){
        startActivityForResult(new Intent(this,SetupQrActivity.class),106);
    }
    private void pickSetupImage(){
        try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,105);}
        catch(Exception e){toast("Image picker unavailable");}
    }
    private void decodeSetupImage(Uri uri){
        imageIo.execute(()->{
            try{
                BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
                try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opt);}
                if(opt.outWidth<=0||opt.outHeight<=0)throw new IOException("Invalid image");
                opt.inSampleSize=1;while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>2400)opt.inSampleSize*=2;
                opt.inJustDecodeBounds=false;
                Bitmap bmp;try(InputStream in=getContentResolver().openInputStream(uri)){bmp=BitmapFactory.decodeStream(in,null,opt);}
                if(bmp==null)throw new IOException("Invalid image");
                int w=bmp.getWidth(),h=bmp.getHeight();int[] pixels=new int[w*h];bmp.getPixels(pixels,0,w,0,0,w,h);bmp.recycle();
                com.google.zxing.RGBLuminanceSource source=new com.google.zxing.RGBLuminanceSource(w,h,pixels);
                com.google.zxing.BinaryBitmap binary=new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(source));
                Map<com.google.zxing.DecodeHintType,Object> hints=new EnumMap<>(com.google.zxing.DecodeHintType.class);
                hints.put(com.google.zxing.DecodeHintType.POSSIBLE_FORMATS,Collections.singletonList(com.google.zxing.BarcodeFormat.QR_CODE));
                hints.put(com.google.zxing.DecodeHintType.TRY_HARDER,Boolean.TRUE);
                String raw=new com.google.zxing.MultiFormatReader().decode(binary,hints).getText();
                runOnUiThread(()->{if(!isDestroyed())applySetup(raw);});
            }catch(Exception e){runOnUiThread(()->{if(!isDestroyed())toast("No valid setup QR found. Select a clear QR image.");});}
        });
    }
    String privateSetupPayload()throws Exception{
        String u=sources.getString("api_url","").trim(),k=sources.getString("api_key","");
        String raw=new JSONObject().put("type","cloth-o-fit-setup").put("version",1).put("url",u).put("key",k).put("downloadPage",DOWNLOAD_PAGE).toString();
        if(!isValidSetup(raw))throw new IOException("Configure backend first");
        return raw;
    }
    boolean isValidSetup(String raw){
        try{
            if(raw==null||raw.length()>4096)return false;
            JSONObject q=new JSONObject(raw);String u=q.getString("url"),k=q.getString("key");
            return q.get("url") instanceof String && q.get("key") instanceof String && q.optString("type").equals("cloth-o-fit-setup")&&q.optInt("version")==1&&u.matches("https://script\\.google\\.com/macros/s/[A-Za-z0-9_-]+/exec")&&k.length()>=32&&k.length()<=512;
        }catch(Exception e){return false;}
    }
    void confirmSetup(String raw){applySetup(raw);}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==309){
            if(grants.length>0&&grants[0]==0)captureComposePhoto(false);
            else toast("Camera permission required. You can also choose Gallery.");
            return;
        }
        if(request==NearbySetup.PERMISSION_REQUEST)nearbySetup().permissionResult();
    }
    private void showSetupQr(){
        String u=sources.getString("api_url","").trim(),k=sources.getString("api_key","");
        if(u.isEmpty()||k.length()<32){toast("Configure the backend first");return;}
        new AlertDialog.Builder(this).setTitle("Share private connection?").setMessage("Anyone who scans this QR receives your backend access key. Show it only to authorized staff in person.").setNegativeButton("Cancel",null).setPositiveButton("Show QR",(d,w)->{
            imageIo.execute(()->{
                try{
                    JSONObject settings=new JSONObject(privateSetupPayload());
                    settings.remove("downloadPage");
                    String payload=settings.toString().replace("\\/","/");
                    Map<com.google.zxing.EncodeHintType,Object> hints=new EnumMap<>(com.google.zxing.EncodeHintType.class);
                    hints.put(com.google.zxing.EncodeHintType.CHARACTER_SET,"UTF-8");
                    hints.put(com.google.zxing.EncodeHintType.MARGIN,4);
                    hints.put(com.google.zxing.EncodeHintType.ERROR_CORRECTION,com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M);
                    com.google.zxing.common.BitMatrix matrix=new com.google.zxing.qrcode.QRCodeWriter().encode(payload,com.google.zxing.BarcodeFormat.QR_CODE,0,0,hints);
                    int n=matrix.getWidth(),scale=Math.max(4,900/n),side=n*scale;
                    int[] pixels=new int[side*side];
                    for(int y=0;y<side;y++)for(int x=0;x<side;x++)pixels[y*side+x]=matrix.get(x/scale,y/scale)?Color.BLACK:Color.WHITE;
                    com.google.zxing.RGBLuminanceSource src=new com.google.zxing.RGBLuminanceSource(side,side,pixels);
                    String read=new com.google.zxing.qrcode.QRCodeReader().decode(new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(src))).getText();
                    if(!payload.equals(read))throw new IOException("QR check failed");
                    Bitmap bmp=Bitmap.createBitmap(pixels,side,side,Bitmap.Config.ARGB_8888);
                    runOnUiThread(()->{
                        if(isFinishing()||isDestroyed())return;
                        ImageView image=new ImageView(this);image.setImageBitmap(bmp);image.setAdjustViewBounds(true);
                        image.setMaxHeight((int)(getResources().getDisplayMetrics().heightPixels*.56));
                        image.setBackgroundColor(Color.WHITE);image.setPadding(dp(8),dp(8),dp(8),dp(8));
                        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Scan in Settings → Device setup").setView(image).setNeutralButton("Share app link",(x,y)->shareDownload()).setPositiveButton("Close",null).create();
                        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.show();
                    });
                }catch(Exception e){runOnUiThread(()->toast("Unable to verify QR. Check your saved connection."));}
            });
        }).show();
    }
    private void applySetup(String raw){
        try{
            if(!isValidSetup(raw))throw new IOException("Invalid setup");
            JSONObject q=new JSONObject(raw);String u=q.getString("url"),k=q.getString("key");
            String old=connectionUrl();
            if(!old.isEmpty()&&!old.equals(u)){
                new AlertDialog.Builder(this).setTitle("Switch Google Drive connection?")
                    .setMessage("Only continue with a setup QR from a trusted phone. This changes where future samples are sent.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Switch",(d,w)->verifySetup(u,k,old)).show();
            }else verifySetup(u,k,old);
        }catch(Exception e){toast("Use Show setup QR on the connected phone, not the APK link.");}
    }
    private void verifySetup(String u,String k,String old){
        if(checkingSetup)return;
        if(!online()){toast("Connect to the internet and scan again.");return;}
        checkingSetup=true;
        toast("Checking Drive connection…");
        io.execute(()->{
            try{
                if(!old.isEmpty()&&!u.equals(old)&&pending()>0)throw new IllegalStateException();
                JSONObject files=apiAt(new JSONObject().put("action","masters"),u,k).getJSONObject("masters");
                for(String name:new String[]{"item","vendor"}){
                    JSONObject meta=files.getJSONObject(name);
                    if(!meta.getString("id").matches("[A-Za-z0-9_-]+")||meta.getLong("size")<=0||meta.getLong("modified")<0)throw new IOException();
                }
                runOnUiThread(()->{
                    checkingSetup=false;
                    if(isDestroyed()||isFinishing())return;
                    if(!connectionUrl().equals(old)||refreshing||(!old.equals(u)&&syncing)){toast("Connection busy or changed. Scan again when sync finishes.");return;}
                    sources.edit().putString("api_url",u).putString("api_key",k).remove("remote_id"+ITEM).remove("remote_id"+VENDOR).apply();
                    show("Masters");refreshMasters(true);toast("Connected • Loading master data");
                });
            }catch(Exception e){
                runOnUiThread(()->{checkingSetup=false;if(!isDestroyed())toast(e instanceof IllegalStateException?"Sync pending samples before switching connections.":"Cannot verify connection and master files. Your settings are unchanged.");});
            }
        });
    }
    private void checkUpdates(boolean manual){
        if(checkingUpdate||downloadingUpdate||pendingUpdate!=null)return;
        if(!online()){if(manual)toast("Connect to the internet to check updates");return;}
        long now=System.currentTimeMillis();if(!manual&&lastUpdateCheck!=0&&now-lastUpdateCheck<6*60*60*1000L)return;
        checkingUpdate=true;lastUpdateCheck=now;if(manual)toast("Checking for updates...");
        updateIo.execute(()->{
            try{
                Updates.Release release=Updates.check(this);
                runOnUiThread(()->{checkingUpdate=false;if(isFinishing()||isDestroyed())return;
                    availableUpdate=release;if(release==null){if(manual)toast("No newer published update");if(page.equals("Notifications"))show("Notifications");return;}
                    new AlertDialog.Builder(this).setTitle("Update available • "+release.name).setMessage(release.notes.isEmpty()?"A new version is available. Your existing data and settings will be retained.":release.notes).setNegativeButton("Later",null).setPositiveButton("Download & install",(d,w)->downloadUpdate(release)).show();
                });
            }catch(Exception e){runOnUiThread(()->{checkingUpdate=false;if(manual&&!isDestroyed())toast("Update check failed: "+e.getMessage());});}
        });
    }
    private void downloadUpdate(Updates.Release release){
        if(downloadingUpdate)return;downloadingUpdate=true;
        ProgressDialog progress=new ProgressDialog(this);progress.setTitle("Downloading update");progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);progress.setMax(100);progress.setCancelable(false);progress.show();
        updateIo.execute(()->{try{
            File file=Updates.download(this,release,percent->runOnUiThread(()->{if(!isDestroyed())progress.setProgress(percent);}));
            runOnUiThread(()->{downloadingUpdate=false;if(isDestroyed())return;progress.dismiss();installUpdate(file);});
        }catch(Exception e){runOnUiThread(()->{downloadingUpdate=false;if(isDestroyed())return;progress.dismiss();toast("Update failed: "+e.getMessage());});}});
    }
    private void installUpdate(File file){
        if(!getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(this).setTitle("Allow app updates").setMessage("Android requires permission to install updates from Cloth O Fit. Enable it in Settings, then return.").setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,w)->{
                pendingUpdate=file;try{startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){pendingUpdate=null;toast("Open Android install permission settings manually");}
            }).show();return;
        }
        try{
            Uri uri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".updates",file);
            Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(uri,"application/vnd.android.package-archive");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);
        }catch(Exception e){toast("Could not open Android installer: "+e.getMessage());}
    }

    private void configureApi(){
        LinearLayout l=vertical();l.setPadding(dp(16),0,dp(16),0);EditText url=new EditText(this);url.setSingleLine();url.setHint("Apps Script deployment URL");url.setText(sources.getString("api_url",""));l.addView(url);
        EditText key=new EditText(this);key.setHint("Access key (32+ characters)");key.setInputType(129);l.addView(key);
        new AlertDialog.Builder(this).setTitle("Private backend settings").setView(l).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{String u=url.getText().toString().trim(),k=key.getText().toString();if(!u.matches("https://script\\.google\\.com/macros/s/[A-Za-z0-9_-]+/exec")||(k.isEmpty()?sources.getString("api_key","").length()<32:k.length()<32)){toast("Invalid URL or key");return;}android.content.SharedPreferences.Editor e=sources.edit().putString("api_url",u);if(!k.isEmpty())e.putString("api_key",k);e.apply();refreshMasters(true);syncSamples();}).show();
    }
    private JSONObject api(JSONObject q)throws Exception{
        return apiAt(q,connectionUrl(),sources.getString("api_key",""));
    }
    private static JSONObject apiAt(JSONObject q,String url,String key)throws Exception{
        q.put("key",key);java.net.HttpURLConnection conn=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
        conn.setConnectTimeout(20000);conn.setReadTimeout(120000);conn.setRequestMethod("POST");conn.setDoOutput(true);conn.setRequestProperty("Content-Type","application/json");byte[] data=q.toString().getBytes(StandardCharsets.UTF_8);conn.setFixedLengthStreamingMode(data.length);conn.setInstanceFollowRedirects(false);
        try{try(OutputStream out=conn.getOutputStream()){out.write(data);}int status=conn.getResponseCode();if(status==302||status==303){String loc=conn.getHeaderField("Location");java.net.URL target=new java.net.URL(loc);if(!target.getProtocol().equals("https")||!target.getHost().equals("script.googleusercontent.com"))throw new IOException("Unexpected redirect");conn.disconnect();conn=(java.net.HttpURLConnection)target.openConnection();conn.setConnectTimeout(20000);conn.setReadTimeout(120000);conn.setInstanceFollowRedirects(false);}
            int code=conn.getResponseCode();if(code<200||code>=300)throw new IOException("Backend HTTP "+code+" — check Apps Script deployment and permissions");try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>("web_master".equals(q.optString("action"))?3000000:1000000))throw new IOException("API response too large");}String response=out.toString("UTF-8").trim();if(!response.startsWith("{"))throw new IOException("Backend returned a webpage instead of JSON — check web app deployment");JSONObject r=new JSONObject(response);if(!r.optBoolean("ok"))throw new IOException(r.optString("error","API rejected request"));return r;}
        }finally{conn.disconnect();}
    }
    public String sampleSyncStatus(){return sampleUploadStatus;}
    public void retrySampleSync(){syncSamples();}
    private boolean syncAgain=false;
    private final Runnable retryUpload=()->syncSamples();
    private int uploadFailures=0;
    private JSONObject sampleRequest(JSONObject o)throws Exception{
        String path=o.optString("Photo","");JSONObject payload=new JSONObject(o.toString());payload.remove("Photo");payload.remove("synced");
                        JSONObject q=new JSONObject().put("action","sample").put("sample",payload).put("photo","");
                        if(!path.isEmpty()){
                            File f=new File(path);byte[] bytes;
                            try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[16384];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);bytes=out.toByteArray();}
                            q.put("photo",android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP));
                            Bitmap image=BitmapFactory.decodeFile(path);if(image==null)throw new IOException("Saved photo cannot be opened");
                            float scale=Math.min(1f,360f/Math.max(image.getWidth(),image.getHeight()));
                            Bitmap thumb=scale<1?Bitmap.createScaledBitmap(image,Math.max(1,Math.round(image.getWidth()*scale)),Math.max(1,Math.round(image.getHeight()*scale)),true):image;
                            ByteArrayOutputStream compressed=new ByteArrayOutputStream();thumb.compress(Bitmap.CompressFormat.JPEG,60,compressed);
                            q.put("thumbnail",android.util.Base64.encodeToString(compressed.toByteArray(),android.util.Base64.NO_WRAP));
                            if(thumb!=image)thumb.recycle();image.recycle();
                        }

        return q;
    }
    private void confirmSample(long localId,JSONObject o,JSONObject r)throws Exception{
        if(!r.optBoolean("ok")||!o.getString("id").equals(r.optString("id"))||r.optInt("rows")!=o.getJSONArray("sizes").length()*o.getJSONArray("colors").length())throw new IOException(r.optString("error","Server did not confirm all sample rows"));
        o.put("synced",true);ContentValues cv=new ContentValues();cv.put("data",o.toString());db.update("samples",cv,"id=?",new String[]{String.valueOf(localId)});
    }
    private boolean batchSupported=true;
    private void syncSamples(){
        if(syncing){syncAgain=true;return;}
        if(sources.getString("api_url","").isEmpty()){sampleUploadStatus="Pending — configure backend connection";return;}
        if(!online()){sampleUploadStatus="Pending — waiting for network";return;}
        syncing=true;syncAgain=false;refreshTimer.removeCallbacks(retryUpload);
        uploadIo.execute(()->{
            String firstError="";int uploaded=0,remaining=0;
            try{
                List<Long> ids=new ArrayList<>();List<JSONObject> entries=new ArrayList<>();
                try(Cursor c=db.rawQuery("SELECT id,data FROM samples ORDER BY id",null)){while(c.moveToNext()){JSONObject o=new JSONObject(c.getString(1));if(!o.optBoolean("synced")&&o.has("id")){ids.add(c.getLong(0));entries.add(o);}}}
                remaining=ids.size();
                int pos=0;
                while(pos<ids.size()){
                    JSONArray batch=new JSONArray();List<Integer> indices=new ArrayList<>();int bytes=0,rows=0;
                    while(pos<ids.size()&&batch.length()<5){
                        JSONObject o=entries.get(pos);
                        try{
                            JSONObject q=sampleRequest(o);int length=q.toString().length();int count=o.getJSONArray("sizes").length()*o.getJSONArray("colors").length();
                            if(batch.length()>0&&(bytes+length>3500000||rows+count>200))break;
                            batch.put(q);indices.add(pos);bytes+=length;rows+=count;pos++;
                            if(!batchSupported)break;
                        }catch(Exception e){if(firstError.isEmpty())firstError=e.getMessage()==null?"Photo preparation failed":e.getMessage();pos++;}
                    }
                    if(batch.length()==0)continue;
                    if(uploaded==0)toast("Syncing samples…");
                    sampleUploadStatus="Syncing "+batch.length()+" sample"+(batch.length()==1?"":"s")+" · "+remaining+" pending";
                    try{
                        JSONArray results=null;
                        if(batchSupported&&batch.length()>1){
                            try{results=api(new JSONObject().put("action","sample_batch").put("samples",batch)).getJSONArray("results");}
                            catch(Exception e){if(e.getMessage()!=null&&e.getMessage().contains("Unknown action"))batchSupported=false;else throw e;}
                        }
                        if(results!=null){
                            if(results.length()!=indices.size())throw new IOException("Incomplete batch confirmation");
                            for(int n=0;n<indices.size();n++){
                                int index=indices.get(n);
                                try{confirmSample(ids.get(index),entries.get(index),results.getJSONObject(n));uploaded++;remaining--;}
                                catch(Exception e){if(firstError.isEmpty())firstError=e.getMessage()==null?"Sample confirmation failed":e.getMessage();}
                            }
                        }else{
                            for(int n=0;n<indices.size();n++){
                                int index=indices.get(n);
                                try{confirmSample(ids.get(index),entries.get(index),api(batch.getJSONObject(n)));uploaded++;remaining--;}
                                catch(Exception e){if(firstError.isEmpty())firstError=e.getMessage()==null?"Upload failed":e.getMessage();}
                            }
                        }
                    }catch(Exception e){if(firstError.isEmpty())firstError=e.getMessage()==null?"Batch upload failed":e.getMessage();}
                }
            }catch(Exception e){firstError=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
            final String error=firstError;final int count=uploaded,left=remaining;
            runOnUiThread(()->{
                syncing=false;if(isDestroyed())return;
                if(count>0)sources.edit().putLong("lastUploaded",System.currentTimeMillis()).apply();
                if(error.isEmpty()){uploadFailures=0;sampleUploadStatus="All samples synced"+(count>0?" · "+count+" uploaded":"");}
                else{sampleUploadStatus=left+" pending · "+error;uploadFailures=Math.min(6,uploadFailures+1);refreshTimer.postDelayed(retryUpload,Math.min(300000L,10000L*(1L<<uploadFailures)));}
                if(count>0)toast(count+(count==1?" sample uploaded":" samples uploaded")+(left>0?" · "+left+" pending":""));
                if(syncAgain&&error.isEmpty()){syncAgain=false;syncSamples();}
            });
        });
    }
    private boolean entriesQuiet(String msg){return msg.equals("Samples synchronized");}
    public void loadSamplePage(long before,Map<String,String> filter,java.util.function.Consumer<List<Map<String,String>>> done,java.util.function.Consumer<String> failed){
        metricsIo.execute(()->{try{
            List<Map<String,String>> list=new ArrayList<>();
            String sql=before>0?"SELECT id,data FROM samples WHERE id<? ORDER BY id DESC":"SELECT id,data FROM samples ORDER BY id DESC";
            try(Cursor c=db.rawQuery(sql,before>0?new String[]{Long.toString(before)}:null)){
                while(list.size()<30&&c.moveToNext()){JSONObject o=new JSONObject(c.getString(1));
                    if(!matchesSample(o,c.getString(0),filter))continue;
                    Map<String,String> row=new HashMap<>();
                    row.put("date",localDate(o));row.put("sizes",joined(o,"sizes"));row.put("colors",joined(o,"colors"));
                    row.put("localId",Long.toString(c.getLong(0)));for(String key:new String[]{"Design","Vendor","Brand","Category","Rate","Photo","Division","Section","Dept","category5","string_desc1","string_desc3","string_desc4"})row.put(key,o.optString(key,""));
                    row.put("status",o.optBoolean("synced")?"Synced":o.has("id")?"Pending":"Legacy local sample");list.add(row);
                }
            }
            runOnUiThread(()->{if(!isDestroyed())done.accept(list);});
        }catch(Exception e){runOnUiThread(()->{if(!isDestroyed())failed.accept("Could not load samples");});}});
    }
    private final android.util.LruCache<String,Bitmap> thumbnailCache=new android.util.LruCache<String,Bitmap>(12*1024*1024){@Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}};
    public void latestSample(java.util.function.Consumer<Map<String,String>> cb){
        loadSamplePage(0,Collections.emptyMap(),rows->cb.accept(rows.isEmpty()?Collections.emptyMap():rows.get(0)),e->toast(e));
    }
    public Bitmap libraryThumbnail(String path){
        if(path==null||path.isEmpty())return null;
        Bitmap cached=thumbnailCache.get(path);if(cached!=null)return cached;
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeFile(path,opt);
        if(opt.outWidth<=0||opt.outHeight<=0)return null;
        opt.inSampleSize=1;while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>320)opt.inSampleSize*=2;
        opt.inJustDecodeBounds=false;Bitmap decoded=BitmapFactory.decodeFile(path,opt);if(decoded!=null)thumbnailCache.put(path,decoded);return decoded;
    }
    private void samples(){
        add(body,secondary("+ Add New Sample",()->show("New Sample")),10);
        try(Cursor c=db.rawQuery("SELECT data FROM samples ORDER BY id DESC LIMIT 200",null)){while(c.moveToNext()){JSONObject o=new JSONObject(c.getString(0));LinearLayout v=card(o.optString("Design"),o.optString("Vendor")+" • "+o.optString("Category")+" • ₹"+o.optString("Rate")+" • "+(o.optBoolean("synced")?"Synced":o.has("id")?"Pending":"Legacy local sample"));if(!o.optString("Photo","").isEmpty()){ImageView im=new ImageView(this);im.setAdjustViewBounds(true);im.setMaxHeight(dp(150));im.setImageURI(Uri.fromFile(new File(o.optString("Photo"))));add(v,im,8);}}}catch(Exception e){toast(e.getMessage());}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==PHOTO){
            File capture=pendingCapture;pendingCapture=null;
            if(result==RESULT_OK&&capture!=null)loadGarment(null,capture);
            else if(capture!=null)capture.delete();
            return;
        }
        if(req==106){
            if(result==RESULT_FIRST_USER){pickSetupImage();return;}
            if(result==RESULT_OK&&data!=null){
                if("QR_CODE".equals(data.getStringExtra("SCAN_RESULT_FORMAT")))applySetup(data.getStringExtra("SCAN_RESULT"));
                else toast("Scan a Cloth O Fit setup QR");
            }
            return;
        }
        com.google.zxing.integration.android.IntentResult scan=com.google.zxing.integration.android.IntentIntegrator.parseActivityResult(req,result,data);
        if(scan!=null){if(isValidSetup(scan.getContents())){toast("Use Settings → Device setup");return;}if(scanResult!=null){scanResult.accept(scan.getContents()==null?"":scan.getContents());return;}if(scan.getContents()!=null&&scanCode!=null){scanCode.setText(scan.getContents());if(scanLookup!=null)scanLookup.run();}return;}
        if(result!=RESULT_OK||data==null)return;
        if(req==105&&data.getData()!=null){decodeSetupImage(data.getData());return;}
        if(req==104&&data.getData()!=null){loadGarment(data.getData(),null);return;}
        if((req==ITEM||req==VENDOR)&&data.getData()!=null){Uri uri=data.getData();try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);sources.edit().putString("uri"+req,uri.toString()).apply();}catch(Exception e){toast("Provider did not grant persistent access; select again to refresh.");}if(status!=null)status.setText("Importing master data…");io.execute(()->importCsv(uri,req));}
    }
    private static List<String> csvRow(PushbackReader r,char delimiter)throws IOException{
        ArrayList<String> a=new ArrayList<>();StringBuilder s=new StringBuilder();boolean quote=false,any=false;int x;
        while((x=r.read())!=-1){any=true;char ch=(char)x;if(ch=='"'){if(quote){int next=r.read();if(next=='"')s.append('"');else{quote=false;if(next!=-1)r.unread(next);}}else if(s.length()==0)quote=true;else s.append(ch);}
            else if(!quote&&ch==delimiter){a.add(s.toString());s.setLength(0);}
            else if(!quote&&(ch=='\n'||ch=='\r')){if(ch=='\r'){int next=r.read();if(next!=-1&&next!='\n')r.unread(next);}a.add(s.toString());return a;}else s.append(ch);}
        if(quote)throw new IOException("Unclosed quoted CSV field");if(!any)return null;a.add(s.toString());return a;
    }
    private static java.io.Reader masterReader(InputStream source)throws IOException{
        if(source==null)throw new IOException("Cannot open selected file");
        java.io.PushbackInputStream in=new java.io.PushbackInputStream(new java.io.BufferedInputStream(source),4);
        byte[] probe=new byte[4];int n=0;while(n<4){int v=in.read();if(v<0)break;probe[n++]=(byte)v;}
        int skip=0;java.nio.charset.Charset charset=StandardCharsets.UTF_8;
        if(n>=2&&(probe[0]&255)==255&&(probe[1]&255)==254){charset=StandardCharsets.UTF_16LE;skip=2;}
        else if(n>=2&&(probe[0]&255)==254&&(probe[1]&255)==255){charset=StandardCharsets.UTF_16BE;skip=2;}
        else if(n>=3&&(probe[0]&255)==239&&(probe[1]&255)==187&&(probe[2]&255)==191)skip=3;
        else if(n>=4&&probe[1]==0&&probe[3]==0)charset=StandardCharsets.UTF_16LE;
        else if(n>=4&&probe[0]==0&&probe[2]==0)charset=StandardCharsets.UTF_16BE;
        else if(n>=2&&probe[0]=='P'&&probe[1]=='K')throw new IOException("Excel/ZIP file detected. Select a CSV export, not XLSX.");
        if(n>skip)in.unread(probe,skip,n-skip);
        return new InputStreamReader(in,charset);
    }
    private static String masterColumn(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}
    private static boolean masterKey(String s){String c=masterColumn(s);return c.equals("barcode")||c.equals("itembarcode")||c.equals("itemcode");}
    private volatile boolean storageMaintenancePending=false;
    private volatile boolean workspaceForeground=true;
    private final java.util.concurrent.atomic.AtomicBoolean storageMaintenanceQueued=new java.util.concurrent.atomic.AtomicBoolean();
    private long storagePragma(String name){
        return android.database.DatabaseUtils.longForQuery(db,"PRAGMA "+name,null);
    }
    private void queueStorageMaintenance(){
        if(!storageMaintenancePending||workspaceForeground||io.isShutdown()||!storageMaintenanceQueued.compareAndSet(false,true))return;
        try{io.execute(()->{
            try{
                if(workspaceForeground||refreshing||!storageMaintenancePending||isDestroyed())return;
                long pages=storagePragma("page_count"),free=storagePragma("freelist_count"),size=storagePragma("page_size");
                // Reclaim only substantial unused space; otherwise SQLite can reuse it on the next refresh.
                if(free*size>=32L*1024*1024&&free>=pages/4&&pages>0){
                    long last=sources.getLong("last_storage_compact",0);
                    long now=System.currentTimeMillis();
                    File file=new File(db.getPath());
                    long available=new android.os.StatFs(file.getParent()).getAvailableBytes();
                    if(now-last>=7L*24*60*60*1000&&available>2L*file.length()+64L*1024*1024&&!workspaceForeground){
                        db.execSQL("VACUUM");
                        sources.edit().putLong("last_storage_compact",now).apply();
                    }
                }
                if(!workspaceForeground){
                    // PASSIVE does not wait for readers; SQLite may retain reusable WAL allocation.
                    try(Cursor checkpoint=db.rawQuery("PRAGMA wal_checkpoint(PASSIVE)",null)){checkpoint.moveToFirst();}
                }
                storageMaintenancePending=false;
            }catch(Exception e){android.util.Log.w("ClothStorage","Deferred database maintenance",e);}
            finally{storageMaintenanceQueued.set(false);}
        });}catch(java.util.concurrent.RejectedExecutionException e){storageMaintenanceQueued.set(false);}
    }
    private String refreshLabel(int req){
        long t=sources.getLong("last_ms"+req,0);
        if(t==0)return "Last refresh not recorded";
        return "Last refreshed "+new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",Locale.getDefault()).format(new java.util.Date(t));
    }
    private boolean online(){
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        if(cm==null)return false;
        android.net.Network n=cm.getActiveNetwork();
        android.net.NetworkCapabilities c=n==null?null:cm.getNetworkCapabilities(n);
        return c!=null&&c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
    private void refreshMasters(boolean manual){
        if(refreshing||checkingSetup)return;
        if(!configured()&&!sources.contains("uri"+ITEM)&&!sources.contains("uri"+VENDOR)){
            if(manual)toast("Link the Item Master and Vendor Master first.");
            return;
        }
        if(!manual){MasterJob.ensure(this);return;}
        if(!online()){MasterJob.ensure(this);toast("Offline — using last saved master data.");return;}
        refreshing=true;
        io.execute(()->{
            boolean ok=new MasterSync(getApplicationContext(),db).run(true);
            runOnUiThread(()->{
                refreshing=false;MasterJob.ensure(this);
                if(isDestroyed())return;
                if(!ok)toast("Refresh failed. Cached masters retained.");
                queueStorageMaintenance();
            });
        });
    }
    private long lastProgressPost=0;
    private synchronized void progress(int value,String message,boolean active,boolean failed){
        long now=android.os.SystemClock.elapsedRealtime();
        if(active&&!failed&&value>0&&value<100&&now-lastProgressPost<180)return;
        lastProgressPost=now;
        runOnUiThread(()->{if(!isDestroyed())ComposeWorkspace.syncProgress(this,value,message,active,failed);});
    }

    private static volatile java.lang.ref.WeakReference<MainActivity> currentScreen=new java.lang.ref.WeakReference<>(null);
    static final class MasterSync {
        private final Context context;
        private final SQLiteDatabase db;
        private final SharedPreferences sources;
        private final String url,key;
        private boolean single;
        MasterSync(Context context,SQLiteDatabase db){
            this.context=context;this.db=db;
            sources=context.getSharedPreferences("master_sources",MODE_PRIVATE);
            url=sources.getString("api_url","");key=sources.getString("api_key","");
        }
        private void checkSource()throws IOException{
            if(Thread.currentThread().isInterrupted()||!url.equals(sources.getString("api_url",""))||!key.equals(sources.getString("api_key","")))
                throw new IOException("Refresh interrupted");
        }
        private void progress(int value,String message,boolean active,boolean failed){
            MainActivity a=currentScreen.get();
            if(a!=null&&!a.isDestroyed())a.progress(value,message,active,failed);
        }
        private void changed(int req){
            MainActivity a=currentScreen.get();
            if(a==null||a.isDestroyed())return;
            if(req==ITEM)a.invalidateOptionCache();
            a.storageMaintenancePending=true;
            a.runOnUiThread(()->{
                if(a.isDestroyed())return;
                if(req==ITEM)a.warmVendorOptions();
                if(a.page.equals("Masters")||a.page.equals("Home"))a.show(a.page);
                a.queueStorageMaintenance();
            });
        }
        private boolean due(int req){return MasterJob.due(sources,req);}
        boolean run(boolean manual){
            synchronized(MasterSync.class){
                if(Thread.currentThread().isInterrupted())return false;
                if(url.isEmpty()){
                    single=true;boolean ok=true;
                    for(int req:new int[]{ITEM,VENDOR}){
                        String uri=sources.getString("uri"+req,null);
                        if(uri!=null&&(manual||due(req)))ok&=importCsv(Uri.parse(uri),req,0,100);
                    }
                    return ok;
                }
                if(!manual&&!due(ITEM)&&!due(VENDOR))return true;
                progress(0,"Checking connected master files…",true,false);
                String error="";int percent=0;
                try{
                JSONObject m=apiAt(new JSONObject().put("action","masters"),url,key).getJSONObject("masters");
                List<Integer> targets=new ArrayList<>();
                for(int req:new int[]{ITEM,VENDOR})if(manual||due(req))targets.add(req);
                int countTargets=targets.size(),completed=0,changed=0;
                for(int req:targets){checkSource();
                    String name=req==ITEM?"Item Master":"Vendor Master";
                    int start=completed*100/Math.max(1,countTargets);
                    int finish=(completed+1)*100/Math.max(1,countTargets);
                    JSONObject meta=m.getJSONObject(req==ITEM?"item":"vendor");
                    String id=meta.getString("id");long modified=meta.getLong("modified");
                    if(!id.matches("[A-Za-z0-9_-]+"))throw new IOException("Invalid master ID");
                    if(id.equals(sources.getString("remote_id"+req,""))&&modified==sources.getLong("remote_modified"+req,-1)&&android.database.DatabaseUtils.queryNumEntries(db,req==ITEM?"items":"vendors")>0){
                        sources.edit().putLong("last_ms"+req,System.currentTimeMillis()).apply();
                        completed++;percent=Math.min(99,finish);progress(percent,name+" is already current",true,false);continue;
                    }
                    File temp=File.createTempFile("master",".csv",context.getCacheDir());
                    try{
                        long expected=meta.getLong("size");
                        if(expected<=0)throw new IOException("Empty master file");
                        int downloadEnd=start+(finish-start)*70/100;
                        progress(start,"Downloading "+name+"…",true,false);
                        // Request a full block even at EOF. Apps Script clips the last range.
                        final int block=2097152;
                        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(temp),262144)){
                            long offset=0;
                            while(offset<expected){
                                checkSource();
                                JSONObject request=new JSONObject().put("action","web_master")
                                    .put("kind",req==ITEM?"item":"vendor").put("id",id)
                                    .put("modified",modified).put("offset",offset).put("limit",block);
                                JSONObject part;
                                for(int attempt=0;;attempt++){
                                    try{part=apiAt(request,url,key);break;}
                                    catch(IOException ex){
                                        if(attempt>=2||"Unauthorized".equals(ex.getMessage()))throw ex;
                                        Thread.sleep(750L<<attempt);
                                        checkSource();
                                    }
                                }
                                checkSource();
                                long next=part.getLong("next");
                                if(part.getLong("offset")!=offset||part.getLong("size")!=expected||
                                    next<=offset||next-offset>block||next>expected||
                                    !id.equals(part.optString("id",id))||part.optLong("modified",modified)!=modified)
                                    throw new IOException(name+" changed during download. Refresh again.");
                                byte[] bytes=android.util.Base64.decode(part.getString("data"),android.util.Base64.DEFAULT);
                                if(bytes.length!=next-offset)throw new IOException("Incomplete "+name+" range");
                                out.write(bytes);
                                offset=next;
                                int downloadPercent=(int)(offset*100/expected);
                                percent=start+(downloadEnd-start)*downloadPercent/100;
                                progress(percent,"Downloading "+name+" · "+downloadPercent+"%",true,false);
                            }
                        }
                        checkSource();
                        percent=downloadEnd;progress(percent,"Importing "+name+" into local database…",true,false);
                        if(!importCsv(Uri.fromFile(temp),req,downloadEnd,finish))throw new IOException(name+" import failed");
                        sources.edit().putString("remote_id"+req,id).putLong("remote_modified"+req,modified).apply();changed++;
                    }finally{temp.delete();}
                    completed++;percent=Math.min(99,finish);progress(percent,name+" updated",true,false);
                }
                progress(100,changed==0?"All master data and indexes are up to date":"Master data and dropdown indexes ready",false,false);
            }catch(Exception e){error="Master refresh failed: "+e.getMessage();progress(Math.min(99,percent),error,false,true);return false;}

                return true;
            }
        }
    private boolean importCsv(Uri uri,int req,int from,int to){
        String table=req==ITEM?"items":"vendors";int n=0;boolean success=false;String message;
        if(single)progress(from,"Importing master data…",true,false);
        try(InputStream in="file".equals(uri.getScheme())?new FileInputStream(new File(uri.getPath())):context.getContentResolver().openInputStream(uri);BufferedReader br=new BufferedReader(masterReader(in));PushbackReader r=new PushbackReader(br,1)){
            char delimiter=',';int best=-1,headerRow=0;String observed="";
            br.mark(4194304);
            for(char candidate:new char[]{',',';','\t','|'}){
                br.reset();br.mark(4194304);
                PushbackReader trialReader=new PushbackReader(br,1);
                for(int rowIndex=0;rowIndex<20;rowIndex++){
                    List<String> trial;
                    try{trial=csvRow(trialReader,candidate);}catch(IOException ex){break;}
                    if(trial==null)break;
                    boolean empty=true,found=false;for(String field:trial){if(!field.trim().isEmpty())empty=false;if(masterKey(field))found=true;}
                    if(empty)continue;
                    if(observed.isEmpty())observed=trial.toString();
                    if(req==ITEM&&!found)continue;
                    if(req==VENDOR&&trial.size()<2)continue;
                    int score=trial.size();
                    if(score>best){best=score;delimiter=candidate;headerRow=rowIndex;}
                    break;
                }
            }
            br.reset();
            if(best<0&&req==ITEM)throw new IOException("CSV headers not recognized. Detected: "+observed.substring(0,Math.min(180,observed.length()))+"; expected barcode or item_code.");
            for(int i=0;i<headerRow;i++)csvRow(r,delimiter);
            List<String> h=csvRow(r,delimiter);if(h==null)throw new IOException("Empty file");
            int key=-1,fallback=-1;
            for(int i=0;i<h.size();i++){h.set(i,h.get(i).replace("\ufeff","").trim());String col=masterColumn(h.get(i));if(key<0&&(col.equals("barcode")||col.equals("itembarcode")))key=i;if(fallback<0&&col.equals("itemcode"))fallback=i;}
            if(req==ITEM&&key<0&&fallback<0)throw new IOException("CSV needs a Barcode or Item Code column");
            db.beginTransactionNonExclusive();
            try{
                db.delete(table,null,null);
                if(req==ITEM){db.delete("sample_options",null,null);db.delete("barcode_search",null,null);}
                int[] fieldCols=new int[12];Arrays.fill(fieldCols,-1);
                String[] aliases={"vendor","category2","dept","category1","category4","stringdesc5","category5","stringdesc1","stringdesc4","stringdesc3","division","section"};
                for(int i=0;i<h.size();i++){
                    String col=norm(h.get(i));
                    if(col.equals("vendorname")||col.equals("supplier")||col.equals("suppliername")){if(fieldCols[0]<0)fieldCols[0]=i;}
                    if(col.equals("div")||col.equals("divisionname")){if(fieldCols[10]<0)fieldCols[10]=i;}
                    if(col.equals("sec")||col.equals("sectionname")){if(fieldCols[11]<0)fieldCols[11]=i;}
                    if(col.equals("department")||col.equals("product")){if(fieldCols[2]<0)fieldCols[2]=i;}
                    for(int a=0;a<aliases.length;a++)if(col.equals(aliases[a]))fieldCols[a]=i;
                }
                // Deduplicate index writes in bounded batches, without retaining the master in RAM.
                Set<String> recent=new HashSet<>();
                long lastReport=0;
                try(android.database.sqlite.SQLiteStatement insert=db.compileStatement(req==ITEM?"INSERT INTO items(code,data) VALUES(?,?)":"INSERT INTO vendors(data) VALUES(?)");
                    android.database.sqlite.SQLiteStatement idx=db.compileStatement("INSERT OR IGNORE INTO sample_options(grp,value) VALUES(?,?)");android.database.sqlite.SQLiteStatement search=db.compileStatement("INSERT OR REPLACE INTO barcode_search(code,dgn,brand,mrp,itemcode) VALUES(?,?,?,?,?)")){
                    List<String> row;
                    while((row=csvRow(r,delimiter))!=null){
                        if((n&511)==0)checkSource();
                        if(row.size()==1&&row.get(0).trim().isEmpty())continue;
                        if(row.size()!=h.size())throw new IOException("Invalid column count at record "+(n+2));
                        String code="";
                        if(req==ITEM){code=key>=0?row.get(key).trim():"";if(code.isEmpty()&&fallback>=0)code=row.get(fallback).trim();if(code.isEmpty())continue;}
                        JSONObject o=new JSONObject();for(int i=0;i<h.size();i++)o.put(h.get(i),row.get(i));
                        insert.clearBindings();if(req==ITEM){insert.bindString(1,code);insert.bindString(2,o.toString());}else insert.bindString(1,o.toString());insert.executeInsert();
                        if(req==ITEM){
                            indexBarcode(search,code,o);
                            String v=csvValue(row,fieldCols[0]),b=csvValue(row,fieldCols[1]),d=csvValue(row,fieldCols[2]);
                            String[] detail=new String[SAMPLE_FIELDS.length];for(int f=0;f<detail.length;f++)detail[f]=csvValue(row,fieldCols[f+3]);
                            entryIndex(idx,recent,csvValue(row,fieldCols[10]),csvValue(row,fieldCols[11]),v,d,detail);
                            if(!v.isEmpty()){
                                fastIndex(idx,recent,groupKey("vendor","","",""),v);
                                fastIndex(idx,recent,groupKey("category2",v,"",""),b);
                                fastIndex(idx,recent,groupKey("dept",v,b,""),d);
                                for(int f=0;f<SAMPLE_FIELDS.length;f++)fastIndex(idx,recent,groupKey(SAMPLE_FIELDS[f],v,b,d),csvValue(row,fieldCols[f+3]));
                            }
                        }
                        n++;
                        long now=android.os.SystemClock.elapsedRealtime();
                        if(now-lastReport>=350){lastReport=now;progress(Math.min(99,from),"Saving "+(req==ITEM?"items and indexes":"vendors")+" · "+n+" records",true,false);}
                    }
                }
                if(n==0)throw new IOException("No data rows");
                if(req==ITEM)db.execSQL("INSERT OR REPLACE INTO sample_index_meta(id,version) VALUES(1,4)");
                progress(Math.min(99,to),"Finalizing local master data · "+n+" records",true,false);
                checkSource();db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            
            changed(req);
            success=true;sources.edit().putLong("last_ms"+req,System.currentTimeMillis()).putString("last",new java.text.SimpleDateFormat("dd MMM yyyy HH:mm",Locale.getDefault()).format(new java.util.Date())).apply();message="Imported "+n+" records";
        }catch(Exception e){message="Import failed; previous data retained. "+e.getMessage();}
        if(single)progress(success?100:from,success?"Master data and indexes ready":message,false,!success);

        if(single){
            final String result=message;
            MainActivity a=currentScreen.get();if(a!=null)a.runOnUiThread(()->{if(!a.isDestroyed()&&a.workspaceForeground)a.toast(result);});
        }
        return success;
    }
    }
    private void importCsv(Uri uri,int req){
        synchronized(MasterSync.class){
            MasterSync sync=new MasterSync(getApplicationContext(),db);sync.single=true;
            sync.importCsv(uri,req,0,100);
        }
        MasterJob.ensure(this);
    }
    public boolean smoothDisplayEnabled(){return sources.getBoolean("smooth_display",true);}
    public void setSmoothDisplay(boolean enabled){sources.edit().putBoolean("smooth_display",enabled).apply();applyDisplayPreference();}
    // Return refresh control to the system after touch and fling activity.
    private float motionRate;
    private final Runnable releaseRate=()->requestRate(0f);
    private void requestRate(float hz){
        android.view.WindowManager.LayoutParams lp=getWindow().getAttributes();
        if(lp.preferredRefreshRate!=hz){lp.preferredRefreshRate=hz;getWindow().setAttributes(lp);}
    }
    private void applyDisplayPreference(){
        android.os.PowerManager power=(android.os.PowerManager)getSystemService(POWER_SERVICE);
        android.view.Display display=getWindowManager().getDefaultDisplay();
        motionRate=0;
        if(display!=null&&smoothDisplayEnabled()&&(power==null||!power.isPowerSaveMode())){
            android.view.Display.Mode current=display.getMode();
            for(android.view.Display.Mode mode:display.getSupportedModes()){
                float hz=mode.getRefreshRate();
                if(mode.getPhysicalWidth()==current.getPhysicalWidth()&&mode.getPhysicalHeight()==current.getPhysicalHeight()
                   &&hz>=59f&&hz<=120.5f)motionRate=Math.max(motionRate,hz);
            }
        }
        requestRate(motionRate);
        refreshTimer.removeCallbacks(releaseRate);
        refreshTimer.postDelayed(releaseRate,1800);
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
        int action=event.getActionMasked();
        if(action==android.view.MotionEvent.ACTION_DOWN){
            refreshTimer.removeCallbacks(releaseRate);
            requestRate(motionRate);
        }else if(action==android.view.MotionEvent.ACTION_UP||action==android.view.MotionEvent.ACTION_CANCEL){
            refreshTimer.postDelayed(releaseRate,1800);
        }
        return super.dispatchTouchEvent(event);
    }
    @Override protected void onResume(){super.onResume();workspaceForeground=true;if(sources!=null)applyDisplayPreference();if(sources!=null){refreshTimer.removeCallbacks(themeTick);if(resolveTheme(themeMode())!=light)applyPreferredTheme();else applySystemBars();refreshTimer.postDelayed(themeTick,60000L);refreshMasters(false);syncSamples();if(pendingUpdate!=null&&getPackageManager().canRequestPackageInstalls()){File f=pendingUpdate;pendingUpdate=null;installUpdate(f);}checkUpdates(false);}}
    private void editBackground(){
        if(originalPhoto==null){toast("Capture a photo first");return;}
        new AlertDialog.Builder(this).setTitle("Edit photo").setItems(new String[]{"Cutout & straighten","Original","Rotate 90°"},(d,w)->{
            final Bitmap original=originalPhoto,current=photo;
            final int request=++photoRequest,generation=formGeneration;
            java.util.function.Consumer<Bitmap> apply=result->{
                if(isDestroyed()||request!=photoRequest||generation!=formGeneration||!page.equals("New Sample"))return;
                photo=result;
                if(photoView!=null)photoView.setImageBitmap(photo);
                if(composePhotoChanged!=null)composePhotoChanged.run();
            };
            if(w==0)new CutoutEditor(this,current,imageIo,edit,next->{
                if(request==photoRequest&&generation==formGeneration){edit=next;apply.accept(next.flat);}
            }).show();
            else if(w==1){clearCut();apply.accept(original);}
            else imageIo.execute(()->{
                Matrix m=new Matrix();m.postRotate(90);
                Bitmap rotated=Bitmap.createBitmap(current,0,0,current.getWidth(),current.getHeight(),m,true);
                runOnUiThread(()->{if(request==photoRequest){clearCut();apply.accept(rotated);}});
            });
        }).show();
    }
    private class IconView extends View {
        final int kind,ink; final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        IconView(int k,int c){super(MainActivity.this);kind=k;ink=c;setLayerType(View.LAYER_TYPE_SOFTWARE,null);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        private void line(Canvas c,float... a){Path p=new Path();p.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)p.lineTo(a[i],a[i+1]);c.drawPath(p,pen);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();c.scale(getWidth()/24f,getHeight()/24f);pen.setColor(ink);pen.setShadowLayer(1.25f,.7f,1.4f,0x66303b50);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1.65f);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
            switch(kind){
            case 0:line(c,3,10,12,3,21,10);line(c,5,9,5,21,10,21,10,14,14,14,14,21,19,21,19,9);break;
            case 1:line(c,12,2,22,7,22,17,12,22,2,17,2,7,12,2,22,7);line(c,2,7,12,12,22,7);line(c,12,12,12,22);break;
            case 2:for(int i=4;i<=20;i+=3)c.drawLine(i,4,i,20,pen);break;
            case 3:line(c,2,8,12,3,22,8,12,13,2,8);line(c,2,12,12,17,22,12);line(c,2,16,12,21,22,16);break;
            case 4:pen.setStyle(Paint.Style.FILL);for(int i=5;i<=19;i+=7)c.drawCircle(i,12,1.5f,pen);break;
            case 5:c.drawCircle(9,7,3,pen);c.drawCircle(17,8,2.5f,pen);c.drawArc(2,12,16,25,180,180,false,pen);c.drawArc(14,13,23,24,180,180,false,pen);break;
            case 6:line(c,7,19,5,19,3,17,3,13,6,10,8,10);c.drawArc(7,3,19,17,180,180,false,pen);line(c,19,10,22,12,22,16,19,19,17,19);line(c,12,21,12,12,8,16);line(c,12,12,16,16);break;
            }c.restore();}
    }
    private void toast(String s){if(isDestroyed())return;runOnUiThread(()->{if(!isDestroyed()&&!ComposeWorkspace.notice(this,s))Toast.makeText(this,s,Toast.LENGTH_LONG).show();});}
    @Override protected void onPause(){refreshTimer.removeCallbacks(releaseRate);requestRate(0f);workspaceForeground=false;queueStorageMaintenance();refreshTimer.removeCallbacks(themeTick);if(nearby!=null)nearby.stop();super.onPause();}
    @Override protected void onDestroy(){clearCut();if(nearby!=null)nearby.stop();ComposeWorkspace.unmount(this);dismissPicker();refreshTimer.removeCallbacks(refreshTick);refreshTimer.removeCallbacks(retryUpload);refreshTimer.removeCallbacks(themeTick);io.shutdown();lookupIo.shutdownNow();metricsIo.shutdownNow();sampleIo.shutdown();imageIo.shutdownNow();uploadIo.shutdown();pickerIo.shutdownNow();barcodeIo.shutdownNow();barcodeOptionIo.shutdownNow();thumbnailCache.evictAll();updateIo.shutdownNow();super.onDestroy();}
}
