package com.garments.app;

import android.app.job.*;
import android.content.*;
import android.database.sqlite.SQLiteDatabase;
import android.os.*;
import java.time.*;
import java.util.concurrent.*;

public final class MasterJob extends JobService {
    private static final int FIRST=4101, SECOND=4102;
    private static final ExecutorService executor=Executors.newSingleThreadExecutor();
    public static final class Upgraded extends BroadcastReceiver {
        @Override public void onReceive(Context context,Intent intent){ensure(context);}
    }
    private Future<?> running;
    private JobParameters active;

    static boolean due(SharedPreferences prefs,int kind){
        long checked=prefs.getLong("last_ms"+kind,0);
        ZonedDateTime now=ZonedDateTime.now();
        return checked>now.toInstant().toEpochMilli() ||
            checked<now.toLocalDate().atStartOfDay(now.getZone()).toInstant().toEpochMilli();
    }
    private static boolean schedule(Context context,int id,boolean immediate){
        ZonedDateTime now=ZonedDateTime.now();
        long delay=Duration.between(now,now.toLocalDate().plusDays(1).atStartOfDay(now.getZone())).toMillis();
        JobInfo job=new JobInfo.Builder(id,new ComponentName(context,MasterJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(immediate?0:Math.max(1,delay))
            .setPersisted(true)
            .setBackoffCriteria(15*60_000L,JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .build();
        return context.getSystemService(JobScheduler.class).schedule(job)==JobScheduler.RESULT_SUCCESS;
    }
    static void ensure(Context context){
        SharedPreferences prefs=context.getSharedPreferences("master_sources",MODE_PRIVATE);
        boolean remote=!prefs.getString("api_url","").isEmpty();
        boolean item=remote||prefs.contains("uri101"),vendor=remote||prefs.contains("uri102");
        if(!item&&!vendor)return;
        JobScheduler scheduler=context.getSystemService(JobScheduler.class);
        if(scheduler.getPendingJob(FIRST)!=null||scheduler.getPendingJob(SECOND)!=null)return;
        schedule(context,FIRST,(item&&due(prefs,101))||(vendor&&due(prefs,102)));
    }
    @Override public boolean onStartJob(JobParameters params){
        active=params;
        running=executor.submit(()->{
            boolean success=false;
            try(SQLiteDatabase db=openOrCreateDatabase("cloth_fit_v1.db",MODE_PRIVATE|MODE_ENABLE_WRITE_AHEAD_LOGGING,null)){
                success=new MainActivity.MasterSync(getApplicationContext(),db).run(false);
            }catch(Exception ex){android.util.Log.w("MasterJob","Master refresh deferred");}
            boolean retry=!success;
            new Handler(Looper.getMainLooper()).post(()->{
                if(active!=params)return;
                active=null;
                // A separate ID preserves the next midnight even if the process exits here.
                boolean failed=retry||!schedule(this,params.getJobId()==FIRST?SECOND:FIRST,false);
                jobFinished(params,failed);
            });
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        if(active==params){active=null;running.cancel(true);}
        return true;
    }
}
