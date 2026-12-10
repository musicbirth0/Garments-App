package com.garments.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.core.content.FileProvider;
import org.json.*;
import java.io.File;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public class MainActivity extends Activity {
    private final int INK=0xff17382f, GREEN=0xff176b59, BG=0xfff3f6f3, MUTED=0xff54685e;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private JSONArray items=new JSONArray();
    private LinearLayout list;
    private TextView summary, updateStatus;
    private Button updateButton;
    private EditText search;
    private Updates.Release available;
    private File pendingApk;
    private boolean busy=false;
    private final NumberFormat rupees=NumberFormat.getCurrencyInstance(new Locale("en","IN"));

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("inventory_v1", MODE_PRIVATE);
        try { items=new JSONArray(prefs.getString("items","[]")); }
        catch(JSONException e) { new AlertDialog.Builder(this).setTitle("Inventory data could not be read").setMessage("Your stored data has not been overwritten.").setPositiveButton("Close",(d,w)->finish()).show(); return; }
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(20),dp(16),dp(20),dp(24));
        scroll.addView(root); setContentView(scroll);
        root.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets bar;
            if(android.os.Build.VERSION.SDK_INT>=30){bar=insets.getInsets(android.view.WindowInsets.Type.systemBars());v.setPadding(dp(20)+bar.left,dp(16)+bar.top,dp(20)+bar.right,dp(24)+bar.bottom);}
            return insets;
        });
        TextView eyebrow=label("INVENTORY  /  Cloth 'O' Fit",12,MUTED); root.addView(eyebrow);
        TextView title=label("Your stock, organized.",29,INK); title.setTypeface(null,Typeface.BOLD); root.addView(title);
        summary=label("",17,INK); summary.setPadding(dp(16),dp(18),dp(16),dp(18)); summary.setBackground(bg(0xffdcece4,14)); add(root,summary,14);
        Button addButton=button("+  Add garment",true); add(root,addButton,12); addButton.setOnClickListener(v->editItem(-1));
        search=new EditText(this); search.setSingleLine(true); search.setTextSize(16); search.setHint("Search name, SKU or size"); search.setPadding(dp(12),dp(8),dp(12),dp(8)); search.setBackground(bg(Color.WHITE,12)); add(root,search,12);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int b,int c){render();} public void afterTextChanged(Editable e){}});
        list=new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); add(root,list,12);
        LinearLayout update=new LinearLayout(this); update.setOrientation(LinearLayout.VERTICAL); update.setPadding(dp(16),dp(14),dp(16),dp(14)); update.setBackground(bg(Color.WHITE,14)); add(root,update,18);
        TextView uTitle=label("App updates",18,INK); uTitle.setTypeface(null,Typeface.BOLD); update.addView(uTitle);
        updateStatus=label("Version "+Updates.currentName(this)+" • Ready to check",14,MUTED); add(update,updateStatus,6);
        updateButton=button("Check for updates",false); add(update,updateButton,6);
        updateButton.setOnClickListener(v->{if(pendingApk!=null)install();else if(available!=null)download();else check(true);});
        render(); check(false);
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
    private Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(primary?Color.WHITE:GREEN);b.setBackground(bg(primary?GREEN:0xffe6f1eb,10));b.setMinHeight(dp(48));b.setPadding(dp(12),dp(6),dp(12),dp(6));return b;}
    private void add(LinearLayout parent,View child,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);parent.addView(child,p);}
    private void render(){
        list.removeAllViews(); long units=0;BigDecimal value=BigDecimal.ZERO;int matches=0;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        for(int i=0;i<items.length();i++){
            JSONObject a=items.optJSONObject(i);if(a==null)continue;
            int stock=a.optInt("stock");BigDecimal price=new BigDecimal(a.optString("price","0"));units+=stock;value=value.add(price.multiply(BigDecimal.valueOf(stock)));
            String name=a.optString("name"),sku=a.optString("sku"),size=a.optString("size");
            if(!(name+" "+sku+" "+size).toLowerCase(Locale.ROOT).contains(q))continue;
            matches++; final int index=i;
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setPadding(dp(14),dp(14),dp(14),dp(14));row.setBackground(bg(Color.WHITE,12));
            TextView heading=label(name,18,INK);heading.setTypeface(null,Typeface.BOLD);row.addView(heading);
            add(row,label("SKU: "+sku+"   •   Size: "+size,14,MUTED),5);
            add(row,label(stock+" in stock   •   "+rupees.format(price)+" / item",15,GREEN),5);
            Button edit=button("Edit / delete",false);add(row,edit,8);edit.setOnClickListener(v->editItem(index));add(list,row,8);
        }
        summary.setText(items.length()+" styles  •  "+units+" units\nStock value: "+rupees.format(value));
        if(matches==0){TextView empty=label(items.length()==0?"No garments yet. Add your first item to start tracking stock.":"No matching garments.",16,MUTED);empty.setPadding(dp(10),dp(20),dp(10),dp(20));add(list,empty,4);}
    }
    private EditText field(LinearLayout p,String hint,String value,int type){EditText e=new EditText(this);e.setHint(hint);e.setSingleLine(true);e.setInputType(type);e.setText(value);p.addView(e);return e;}
    private void editItem(int index){
        JSONObject old=index>=0?items.optJSONObject(index):new JSONObject(); if(old==null)return;
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(22),dp(8),dp(22),dp(8));
        EditText name=field(form,"Garment name",old.optString("name"),1),sku=field(form,"SKU / product code",old.optString("sku"),1),size=field(form,"Size",old.optString("size"),1),stock=field(form,"Quantity",old.optString("stock"),2),price=field(form,"Unit price (INR)",old.optString("price"),8194);
        ScrollView sc=new ScrollView(this);sc.addView(form);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(index<0?"Add garment":"Edit garment").setView(sc).setNegativeButton("Cancel",null).setPositiveButton("Save",null);
        if(index>=0)b.setNeutralButton("Delete",(d,w)->new AlertDialog.Builder(this).setTitle("Delete this garment?").setMessage(old.optString("name")).setNegativeButton("Cancel",null).setPositiveButton("Delete",(dd,ww)->{items.remove(index);save();}).show());
        AlertDialog dialog=b.create();dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{
            try{
                String n=name.getText().toString().trim(),s=sku.getText().toString().trim(),z=size.getText().toString().trim();
                if(n.isEmpty()||s.isEmpty()||z.isEmpty())throw new IllegalArgumentException("Name, SKU and size are required.");
                int qty=Integer.parseInt(stock.getText().toString().trim());BigDecimal p=new BigDecimal(price.getText().toString().trim());
                if(qty<0||qty>100000000||p.signum()<0||p.scale()>2||p.compareTo(new BigDecimal("100000000"))>0)throw new IllegalArgumentException("Enter a valid non-negative quantity and price (up to 2 decimal places).");
                for(int i=0;i<items.length();i++){JSONObject a=items.optJSONObject(i);if(i!=index&&a!=null&&s.equalsIgnoreCase(a.optString("sku"))&&z.equalsIgnoreCase(a.optString("size")))throw new IllegalArgumentException("This SKU and size already exist.");}
                JSONObject item=new JSONObject().put("id",old.optString("id",UUID.randomUUID().toString())).put("name",n).put("sku",s).put("size",z).put("stock",qty).put("price",p.toPlainString());
                if(index<0)items.put(item);else items.put(index,item);save();dialog.dismiss();
            }catch(Exception e){Toast.makeText(this,e instanceof NumberFormatException?"Enter valid quantity and price.":e.getMessage(),Toast.LENGTH_LONG).show();}
        }));dialog.show();
    }
    private void save(){if(!prefs.edit().putString("items",items.toString()).commit())Toast.makeText(this,"Could not save inventory",Toast.LENGTH_LONG).show();render();}
    private void status(String s,boolean enable){updateStatus.setText(s);updateButton.setEnabled(enable);}
    private void check(boolean manual){
        if(busy)return;busy=true;status("Checking GitHub for updates…",false);
        worker.execute(()->{try{Updates.Release r=Updates.check(this);runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;available=r;updateButton.setText(r==null?"Check for updates":"Download version "+r.name);status(r==null?"Version "+Updates.currentName(this)+" • No newer release":"Version "+r.name+" is available",true);if(r!=null)new AlertDialog.Builder(this).setTitle("Update available: "+r.name).setMessage(r.notes.isEmpty()?"A newer version is ready.":r.notes).setNegativeButton("Later",null).setPositiveButton("Download",(d,w)->download()).show();});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;status("Update check unavailable. Try again later.",true);});}});
    }
    private void download(){if(busy||available==null)return;busy=true;Updates.Release r=available;status("Downloading and verifying update…",false);
        worker.execute(()->{try{File f=Updates.download(this,r,percent->runOnUiThread(()->{if(!isDestroyed())updateStatus.setText("Downloading update: "+percent+"%");}));runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;pendingApk=f;updateButton.setText("Install verified update");status("Update verified. Android will ask for approval.",true);install();});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;status("Update rejected or download failed: "+e.getMessage(),true);});}});
    }
    private void install(){if(pendingApk==null)return;if(!getPackageManager().canRequestPackageInstalls()){
        new AlertDialog.Builder(this).setTitle("Installation permission required").setMessage("Android has not authorized this app to request APK installation. Only continue if you trust this official update. If your device administrator restricts installations, leave the setting unchanged.").setNegativeButton("Cancel",null).setPositiveButton("Android settings",(d,w)->{try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){Toast.makeText(this,"Installation settings unavailable",Toast.LENGTH_LONG).show();}}).show();return;}
        try{Uri uri=FileProvider.getUriForFile(this,getPackageName()+".updates",pendingApk);Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(uri,"application/vnd.android.package-archive");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(Exception e){Toast.makeText(this,"Android installer unavailable",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
