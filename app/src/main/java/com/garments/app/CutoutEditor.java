package com.garments.app;

import android.app.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.subject.*;
import java.nio.FloatBuffer;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** A temporary working layer. Only Apply writes a flattened sample. */
final class CutoutEditor extends Dialog {
    private final Activity host;
    private final Bitmap source;
    private final Executor worker;
    private final Consumer<Bitmap> accept;
    private final int w,h;
    private Bitmap layer,previous;
    private Preview preview;
    private TextView status;
    private Button white,black,erase,restore,undo,apply,detect;
    private int background=Color.WHITE;
    private boolean busy,restoring;
    private volatile boolean closed;
    private float diameter=18;

    CutoutEditor(Activity activity,Bitmap image,Executor io,Consumer<Bitmap> done){
        super(activity,android.R.style.Theme_Material_Light_NoActionBar);
        host=activity;source=image;worker=io;accept=done;
        w=image.getWidth();h=image.getHeight();
    }
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private LinearLayout row(LinearLayout root){
        LinearLayout line=new LinearLayout(host);
        root.addView(line,-1,-2);
        return line;
    }
    private Button button(LinearLayout line,String text,Runnable action){
        Button b=new Button(host);
        b.setText(text);b.setAllCaps(false);b.setTextSize(14);b.setPadding(0,0,0,0);
        b.setOnClickListener(v->action.run());
        line.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));
        return b;
    }
    @Override protected void onCreate(android.os.Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(12),dp(8),dp(12),dp(8));
        root.setBackgroundColor(0xfffaf6ef);
        LinearLayout top=row(root);
        button(top,"Cancel",this::dismiss);
        detect=button(top,"Auto cut",this::segment);
        apply=button(top,"Apply",this::finishEdit);
        status=new TextView(host);status.setTextColor(0xff443526);status.setGravity(Gravity.CENTER);
        status.setTextSize(14);status.setMinLines(2);root.addView(status,-1,-2);
        preview=new Preview();preview.setBackgroundColor(0xffbeb8b1);
        root.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout colors=row(root);
        white=button(colors,"White",()->{background=Color.WHITE;refresh();});
        black=button(colors,"Black",()->{background=Color.BLACK;refresh();});
        LinearLayout tools=row(root);
        erase=button(tools,"Erase",()->{restoring=false;refresh();});
        restore=button(tools,"Restore",()->{restoring=true;refresh();});
        undo=button(tools,"Undo",()->{layer=previous;previous=null;refresh();});
        LinearLayout size=row(root);
        TextView label=new TextView(host);label.setText("Brush size");label.setTextColor(0xff443526);
        size.setGravity(Gravity.CENTER_VERTICAL);size.addView(label);
        SeekBar brush=new SeekBar(host);brush.setMax(77);brush.setProgress(15);
        brush.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int n,boolean user){diameter=n+3;}
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });
        size.addView(brush,new LinearLayout.LayoutParams(0,dp(46),1));
        setContentView(root);
        setOnDismissListener(d->closed=true);
        segment();
    }
    private void refresh(){
        white.setEnabled(background!=Color.WHITE);black.setEnabled(background!=Color.BLACK);
        erase.setEnabled(!busy&&restoring);restore.setEnabled(!busy&&!restoring);
        undo.setEnabled(!busy&&previous!=null);
        apply.setEnabled(!busy&&layer!=null);detect.setEnabled(!busy);
        preview.invalidate();
    }
    private void result(Bitmap next,String message){
        host.runOnUiThread(()->{
            if(closed||host.isDestroyed()||!isShowing())return;
            if(next!=null){previous=layer;layer=next;}
            busy=false;status.setText(message);refresh();
        });
    }
    private void segment(){
        busy=true;refresh();
        status.setText("Finding the subject… First use may need a model download.");
        final String unavailable="Auto cut unavailable. Check Play services and internet, retry Auto cut or use Erase.";
        try{
            SubjectSegmenterOptions options=new SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build();
            SubjectSegmenter client=SubjectSegmentation.getClient(options);
            try{
                client.process(InputImage.fromBitmap(source,0)).addOnCompleteListener(task->{
                    client.close();
                    if(closed||host.isDestroyed())return;
                    if(!task.isSuccessful()){result(null,unavailable);return;}
                    FloatBuffer mask=task.getResult().getForegroundConfidenceMask();
                    worker.execute(()->{
                        try{
                            Bitmap cut=refine(mask);
                            result(cut,cut==null?"No clear subject. Try a contrasting backdrop or use Erase.":"Check both backgrounds. Brush to erase or restore details.");
                        }catch(RuntimeException e){result(null,unavailable);}
                    });
                });
            }catch(RuntimeException e){client.close();throw e;}
        }catch(RuntimeException e){host.getWindow().getDecorView().post(()->result(null,unavailable));}
    }

    // Joint bilateral refinement uses the actual photo edges near uncertain mask boundaries.
    private Bitmap refine(FloatBuffer mask){
        int count=w*h;
        if(mask==null||mask.limit()<count)return null;
        int[] pixels=new int[count];
        source.getPixels(pixels,0,w,0,0,w,h);
        int inside=0,outside=0;
        for(int y=0;y<h;y++){
            if(closed)return null;
            for(int x=0;x<w;x++){
                int i=y*w+x,p=pixels[i];
                float value=mask.get(i);
                if(value>0.04f&&value<0.96f){
                    float sum=0,weights=0;
                    for(int dy=-4;dy<=4;dy+=2)for(int dx=-4;dx<=4;dx+=2){
                        if(x+dx<0||x+dx>=w||y+dy<0||y+dy>=h)continue;
                        int j=i+dy*w+dx,q=pixels[j];
                        int r=Color.red(p)-Color.red(q),g=Color.green(p)-Color.green(q),b=Color.blue(p)-Color.blue(q);
                        float contrast=(r*r+g*g+b*b)/1350f;
                        float weight=1f/((1+contrast*contrast)*(1+(dx*dx+dy*dy)/18f));
                        weights+=weight;sum+=weight*mask.get(j);
                    }
                    value=sum/weights;
                }
                float t=Math.max(0f,Math.min(1f,(value-.32f)/.40f));
                int a=Math.round(Color.alpha(p)*t*t*(3-2*t));
                if(a>220)inside++;
                if(a<25)outside++;
                pixels[i]=(p&0xffffff)|(a<<24);
            }
        }
        if(inside<count/200||outside<count/500)return null;
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        out.setPixels(pixels,0,w,0,0,w,h);
        return out;
    }
    private void finishEdit(){
        busy=true;refresh();status.setText("Preparing photo…");
        int color=background;
        white.setEnabled(false);black.setEnabled(false);
        worker.execute(()->{
            Bitmap flat=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(flat);canvas.drawColor(color);canvas.drawBitmap(layer,0,0,null);
            host.runOnUiThread(()->{if(!closed&&isShowing()&&!host.isDestroyed()){accept.accept(flat);dismiss();}});
        });
    }
    private final class Preview extends View {
        final RectF area=new RectF();
        final Paint draw=new Paint(Paint.FILTER_BITMAP_FLAG),brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        float lastX,lastY,scale;
        Canvas target;
        Preview(){super(host);setContentDescription("Photo cutout preview. Drag to edit the mask.");}
        @Override protected void onDraw(Canvas c){
            scale=Math.min(getWidth()/(float)w,getHeight()/(float)h);
            float l=(getWidth()-w*scale)/2,t=(getHeight()-h*scale)/2;
            area.set(l,t,l+w*scale,t+h*scale);
            draw.setColor(background);c.drawRect(area,draw);
            c.drawBitmap(layer==null?source:layer,null,area,draw);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(busy||scale<=0)return false;
            float x=(e.getX()-area.left)/scale,y=(e.getY()-area.top)/scale;
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    if(!area.contains(e.getX(),e.getY()))return false;
                    previous=layer==null?source:layer;
                    layer=previous.copy(Bitmap.Config.ARGB_8888,true);
                    layer.setHasAlpha(true);
                    target=new Canvas(layer);
                    brush.setStrokeWidth(diameter*host.getResources().getDisplayMetrics().density/scale);
                    brush.setStrokeCap(Paint.Cap.ROUND);
                    brush.setShader(restoring?new BitmapShader(source,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP):null);
                    brush.setXfermode(new PorterDuffXfermode(restoring?PorterDuff.Mode.SRC:PorterDuff.Mode.CLEAR));
                    target.drawPoint(x,y,brush);lastX=x;lastY=y;refresh();break;
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    if(target==null)return false;
                    target.drawLine(lastX,lastY,x,y,brush);
                    lastX=x;lastY=y;invalidate();
                    if(e.getActionMasked()==MotionEvent.ACTION_UP)target=null;
                    break;
                case MotionEvent.ACTION_CANCEL: target=null;break;
            }
            return true;
        }
    }
}
