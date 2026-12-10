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
    private static final int WHITE=0xfffaf4ff, MUTED=0xffd5c5eb, PURPLE=0xff792ac5;
    private static final int ITEM=101,VENDOR=102,PHOTO=103;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private SQLiteDatabase db;
    private LinearLayout root, body;
    private TextView status;
    private EditText vendor, category, rate, design, fabric, notes;
    private ImageView photoView;
    private Bitmap photo;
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
        show("Home");
    }
    private GradientDrawable glass(boolean accent){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,accent?new int[]{0xffa34ee5,0xff5820a0}:new int[]{0xff543c72,0xff302145});
        d.setCornerRadius(dp(17));d.setStroke(dp(1),0xff9475b6);return d;
    }
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private void add(LinearLayout l,View v,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);l.addView(v,p);}
    private Button button(String s,Runnable a){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(WHITE);b.setBackground(glass(true));b.setMinHeight(dp(48));b.setOnClickListener(v->a.run());return b;}
    private LinearLayout card(String title,String subtitle){LinearLayout c=vertical();c.setPadding(dp(16),dp(14),dp(16),dp(14));c.setBackground(glass(false));TextView t=label(title,19,WHITE);t.setTypeface(null,Typeface.BOLD);c.addView(t);add(c,label(subtitle,14,MUTED),5);add(body,c,12);return c;}
    private void show(String p){
        page=p;root=vertical();root.setPadding(dp(16),dp(12),dp(16),dp(12));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff27123f,0xff48216a,0xff19142f}));
        root.setOnApplyWindowInsetsListener((v,in)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(16)+i.left,dp(12)+i.top,dp(16)+i.right,dp(12)+i.bottom);}return in;});
        TextView brand=label("Cloth ‘O’ Fit",29,WHITE);brand.setTypeface(null,Typeface.BOLD);root.addView(brand);
        add(root,label(p+"  •  Garment sample management",14,MUTED),3);
        ScrollView sc=new ScrollView(this);body=vertical();body.setPadding(0,dp(6),0,dp(14));sc.addView(body);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout nav=new LinearLayout(this);nav.setBackground(glass(false));
        for(String n:new String[]{"Home","Samples","Barcode","Masters"}){TextView t=label(n,13,n.equals(p)?WHITE:MUTED);t.setGravity(Gravity.CENTER);t.setPadding(0,dp(17),0,dp(17));t.setOnClickListener(v->show(n));nav.addView(t,new LinearLayout.LayoutParams(0,-2,1));}
        root.addView(nav);setContentView(root);
        switch(p){case "Home":home();break;case "Samples":samples();break;case "Barcode":barcode();break;case "Masters":masters();break;case "New Sample":newSample();break;}
    }
    private long count(String table){return android.database.DatabaseUtils.queryNumEntries(db,table);}
    private void home(){
        card("Welcome","Your garment workspace • Offline ready");
        card("Item Master",count("items")+" indexed items").setOnClickListener(v->show("Barcode"));
        card("Vendor Master",count("vendors")+" records").setOnClickListener(v->show("Masters"));
        card("Total Samples",count("samples")+" locally saved samples").setOnClickListener(v->show("Samples"));
        add(body,button("+ Add New Sample",()->show("New Sample")),16);
        card("Master data","Import CSV files from Google Drive using the Android file picker.").setOnClickListener(v->show("Masters"));
    }
    private EditText field(String hint){EditText e=new EditText(this);e.setTextColor(WHITE);e.setHintTextColor(MUTED);e.setHint(hint);e.setSingleLine(true);e.setPadding(dp(14),dp(12),dp(14),dp(12));e.setBackground(glass(false));add(body,e,10);return e;}
    private void barcode(){
        card("Barcode lookup","Type or paste an item barcode. USB and Bluetooth keyboard-style scanners can enter it here.");
        EditText code=field("Enter barcode / item code");code.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        LinearLayout results=vertical();
        Runnable lookup=()->{results.removeAllViews();String key=code.getText().toString().trim();if(key.isEmpty())return;
            try(Cursor c=db.rawQuery("SELECT data FROM items WHERE code=?",new String[]{key})){
                if(!c.moveToFirst()){add(results,label("Item not found. Import or refresh the Item Master.",16,MUTED),15);return;}
                JSONObject item=new JSONObject(c.getString(0));Iterator<String> k=item.keys();
                while(k.hasNext()){String n=k.next();TextView t=label(n+"   •   "+item.optString(n),16,WHITE);t.setPadding(dp(13),dp(12),dp(13),dp(12));t.setBackground(glass(false));add(results,t,6);}
            }catch(Exception e){add(results,label("Lookup failed: "+e.getMessage(),14,MUTED),8);}
        };
        add(body,button("Search Item Master",lookup),12);code.setOnEditorActionListener((t,a,e)->{lookup.run();return true;});add(body,results,12);
    }
    private void masters(){
        card("Item Master",count("items")+" barcode records");
        add(body,button("Import Item Master CSV",()->pick(ITEM)),8);
        card("Vendor Master",count("vendors")+" vendor records");
        add(body,button("Import Vendor Master CSV",()->pick(VENDOR)),8);
        status=label("Choose a CSV from Google Drive or local storage. Imports replace the selected master only after successful parsing.",14,MUTED);add(body,status,16);
    }
    private void pick(int req){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,req);}
    private void newSample(){
        photo=null;photoView=new ImageView(this);photoView.setAdjustViewBounds(true);photoView.setMaxHeight(dp(230));photoView.setBackground(glass(false));photoView.setMinimumHeight(dp(140));add(body,photoView,10);
        add(body,button("Capture garment photo",()->{try{startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE),PHOTO);}catch(Exception e){toast("Camera unavailable");}}),8);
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
        super.onActivityResult(req,result,data);if(result!=RESULT_OK||data==null)return;
        if(req==PHOTO){if(data.getExtras()!=null){photo=(Bitmap)data.getExtras().get("data");if(photo!=null&&photoView!=null)photoView.setImageBitmap(photo);}return;}
        if((req==ITEM||req==VENDOR)&&data.getData()!=null){Uri uri=data.getData();if(status!=null)status.setText("Importing master data…");io.execute(()->importCsv(uri,req));}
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
            success=true;message="Imported "+n+" records";
        }catch(Exception e){message="Import failed; previous data retained. "+e.getMessage();}
        final boolean ok=success;final String msg=message;runOnUiThread(()->{if(isDestroyed())return;if(ok&&page.equals("Masters"))show("Masters");if(status!=null&&page.equals("Masters"))status.setText(msg);toast(msg);});
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override protected void onDestroy(){io.shutdown();super.onDestroy();}
}
