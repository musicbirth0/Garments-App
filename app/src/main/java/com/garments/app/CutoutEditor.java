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
    private final Consumer<Edit> accept;
    private final int w,h;
    private Bitmap layer;
    private final java.util.ArrayDeque<Bitmap> history=new java.util.ArrayDeque<>(),future=new java.util.ArrayDeque<>();
    private Button redo;
    private boolean compare;
    private Matrix framing=new Matrix();
    private void snapshot(){
        future.clear();
        while(history.size()>=Math.max(2,Math.min(8,20000000/(4*w*h))))history.removeFirst();
        history.addLast(layer==null?source:layer);
    }
    private void step(java.util.ArrayDeque<Bitmap> from,java.util.ArrayDeque<Bitmap> to){
        if(busy||from.isEmpty())return;
        to.addLast(layer==null?source:layer);layer=from.removeLast();refresh();
    }
    private Preview preview;
    private TextView status;
    private Button white,black,erase,restore,undo,apply,detect;
    private int background=Color.WHITE;
    private boolean busy,restoring,aligning,saving;
    private Button straighten;
    private TextView label;
    private SeekBar slider;
    private float angle;
    private Detector detector;
    private volatile boolean closed;
    private float diameter=18;

    CutoutEditor(Activity activity,Bitmap image,Executor io,Edit prior,Consumer<Edit> done){
        super(activity,android.R.style.Theme_Material_Light_NoActionBar);
        host=activity;source=prior==null?image:prior.source;worker=io;accept=done;
        if(prior!=null){layer=prior.mask;background=prior.color;angle=prior.angle;framing.set(prior.frame);}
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
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);
        lp.setMargins(dp(3),dp(3),dp(3),dp(3));
        line.addView(b,lp);
        style(b,false);
        return b;
    }
    private void style(Button b,boolean selected){
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(15));
        bg.setColor(selected?0xff80521f:0xfffffcf8);
        bg.setStroke(dp(1),selected?0xff80521f:0xffe3d8c9);
        b.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33c19a65),bg,null));
        b.setTextColor(selected?Color.WHITE:0xff453627);
        b.setSelected(selected);b.setElevation(0);b.setStateListAnimator(null);
    }
    @Override protected void onCreate(android.os.Bundle state){
        super.onCreate(state);
        LinearLayout root=new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xfffaf6ef);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(dp(9)+insets.getSystemWindowInsetLeft(),dp(4)+insets.getSystemWindowInsetTop(),
                         dp(9)+insets.getSystemWindowInsetRight(),dp(4)+insets.getSystemWindowInsetBottom());
            return insets;
        });
        boolean wide=host.getResources().getConfiguration().screenHeightDp<500;
        LinearLayout body=new LinearLayout(host);
        body.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        preview=new Preview();preview.setBackgroundColor(0xffd9d3ca);
        body.addView(preview,new LinearLayout.LayoutParams(wide?0:-1,wide?-1:0,1));
        ScrollView scroll=new ScrollView(host);
        body.addView(scroll,new LinearLayout.LayoutParams(wide?0:-1,wide?-1:-2,wide?1:0));
        LinearLayout controls=new LinearLayout(host);controls.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(controls);
        status=new TextView(host);status.setTextColor(0xff443526);status.setGravity(Gravity.CENTER);
        status.setTextSize(14);status.setMinLines(2);controls.addView(status,-1,-2);
        status.setText("Tap Auto cut to remove the background or Straighten to align.");
        LinearLayout actions=row(controls);
        detect=button(actions,"Auto cut",this::segment);
        straighten=button(actions,"Straighten",()->mode(true,false));
        LinearLayout colors=row(controls);
        white=button(colors,"White",()->{background=Color.WHITE;refresh();});
        black=button(colors,"Black",()->{background=Color.BLACK;refresh();});
        undo=button(colors,"Undo",()->step(history,future));
        redo=button(colors,"Redo",()->step(future,history));
        LinearLayout adjust=row(controls);
        button(adjust,"Frame",this::frameControls);
        button(adjust,"Centre",this::centreSubject);
        Button before=button(adjust,"Compare",()->{compare=!compare;preview.invalidate();status.setText(compare?"Original · tap Compare to return":"Edited preview");});
        LinearLayout tools=row(controls);

        erase=button(tools,"Erase",()->mode(false,false));
        restore=button(tools,"Restore",()->mode(false,true));
        button(tools,"Reset tilt",()->{angle=0;mode(true,false);});
        LinearLayout size=row(controls);
        label=new TextView(host);label.setText("Brush size");label.setTextColor(0xff443526);
        size.setGravity(Gravity.CENTER_VERTICAL);size.addView(label,dp(85),-2);
        slider=new SeekBar(host);slider.setMax(77);slider.setProgress(15);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int n,boolean user){
                if(!user||saving)return;
                if(aligning){angle=(n-300)/10f;label.setText(angle+"°");preview.invalidate();}
                else diameter=n+3;
            }
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });
        size.addView(slider,new LinearLayout.LayoutParams(0,dp(48),1));
        LinearLayout footer=row(root);
        button(footer,"Cancel",this::dismiss);
        apply=button(footer,"Apply",this::finishEdit);
        style(apply,true);
        setContentView(root);
        setOnDismissListener(d->{closed=true;if(detector!=null)detector.cancel();});
        refresh();
    }
    private void mode(boolean align,boolean restoreTool){
        if(saving)return;
        aligning=align;restoring=restoreTool;
        slider.setMax(align?600:77);
        slider.setProgress(align?300+Math.round(angle*10):(int)diameter-3);
        slider.setContentDescription(align?"Straightening angle":"Brush size");
        label.setText(align?angle+"°":"Brush size");
        if(!busy)status.setText(align?"Drag to align with the grid. The grid will not be saved.":
            restoreTool?"Brush over missing details to bring them back.":"Brush over unwanted background to remove it.");
        refresh();
    }
    private void refresh(){
        style(white,background==Color.WHITE);style(black,background==Color.BLACK);
        style(erase,!aligning&&!restoring);style(restore,!aligning&&restoring);
        style(straighten,aligning);
        compare=false;redo.setEnabled(!busy&&!future.isEmpty());redo.setAlpha(redo.isEnabled()?1f:.45f);undo.setEnabled(!busy&&!history.isEmpty());undo.setAlpha(undo.isEnabled()?1f:.45f);
        apply.setEnabled(!busy);detect.setEnabled(!busy);
        apply.setAlpha(busy?.5f:1f);detect.setText(saving?"Auto cut":busy?"Cutting…":"Auto cut");
        preview.invalidate();
    }
    private void segment(){
        if(busy)return;
        busy=true;refresh();
        status.setText("Detecting the subject… Offline edge detection is available.");
        detector=new Detector(host,source,worker,(next,message)->{
            if(closed||!isShowing())return;
            if(next!=null){snapshot();layer=next;}
            busy=false;status.setText(message);refresh();
        });
        detector.start();
    }

    // Shared by the inline shortcuts and the full editor. One detector per request.
    static final class Detector {
        private final Activity host;
        private final Bitmap source;
        private final Executor worker;
        private final int w,h;
        private final java.util.function.BiConsumer<Bitmap,String> done;
        private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
        private volatile boolean closed;
        private int run;
        Detector(Activity activity,Bitmap input,Executor io,java.util.function.BiConsumer<Bitmap,String> callback){
            host=activity;source=input;worker=io;done=callback;
            w=input.getWidth();h=input.getHeight();
        }
        void cancel(){closed=true;handler.removeCallbacksAndMessages(null);}
        private void result(int id,Bitmap next,String message){
            host.runOnUiThread(()->{
                if(id!=run||closed||host.isDestroyed())return;
                cancel();done.accept(next,message);
            });
        }
        void start(){
            int id=++run;
            Runnable fallback=()->{
                if(closed||id!=run||host.isDestroyed())return;
                int local=++run;

                worker.execute(()->{
                    Bitmap cut=null;
                    try{cut=refine(edgeMask());}catch(RuntimeException ignored){}
                    result(local,cut,cut==null?"No clear outline. Use Erase or try a contrasting backdrop.":
                        "Offline cut ready. Check edges with White and Black before applying.");
                });
            };
            handler.postDelayed(fallback,6000);
            try{
                SubjectSegmenterOptions options=new SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build();
                SubjectSegmenter client=SubjectSegmentation.getClient(options);
                try{
                    client.process(InputImage.fromBitmap(source,0)).addOnCompleteListener(task->{
                        client.close();
                        if(closed||host.isDestroyed()||run!=id)return;
                        if(!task.isSuccessful()){fallback.run();return;}
                        FloatBuffer mask=task.getResult().getForegroundConfidenceMask();
                        worker.execute(()->{
                            Bitmap cut=null;
                            try{cut=refine(mask);}catch(RuntimeException ignored){}
                            if(cut==null)handler.post(fallback);
                            else result(id,cut,"Cutout ready. Check both backgrounds and brush to correct edges.");
                        });
                    });
                }catch(RuntimeException e){client.close();throw e;}
            }catch(RuntimeException e){fallback.run();}
        }

        // Estimate the lowest accumulated colour discontinuity to any image border.
        // Multiple sweeps allow curved paths around cuffs, collars and sleeves.
        private static float pathCost(int a,int b,float prior){
            int r=Color.red(a)-Color.red(b),g=Color.green(a)-Color.green(b),v=Color.blue(a)-Color.blue(b);
            float delta=(r*r+g*g+v*v)/3f;
            float chroma=(r-v)*(r-v)+(g-v)*(g-v);
            return prior+Math.max(0,delta+chroma*.65f-10)/(delta+chroma*.65f+135f);
        }
        private FloatBuffer edgeMask(){
            int width=Math.min(w,Math.max(2,Math.round(480f*w/Math.max(w,h))));
            int height=Math.min(h,Math.max(2,Math.round(480f*h/Math.max(w,h))));
            Bitmap small=Bitmap.createScaledBitmap(source,width,height,true);
            int[] rgb=new int[width*height];
            small.getPixels(rgb,0,width,0,0,width,height);
            float[] cost=new float[rgb.length];
            // A garment can run off the frame. Only seed margins consistent with
            // the upper backdrop, then propagate into the bottom and side pixels too.
            java.util.Arrays.fill(cost,100f);
            int span=Math.max(1,width/10);
            for(int side=0;side<2;side++){
                int sr=0,sg=0,sb=0;
                for(int x=0;x<span;x++){
                    int p=rgb[side==0?x:width-1-x];
                    sr+=Color.red(p);sg+=Color.green(p);sb+=Color.blue(p);
                }
                for(int y=0;y<height;y++){
                    int index=y*width+(side==0?0:width-1),q=rgb[index];
                    int r=Color.red(q)-sr/span,g=Color.green(q)-sg/span,b=Color.blue(q)-sb/span;
                    if(y==0||(r*r+g*g+b*b<4800&&Math.abs(r-b)<25&&Math.abs(r-g)<20))
                        cost[index]=0;
                }
            }
            for(int pass=0;pass<6;pass++){
                int step=pass%2==0?1:-1;
                for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                    int i=step==1?y*width+x:rgb.length-1-y*width-x;
                    int j=i-step,k=i-step*width;
                    if(x>0)cost[i]=Math.min(cost[i],pathCost(rgb[i],rgb[j],cost[j]));
                    if(y>0)cost[i]=Math.min(cost[i],pathCost(rgb[i],rgb[k],cost[k]));
                }
            }
            float[] full=new float[w*h];
            for(int y=0;y<h;y++){
                float sy=y*(height-1f)/Math.max(1,h-1);
                int row=(int)sy*width,next=Math.min(row+width,rgb.length-width);
                float ty=sy-(int)sy;
                for(int x=0;x<w;x++){
                    float sx=x*(width-1f)/Math.max(1,w-1);
                    int left=(int)sx,right=Math.min(width-1,left+1);
                    float tx=sx-left;
                    float d=(1-ty)*((1-tx)*cost[row+left]+tx*cost[row+right])
                           +ty*((1-tx)*cost[next+left]+tx*cost[next+right]);
                    // Keep weak fabric edges opaque when several small gradients separate them from the backdrop.
                    full[y*w+x]=Math.min(1f,d/.83f);
                }
            }
            return FloatBuffer.wrap(full);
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
    }

    // Keep an unflattened mask for this sample only. Recolouring never re-segments it.
    static final class Edit {
        final Bitmap source,mask,flat;
        final int color;
        final float angle;final Matrix frame;
        Edit(Bitmap image,Bitmap cut,int background,float tilt,Matrix extra){
            frame=new Matrix(extra);
            source=image;mask=cut;color=background;angle=tilt;
            int w=image.getWidth(),h=image.getHeight();
            flat=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(flat);canvas.drawColor(color);
            Matrix m=transform(w,h,angle);m.postConcat(frame);canvas.drawBitmap(mask==null?source:mask,m,new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));
        }
    }
    // Fit the entire rotated photo into its original frame, including garment corners.
    private static Matrix transform(int w,int h,float angle){
        double r=Math.toRadians(Math.abs(angle));
        float fit=(float)Math.min(w/(w*Math.cos(r)+h*Math.sin(r)),h/(h*Math.cos(r)+w*Math.sin(r)));
        Matrix m=new Matrix();m.setRotate(angle,w*.5f,h*.5f);
        m.postScale(fit,fit,w*.5f,h*.5f);
        return m;
    }
    private void centreSubject(){
        if(busy)return;
        if(layer==null){status.setText("Run Auto cut first, then centre the garment.");return;}
        busy=true;refresh();Bitmap input=layer;float rot=angle;
        worker.execute(()->{
            int left=w,top=h,right=0,bottom=0;
            int[] line=new int[w];
            for(int y=0;y<h;y+=2){
                input.getPixels(line,0,w,0,y,w,1);
                for(int x=0;x<w;x+=2)if(Color.alpha(line[x])>160){
                    left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=Math.max(bottom,y);
                }
            }
            RectF bounds=new RectF(left,top,right,bottom);
            if(!bounds.isEmpty())transform(w,h,rot).mapRect(bounds);
            host.runOnUiThread(()->{
                if(closed||!isShowing())return;
                if(!bounds.isEmpty())framing.setRectToRect(bounds,new RectF(.04f*w,.04f*h,.96f*w,.96f*h),Matrix.ScaleToFit.CENTER);
                status.setText(bounds.isEmpty()?"No subject found":"Centred with a small border");
                busy=false;refresh();
            });
        });
    }
    private void frameControls(){
        if(busy)return;
        compare=false;preview.zoom=1;preview.dx=preview.dy=0;preview.invalidate();
        Matrix saved=new Matrix(framing);
        LinearLayout sheet=new LinearLayout(host);sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18),dp(8),dp(18),dp(8));
        SeekBar crop=new SeekBar(host),perspective=new SeekBar(host);
        crop.setMax(90);perspective.setMax(60);perspective.setProgress(30);
        TextView first=new TextView(host),second=new TextView(host);
        first.setText("Crop · zoom in");second.setText("Perspective · top / bottom");
        sheet.addView(first);sheet.addView(crop);sheet.addView(second);sheet.addView(perspective);
        SeekBar.OnSeekBarChangeListener adjust=new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int n,boolean user){
                float inset=(perspective.getProgress()-30)*w/200f;
                Matrix m=new Matrix();
                m.setPolyToPoly(new float[]{0,0,w,0,w,h,0,h},0,new float[]{inset,0,w-inset,0,w+inset,h,-inset,h},0,4);
                float scale=1+crop.getProgress()/100f;
                framing.set(saved);framing.postConcat(m);framing.postScale(scale,scale,w/2f,h/2f);preview.invalidate();
            }
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        };
        crop.setOnSeekBarChangeListener(adjust);perspective.setOnSeekBarChangeListener(adjust);
        AlertDialog dialog=new AlertDialog.Builder(host,android.R.style.Theme_Material_Light_Dialog_Alert).setView(sheet)
            .setPositiveButton("Done",null).setNegativeButton("Cancel",(d,i)->{framing.set(saved);refresh();})
            .setNeutralButton("Reset",(d,i)->{framing.reset();refresh();})
            .setOnCancelListener(d->{framing.set(saved);refresh();}).create();
        dialog.show();dialog.getWindow().setGravity(Gravity.BOTTOM);dialog.getWindow().setDimAmount(.08f);
    }
    private void finishEdit(){
        if(busy)return;
        if(layer==null&&angle==0&&framing.isIdentity()){
            status.setText("Nothing changed yet. Tap Auto cut, use Erase or adjust Straighten.");
            return;
        }
        saving=busy=true;refresh();status.setText("Preparing photo…");
        int color=background;
        float tilt=angle;Bitmap cut=layer;
        white.setEnabled(false);black.setEnabled(false);slider.setEnabled(false);
        worker.execute(()->{
            Edit edit=new Edit(source,cut,color,tilt,framing);
            host.runOnUiThread(()->{if(!closed&&isShowing()&&!host.isDestroyed()){
                accept.accept(edit);dismiss();
                Toast.makeText(host,"Photo applied",Toast.LENGTH_SHORT).show();
            }});
        });
    }
    private final class Preview extends View {
        final RectF area=new RectF();
        final Paint draw=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG),brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Matrix inverse=new Matrix();
        final float[] point=new float[2];
        float lastX,lastY,scale;
        Canvas target;
        float zoom=1,dx=0,dy=0,lastSpan,midX,midY;
        boolean pinching;
        Preview(){super(host);setContentDescription("Photo cutout preview. Drag to edit the mask.");}
        @Override protected void onDraw(Canvas c){
            float fit=zoom*Math.min(getWidth()/(float)w,getHeight()/(float)h);
            float l=dx+(getWidth()-w*fit)/2,t=dy+(getHeight()-h*fit)/2;
            area.set(l,t,l+w*fit,t+h*fit);
            draw.setColor(background);c.drawRect(area,draw);
            Matrix m=compare?new Matrix():transform(w,h,angle);if(!compare)m.postConcat(framing);m.postScale(fit,fit);m.postTranslate(l,t);
            m.invert(inverse);scale=m.mapRadius(1);
            c.save();c.clipRect(area);c.drawBitmap(compare||layer==null?source:layer,m,draw);c.restore();
            if(aligning&&!compare){
                for(int pass=0;pass<2;pass++){
                    draw.setStrokeWidth(pass==0?3:1);draw.setColor(pass==0?0x66000000:0xccffffff);
                    for(int i=1;i<6;i++){
                        float x=l+area.width()*i/6,y=t+area.height()*i/6;
                        c.drawLine(x,t,x,area.bottom,draw);c.drawLine(l,y,area.right,y,draw);
                    }
                }
            }
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(busy||scale<=0)return false;
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN)pinching=false;
            if(e.getPointerCount()>=2){
                float cx=(e.getX(0)+e.getX(1))/2,cy=(e.getY(0)+e.getY(1))/2;
                float span=(float)Math.hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0));
                if(!pinching){
                    if(target!=null&&!history.isEmpty()){layer=history.removeLast();target=null;refresh();}
                    pinching=true;
                }else if(lastSpan>0){
                    float next=Math.max(1,Math.min(6,zoom*span/lastSpan));
                    dx=cx-getWidth()/2f+(dx+getWidth()/2f-midX)*next/zoom;
                    dy=cy-getHeight()/2f+(dy+getHeight()/2f-midY)*next/zoom;
                    float bx=getWidth()*(next-1)/2,by=getHeight()*(next-1)/2;
                    dx=Math.max(-bx,Math.min(bx,dx));dy=Math.max(-by,Math.min(by,dy));zoom=next;
                }
                lastSpan=span;midX=cx;midY=cy;invalidate();return true;
            }
            if(pinching||aligning||compare)return true;
            point[0]=e.getX();point[1]=e.getY();inverse.mapPoints(point);
            float x=point[0],y=point[1];
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    if(x<0||y<0||x>=w||y>=h)return false;
                    snapshot();
                    layer=history.peekLast().copy(Bitmap.Config.ARGB_8888,true);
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
