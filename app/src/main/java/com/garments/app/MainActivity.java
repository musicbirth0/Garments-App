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

public class MainActivity extends Activity {
    private int WHITE=0xfffaf4ff, MUTED=0xffd5c5eb; private static final int PURPLE=0xff792ac5;
    private static final int ITEM=101,VENDOR=102,PHOTO=103;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private SQLiteDatabase db;
    private LinearLayout root, body;
    private TextView status;
    private EditText vendor, category, rate, design, fabric, notes;
    private ImageView photoView;
    private Bitmap photo, originalPhoto;
    private EditText scanCode;
    private Runnable scanLookup;
    private android.content.SharedPreferences sources;
    private boolean refreshing=false;
    private static final long MASTER_INTERVAL=24L*60*60*1000;
    private final android.os.Handler refreshTimer=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refreshTick=new Runnable(){public void run(){refreshMasters(false);refreshTimer.postDelayed(this,15*60*1000L);}};
    private boolean light=false;
    private String page="Home";
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setStatusBarColor(0xff211036);
        getWindow().setNavigationBarColor(0xff211036);
        db=openOrCreateDatabase("cloth_fit_v1.db",MODE_PRIVATE,null);
        db.execSQL("CREATE TABLE IF NOT EXISTS items (code TEXT PRIMARY KEY, data TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS vendors (id INTEGER PRIMARY KEY, data TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS samples (id INTEGER PRIMARY KEY, data TEXT NOT NULL)");
        sources=getSharedPreferences("master_sources",MODE_PRIVATE);
        light=sources.getBoolean("light_theme",false);
        show("Home");
        refreshMasters(false);
        refreshTimer.postDelayed(refreshTick,15*60*1000L);
    }
    private GradientDrawable glass(boolean accent){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,accent?new int[]{0xffaa4be0,0xff7625b9,0xff591b95}:light?new int[]{0xfffefcff,0xfff0e6fa}:new int[]{0xff61497d,0xff3e2a55,0xff30203f});
        d.setCornerRadius(dp(20));d.setStroke(dp(1),light&&!accent?0xffd9c9e8:0xff9475b6);return d;
    }
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private void add(LinearLayout l,View v,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);l.addView(v,p);}
    private Button button(String s,Runnable a){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(Color.WHITE);b.setTypeface(null,Typeface.BOLD);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x40ffffff),glass(true),null));b.setMinHeight(dp(54));b.setElevation(dp(3));b.setOnClickListener(v->a.run());return b;}
    private LinearLayout card(String title,String subtitle){LinearLayout c=vertical();c.setPadding(dp(16),dp(14),dp(16),dp(14));c.setBackground(glass(false));TextView t=label(title,19,WHITE);t.setTypeface(null,Typeface.BOLD);c.addView(t);add(c,label(subtitle,14,MUTED),5);add(body,c,12);return c;}
    private void show(String p){
        page=p;WHITE=light?0xff28183d:0xfffaf4ff;MUTED=light?0xff665478:0xffd5c5eb;root=vertical();root.setPadding(dp(16),dp(12),dp(16),dp(12));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,light?new int[]{0xfff8f2ff,0xffe9d9f7,0xfff6f0fc}:new int[]{0xff150d29,0xff382052,0xff20112f}));
        root.setOnApplyWindowInsetsListener((v,in)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(16)+i.left,dp(12)+i.top,dp(16)+i.right,dp(12)+i.bottom);}return in;});
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView menu=label(p.equals("Home")?"☰":"‹",27,WHITE);menu.setPadding(dp(4),0,dp(16),0);menu.setOnClickListener(v->{if(p.equals("Home"))show("More");else show("Home");});top.addView(menu);
        TextView brand=label(p.equals("Home")?"Cloth ‘O’ Fit":p,23,WHITE);brand.setTypeface(null,Typeface.BOLD);top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView bell=label("♧",24,WHITE);bell.setContentDescription("Master refresh status");bell.setOnClickListener(v->show("Masters"));top.addView(bell);root.addView(top);
        ScrollView sc=new ScrollView(this);body=vertical();body.setPadding(0,dp(6),0,dp(14));sc.addView(body);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=new LinearLayout(this);nav.setBackground(glass(false));nav.setPadding(dp(5),dp(5),dp(5),dp(5));nav.setElevation(dp(8));
        String[] names={"Home","Samples","Barcode","Masters","More"};
        String[] icons={"⌂","◇","▥","▱","•••"};
        for(int j=0;j<names.length;j++){String n=names[j];LinearLayout tab=vertical();tab.setGravity(Gravity.CENTER);tab.setPadding(0,dp(7),0,dp(7));if(n.equals(p))tab.setBackground(glass(true));IconView ic=new IconView(j,n.equals(p)?Color.WHITE:WHITE);tab.addView(ic,new LinearLayout.LayoutParams(dp(25),dp(25)));TextView t=label(n,11,n.equals(p)?Color.WHITE:MUTED);t.setGravity(Gravity.CENTER);tab.addView(t);tab.setOnClickListener(v->show(n));nav.addView(tab,new LinearLayout.LayoutParams(0,-2,1));}
        root.addView(nav);setContentView(root);root.requestApplyInsets();
        switch(p){case "Home":home();break;case "Samples":samples();break;case "Barcode":barcode();break;case "Masters":masters();break;case "New Sample":newSample();break;case "More":card("Cloth ‘O’ Fit","Offline sample workspace");add(body,button(light?"Switch to dark theme":"Switch to light theme",()->{light=!light;sources.edit().putBoolean("light_theme",light).apply();show("More");}),12);add(body,button("Masters & Sync",()->show("Masters")),12);break;}
        body.setAlpha(0f);body.setTranslationY(dp(8));body.animate().alpha(1f).translationY(0f).setDuration(160).start();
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
    private void home(){
        LinearLayout branding=new LinearLayout(this);branding.setGravity(Gravity.CENTER_VERTICAL);ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.garments_launcher);branding.addView(logo,new LinearLayout.LayoutParams(dp(58),dp(58)));
        LinearLayout words=vertical();words.setPadding(dp(12),0,0,0);TextView title=label("Cloth ‘O’ Fit",26,WHITE);title.setTypeface(null,Typeface.BOLD_ITALIC);words.addView(title);words.addView(label("Garment Sample Management",12,MUTED));branding.addView(words);add(body,branding,12);
        TextView greeting=label("Welcome",24,WHITE);greeting.setTypeface(null,Typeface.BOLD);add(body,greeting,15);add(body,label("Capture, organize and manage your garment samples & masters.",14,MUTED),3);
        LinearLayout first=new LinearLayout(this);tile(first,"♙","Total Vendors",number(count("vendors")),true,()->show("Masters"));tile(first,"◇","Total Samples",number(count("samples")),false,()->show("Samples"));add(body,first,16);
        LinearLayout second=new LinearLayout(this);tile(second,"☁","Pending Sync",number(count("samples")),true,()->show("Masters"));tile(second,"▥","Item Master",number(count("items")),false,()->show("Barcode"));add(body,second,9);
        add(body,button("+  Add New Sample",()->show("New Sample")),15);
        add(body,label("Quick Access",17,WHITE),16);LinearLayout quick=new LinearLayout(this);shortcut(quick,"▥","Barcode Master",()->show("Barcode"));shortcut(quick,"▱","Item Master",()->show("Masters"));shortcut(quick,"♙","Vendor Master",()->show("Masters"));add(body,quick,8);
    }
    private EditText field(String hint){EditText e=new EditText(this);e.setTextColor(WHITE);e.setHintTextColor(MUTED);e.setHint(hint);e.setSingleLine(true);e.setPadding(dp(14),dp(12),dp(14),dp(12));e.setBackground(glass(false));add(body,e,10);return e;}
    private void barcode(){
        card("Barcode Master","Scan or type a barcode to view all item details.");
        add(body,button("▥  Scan Barcode",()->{new com.google.zxing.integration.android.IntentIntegrator(this).setPrompt("Align barcode inside the frame").setBeepEnabled(false).setOrientationLocked(false).initiateScan();}),8);
        EditText code=field("Enter barcode / item code");code.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        LinearLayout results=vertical();
        Runnable lookup=()->{results.removeAllViews();String key=code.getText().toString().trim();if(key.isEmpty())return;
            try(Cursor c=db.rawQuery("SELECT data FROM items WHERE code=?",new String[]{key})){
                if(!c.moveToFirst()){add(results,label("Item not found. Import or refresh the Item Master.",16,MUTED),15);return;}
                JSONObject item=new JSONObject(c.getString(0));Iterator<String> k=item.keys();
                while(k.hasNext()){String n=k.next();TextView t=label(n+"   •   "+item.optString(n),16,WHITE);t.setPadding(dp(13),dp(12),dp(13),dp(12));t.setBackground(glass(false));add(results,t,6);}
            }catch(Exception e){add(results,label("Lookup failed: "+e.getMessage(),14,MUTED),8);}
        };
        scanCode=code;scanLookup=lookup;add(body,button("Search Item Master",lookup),12);code.setOnEditorActionListener((t,a,e)->{lookup.run();return true;});add(body,results,12);
    }
    private void masters(){
        card("Masters & Sync","Link the private Drive CSV files once using the Android file picker.");
        add(body,button("Refresh linked master files",()->refreshMasters(true)),8);
        card("Item Master",count("items")+" barcode records • "+refreshLabel(ITEM));
        add(body,button("Import Item Master CSV",()->pick(ITEM)),8);
        card("Vendor Master",count("vendors")+" vendor records • "+refreshLabel(VENDOR));
        add(body,button("Import Vendor Master CSV",()->pick(VENDOR)),8);
        status=label("Link each master once. Automatic refresh every 24 hours when online and app is active; cached data remains available offline. "+(refreshing?"Refreshing…":"Use manual refresh to override the interval."),14,MUTED);add(body,status,16);
    }
    private void pick(int req){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,req);}
    private void newSample(){
        photo=null;originalPhoto=null;photoView=new ImageView(this);photoView.setAdjustViewBounds(true);photoView.setMaxHeight(dp(230));photoView.setBackground(glass(false));photoView.setMinimumHeight(dp(140));add(body,photoView,10);
        add(body,button("Capture garment photo",()->{try{startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE),PHOTO);}catch(Exception e){toast("Camera unavailable");}}),8);
        add(body,button("Edit photo background",()->editBackground()),8);
        vendor=field("Vendor name");category=field("Product category");rate=field("Rate (INR)");rate.setInputType(8194);design=field("Design number");fabric=field("Fabric");notes=field("Notes");
        add(body,button("Save Sample",()->saveSample()),16);
    }
    private void saveSample(){
        if(vendor.getText().toString().trim().isEmpty()||design.getText().toString().trim().isEmpty()){toast("Vendor and design number are required");return;}
        try{
            JSONObject o=new JSONObject();o.put("Vendor",vendor.getText());o.put("Category",category.getText());o.put("Rate",rate.getText());o.put("Design",design.getText());o.put("Fabric",fabric.getText());o.put("Notes",notes.getText());o.put("Created",System.currentTimeMillis());
            if(photo!=null){File f=new File(getFilesDir(),UUID.randomUUID()+".jpg");try(FileOutputStream out=new FileOutputStream(f)){photo.compress(Bitmap.CompressFormat.JPEG,85,out);}o.put("Photo",f.getAbsolutePath());}
            ContentValues cv=new ContentValues();cv.put("data",o.toString());db.insertOrThrow("samples",null,cv);show("Samples");
        }catch(Exception e){toast("Save failed: "+e.getMessage());}
    }
    private void samples(){
        add(body,button("+ Add New Sample",()->show("New Sample")),10);
        try(Cursor c=db.rawQuery("SELECT data FROM samples ORDER BY id DESC LIMIT 200",null)){while(c.moveToNext()){JSONObject o=new JSONObject(c.getString(0));LinearLayout v=card(o.optString("Design"),o.optString("Vendor")+" • "+o.optString("Category")+" • ₹"+o.optString("Rate"));if(o.has("Photo")){ImageView im=new ImageView(this);im.setAdjustViewBounds(true);im.setMaxHeight(dp(150));im.setImageURI(Uri.fromFile(new File(o.optString("Photo"))));add(v,im,8);}}}catch(Exception e){toast(e.getMessage());}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        com.google.zxing.integration.android.IntentResult scan=com.google.zxing.integration.android.IntentIntegrator.parseActivityResult(req,result,data);
        if(scan!=null){if(scan.getContents()!=null&&scanCode!=null){scanCode.setText(scan.getContents());if(scanLookup!=null)scanLookup.run();}return;}
        if(result!=RESULT_OK||data==null)return;
        if(req==PHOTO){if(data.getExtras()!=null){photo=(Bitmap)data.getExtras().get("data");if(photo!=null&&photoView!=null){originalPhoto=photo;photoView.setImageBitmap(photo);}}return;}
        if((req==ITEM||req==VENDOR)&&data.getData()!=null){Uri uri=data.getData();try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);sources.edit().putString("uri"+req,uri.toString()).apply();}catch(Exception e){toast("Provider did not grant persistent access; select again to refresh.");}if(status!=null)status.setText("Importing master data…");io.execute(()->importCsv(uri,req));}
    }
    private static List<String> csvRow(PushbackReader r)throws IOException{
        ArrayList<String> a=new ArrayList<>();StringBuilder s=new StringBuilder();boolean quote=false,any=false;int x;
        while((x=r.read())!=-1){any=true;char ch=(char)x;if(ch=='"'){if(quote){int next=r.read();if(next=='"')s.append('"');else{quote=false;if(next!=-1)r.unread(next);}}else if(s.length()==0)quote=true;else s.append(ch);}
            else if(!quote&&ch==','){a.add(s.toString());s.setLength(0);}
            else if(!quote&&(ch=='\n'||ch=='\r')){if(ch=='\r'){int next=r.read();if(next!=-1&&next!='\n')r.unread(next);}a.add(s.toString());return a;}else s.append(ch);}
        if(quote)throw new IOException("Unclosed quoted CSV field");if(!any)return null;a.add(s.toString());return a;
    }
    private void importCsv(Uri uri,int req){
        String table=req==ITEM?"items":"vendors";int n=0;boolean success=false;String message;
        try(InputStream in=getContentResolver().openInputStream(uri);PushbackReader r=new PushbackReader(new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8)),1)){
            List<String> h=csvRow(r);if(h==null)throw new IOException("Empty file");h.set(0,h.get(0).replace("\ufeff",""));int key=-1;
            if(req==ITEM){for(int i=0;i<h.size();i++){String col=h.get(i).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");if(col.equals("barcode")||col.equals("itembarcode")){key=i;break;}}if(key<0)for(int i=0;i<h.size();i++)if(h.get(i).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","").equals("itemcode")){key=i;break;}if(key<0)throw new IOException("CSV needs a Barcode or Item Code column");}
            db.beginTransaction();try{db.delete(table,null,null);List<String> row;while((row=csvRow(r))!=null){if(row.size()==1&&row.get(0).trim().isEmpty())continue;if(row.size()!=h.size())throw new IOException("Invalid column count at record "+(n+2));JSONObject o=new JSONObject();for(int i=0;i<h.size();i++)o.put(h.get(i),row.get(i));ContentValues cv=new ContentValues();if(req==ITEM){String code=row.get(key).trim();if(code.isEmpty())continue;cv.put("code",code);}cv.put("data",o.toString());db.insertOrThrow(table,null,cv);n++;}if(n==0)throw new IOException("No data rows");db.setTransactionSuccessful();}finally{db.endTransaction();}
            success=true;sources.edit().putLong("last_ms"+req,System.currentTimeMillis()).putString("last",new java.text.SimpleDateFormat("dd MMM yyyy HH:mm",Locale.getDefault()).format(new java.util.Date())).apply();message="Imported "+n+" records";
        }catch(Exception e){message="Import failed; previous data retained. "+e.getMessage();}
        final boolean ok=success;final String msg=message;runOnUiThread(()->{if(isDestroyed())return;if(ok&&(page.equals("Masters")||page.equals("Home")))show(page);if(status!=null&&page.equals("Masters"))status.setText(msg);toast(msg);});
    }
    private String refreshLabel(int req){
        long t=sources.getLong("last_ms"+req,0);
        if(t==0)return "Last refresh not recorded";
        return "Last refreshed "+new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a",Locale.getDefault()).format(new java.util.Date(t));
    }
    private boolean due(int req){long t=sources.getLong("last_ms"+req,0);long now=System.currentTimeMillis();return t==0||now<t||now-t>=MASTER_INTERVAL;}
    private boolean online(){
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        if(cm==null)return false;
        android.net.Network n=cm.getActiveNetwork();
        android.net.NetworkCapabilities c=n==null?null:cm.getNetworkCapabilities(n);
        return c!=null&&c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }
    private void refreshMasters(boolean manual){
        if(refreshing)return;
        String a=sources.getString("uri"+ITEM,null),b=sources.getString("uri"+VENDOR,null);
        if(a==null&&b==null){if(manual)toast("Link the Item Master and Vendor Master first.");return;}
        final boolean itemDue=a!=null&&(manual||due(ITEM)),vendorDue=b!=null&&(manual||due(VENDOR));
        if(!itemDue&&!vendorDue)return;
        if(!online()){if(manual)toast("Offline — using last saved master data.");return;}
        refreshing=true;if(manual&&status!=null)status.setText("Refreshing linked masters…");
        io.execute(()->{try{if(itemDue)importCsv(Uri.parse(a),ITEM);if(vendorDue)importCsv(Uri.parse(b),VENDOR);}finally{runOnUiThread(()->refreshing=false);}});
    }
    @Override protected void onResume(){super.onResume();if(sources!=null)refreshMasters(false);}
    private void editBackground(){
        if(originalPhoto==null){toast("Capture a photo first");return;}
        new AlertDialog.Builder(this).setTitle("Background style").setItems(new String[]{"Original","White studio (plain background)","Dark studio (plain background)","Rotate 90°"},(d,w)->{
            if(w==0)photo=originalPhoto;
            else if(w==3){Matrix m=new Matrix();m.postRotate(90);photo=Bitmap.createBitmap(photo,0,0,photo.getWidth(),photo.getHeight(),m,true);}
            else photo=replaceEdgeBackground(originalPhoto,w==1?Color.WHITE:0xff231b2b);
            photoView.setImageBitmap(photo);
        }).show();
    }
    private Bitmap replaceEdgeBackground(Bitmap src,int bg){
        int w=src.getWidth(),h=src.getHeight(),n=w*h;int[] pix=new int[n];src.getPixels(pix,0,w,0,0,w,h);boolean[] seen=new boolean[n];int[] q=new int[n];int head=0,tail=0;int[] corners={pix[0],pix[w-1],pix[n-w],pix[n-1]};
        for(int i=0;i<n;i++){if(i<w||i>=n-w||i%w==0||i%w==w-1){if(matchesBg(pix[i],corners)){seen[i]=true;q[tail++]=i;}}}
        while(head<tail){int i=q[head++];pix[i]=bg;int[] neighbors={i%w>0?i-1:-1,i%w<w-1?i+1:-1,i-w,i+w};for(int j:neighbors)if(j>=0&&j<n&&!seen[j]&&matchesBg(pix[j],corners)){seen[j]=true;q[tail++]=j;}}
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);out.setPixels(pix,0,w,0,0,w,h);return out;
    }
    private boolean matchesBg(int a,int[] colors){for(int b:colors){int r=Color.red(a)-Color.red(b),g=Color.green(a)-Color.green(b),bl=Color.blue(a)-Color.blue(b);if(r*r+g*g+bl*bl<3600)return true;}return false;}
    private class IconView extends View {
        final int kind,ink; final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        IconView(int k,int c){super(MainActivity.this);kind=k;ink=c;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        private void line(Canvas c,float... a){Path p=new Path();p.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)p.lineTo(a[i],a[i+1]);c.drawPath(p,pen);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();c.scale(getWidth()/24f,getHeight()/24f);pen.setColor(ink);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1.65f);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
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
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override protected void onDestroy(){refreshTimer.removeCallbacks(refreshTick);io.shutdown();super.onDestroy();}
}
