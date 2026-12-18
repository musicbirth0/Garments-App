package com.garments.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.ResultPoint;
import com.journeyapps.barcodescanner.*;
import java.util.Collections;
import java.util.List;

/** Dedicated setup scanner. Gallery access is independent of camera permission. */
public final class SetupQrActivity extends Activity {
    private DecoratedBarcodeView camera;
    private TextView hint,torch;
    private boolean lit,active,resumed;
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView label(String text,int size,int color){
        TextView v=new TextView(this);
        v.setGravity(Gravity.CENTER);v.setText(text);v.setTextColor(color);v.setTextSize(size);
        return v;
    }
    private TextView button(String text,boolean primary,View.OnClickListener action){
        TextView v=label(text,15,primary?0xff302316:0xfffff7ea);
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(15));bg.setColor(primary?0xffffd896:0xff393535);
        v.setBackground(bg);v.setMinHeight(dp(50));v.setFocusable(true);v.setOnClickListener(action);
        return v;
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);root.setFitsSystemWindows(true);
        root.setBackgroundColor(0xff211e1d);
        TextView title=label("Scan setup QR",21,0xffffd896);
        title.setPadding(0,dp(18),0,dp(10));root.addView(title);
        hint=label("Centre the private setup QR in the frame",14,Color.WHITE);
        hint.setPadding(dp(12),0,dp(12),dp(14));root.addView(hint);
        camera=new DecoratedBarcodeView(this);camera.setStatusText("");
        camera.getBarcodeView().setDecoderFactory(new DefaultDecoderFactory(Collections.singletonList(BarcodeFormat.QR_CODE)));
        root.addView(camera,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.VERTICAL);
        actions.setPadding(dp(16),dp(14),dp(16),dp(20));
        actions.addView(button("Import from gallery",true,v->{active=false;setResult(RESULT_FIRST_USER);finish();}));
        LinearLayout row=new LinearLayout(this);row.setPadding(0,dp(10),0,0);
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1);left.setMarginEnd(dp(8));
        row.addView(button("Cancel",false,v->finish()),left);
        torch=button("Flashlight off",false,v->{
            lit=!lit;if(lit)camera.setTorchOn();else camera.setTorchOff();
            torch.setText(lit?"Flashlight on":"Flashlight off");
        });
        row.addView(torch,new LinearLayout.LayoutParams(0,-2,1));actions.addView(row);root.addView(actions);
        setContentView(root);
        camera.getBarcodeView().addStateListener(new CameraPreview.StateListener(){
            public void previewSized(){} public void previewStarted(){} public void previewStopped(){} public void cameraClosed(){}
            public void cameraError(Exception e){unavailable();}
        });
        camera.decodeSingle(new BarcodeCallback(){
            @Override public void barcodeResult(BarcodeResult result){
                if(!active||isFinishing()||result.getBarcodeFormat()!=BarcodeFormat.QR_CODE)return;
                setResult(RESULT_OK,new Intent().putExtra("SCAN_RESULT_FORMAT","QR_CODE").putExtra("SCAN_RESULT",result.getText()));
                finish();
            }
            @Override public void possibleResultPoints(List<ResultPoint> points){}
        });
        if(!allowed()&&saved==null)requestPermissions(new String[]{android.Manifest.permission.CAMERA},1);
    }
    private boolean allowed(){return checkSelfPermission(android.Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;}
    private void unavailable(){
        active=false;torch.setEnabled(false);torch.setAlpha(.45f);
        hint.setText("Camera unavailable. Import a saved setup QR below.");
    }
    private void startCamera(){
        if(active||isFinishing())return;
        if(!allowed()){unavailable();return;}
        hint.setText("Centre the private setup QR in the frame");
        boolean flash=getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH);
        torch.setEnabled(flash);torch.setAlpha(flash?1f:.45f);
        try{active=true;camera.resume();}catch(RuntimeException e){unavailable();}
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] grants){
        super.onRequestPermissionsResult(code,names,grants);
        if(code==1&&resumed)startCamera();
    }
    @Override protected void onResume(){super.onResume();resumed=true;startCamera();}
    @Override protected void onPause(){resumed=false;active=false;camera.pause();super.onPause();}
}
