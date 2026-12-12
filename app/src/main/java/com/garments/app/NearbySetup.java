package com.garments.app;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import androidx.core.content.ContextCompat;
import com.google.android.gms.nearby.Nearby;
import com.google.android.gms.nearby.connection.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class NearbySetup {
    private static final String SERVICE="com.garments.app.setup.v1";
    static final int PERMISSION_REQUEST=205;
    private final MainActivity activity;
    private final ConnectionsClient client;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private AlertDialog screen,verify;
    private boolean active,sending,accepted,connected,delivered;
    private String endpoint,setup;
    private long generation;
    private final Runnable timeout=()->{if(active)finish("Nearby setup timed out. Try again or use QR.");};
    NearbySetup(MainActivity a){activity=a;client=Nearby.getConnectionsClient(a);}
    private String[] needed(){
        List<String> permissions=new ArrayList<>();
        if(Build.VERSION.SDK_INT>=31){
            permissions.add(Manifest.permission.BLUETOOTH_SCAN);
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT);
            permissions.add(Manifest.permission.BLUETOOTH_ADVERTISE);
        }
        if(Build.VERSION.SDK_INT>=33)permissions.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        if(Build.VERSION.SDK_INT<=32)permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        return permissions.stream().filter(p->ContextCompat.checkSelfPermission(activity,p)!=PackageManager.PERMISSION_GRANTED).toArray(String[]::new);
    }
    void open(){
        stop();
        String[] missing=needed();
        if(missing.length>0){activity.requestPermissions(missing,PERMISSION_REQUEST);return;}
        AlertDialog chooser=new AlertDialog.Builder(activity).setTitle("Tap to Share").setMessage("Open Tap to Share on both phones and keep them close. Choose Send on the configured phone and Receive on the new phone. Compare the verification code on both screens.").setNegativeButton("Cancel",null).setNeutralButton("Receive setup",(d,w)->start(false)).setPositiveButton("Send setup",(d,w)->start(true)).create();
        chooser.show();
    }
    void permissionResult(){if(needed().length==0)open();else toast("Nearby permission denied. Use setup QR instead.");}
    private void start(boolean sender){
        stop();sending=sender;
        if(sender){
            try{setup=activity.privateSetupPayload();}catch(Exception e){toast("Configure the backend before sharing.");return;}
        }
        active=true;final long token=++generation;
        screen=new AlertDialog.Builder(activity).setTitle(sender?"Send setup":"Receive setup").setMessage(sender?"Ready to share. Keep both phones close. Select Receive on the new phone.":"Searching for a configured phone nearby…").setNegativeButton("Cancel",(d,w)->stop()).create();
        screen.setOnCancelListener(d->stop());
        screen.show();handler.postDelayed(timeout,90000);
        String name=sender?"Cloth O Fit · Sender":"Cloth O Fit · Receiver";
        ConnectionLifecycleCallback lifecycle=new ConnectionLifecycleCallback(){
            @Override public void onConnectionInitiated(String id,ConnectionInfo info){
                if(!current(token)||endpoint!=null&&!endpoint.equals(id)){client.rejectConnection(id);return;}
                endpoint=id;
                client.stopAdvertising();client.stopDiscovery();
                if(screen!=null)screen.setMessage("Phone found. Verify the same code on both phones.");
                String digits=info.getAuthenticationDigits();
                verify=new AlertDialog.Builder(activity).setTitle("Verify nearby device").setMessage("Compare this code on both phones:\n\n"+digits+"\n\n"+(sending?"Share private connection settings only with authorized staff.":"Accept only the intended sender.")).setNegativeButton("Reject",(d,w)->{client.rejectConnection(id);finish("Transfer cancelled.");}).setPositiveButton("Codes match",(d,w)->{
                    if(!current(token))return;
                    accepted=true;
                    client.acceptConnection(id,payloadCallback(token)).addOnFailureListener(e->{if(current(token))finish("Could not accept the nearby connection.");});
                }).create();
                verify.setOnCancelListener(d->{client.rejectConnection(id);finish("Transfer cancelled.");});
                verify.show();
            }
            @Override public void onConnectionResult(String id,ConnectionResolution resolution){
                if(!current(token)||!id.equals(endpoint))return;
                if(!resolution.getStatus().isSuccess()){finish("Connection not accepted. Try again.");return;}
                connected=true;
                if(screen!=null)screen.setMessage(sending?"Transferring setup securely…":"Receiving setup…");
                if(sending&&accepted){
                    client.sendPayload(id,Payload.fromBytes(setup.getBytes(StandardCharsets.UTF_8))).addOnFailureListener(e->{if(current(token))finish("Setup transfer failed.");});
                }
            }
            @Override public void onDisconnected(String id){if(current(token)&&id.equals(endpoint)&&!delivered)finish("Phone disconnected. Try again.");}
        };
        if(sender){
            client.startAdvertising(name,SERVICE,lifecycle,new AdvertisingOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()).addOnFailureListener(e->{if(current(token))finish("Nearby sharing unavailable. Turn on Bluetooth and Wi-Fi, or use QR.");});
        }else{
            client.startDiscovery(SERVICE,new EndpointDiscoveryCallback(){
                @Override public void onEndpointFound(String id,DiscoveredEndpointInfo info){
                    if(!current(token)||endpoint!=null)return;
                    endpoint=id;client.stopDiscovery();
                    if(screen!=null)screen.setMessage("Connecting to nearby sender…");
                    client.requestConnection(name,id,lifecycle).addOnFailureListener(e->{if(current(token))finish("Could not connect. Try again.");});
                }
                @Override public void onEndpointLost(String id){}
            },new DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()).addOnFailureListener(e->{if(current(token))finish("Nearby discovery unavailable. Turn on Bluetooth and Wi-Fi, or use QR.");});
        }
    }
    private PayloadCallback payloadCallback(long token){
        return new PayloadCallback(){
            @Override public void onPayloadReceived(String id,Payload payload){
                if(!current(token)||!accepted||!connected||!id.equals(endpoint)||payload.getType()!=Payload.Type.BYTES)return;
                byte[] bytes=payload.asBytes();
                if(bytes==null)return;
                if(sending){
                    if("received".equals(new String(bytes,StandardCharsets.UTF_8))){delivered=true;finish("Setup delivered to the receiving phone.");}
                    return;
                }
                if(delivered||bytes.length==0||bytes.length>4096){if(!delivered)finish("Invalid setup received.");return;}
                String raw=new String(bytes,StandardCharsets.UTF_8);
                if(!activity.isValidSetup(raw)){finish("Invalid setup received.");return;}
                delivered=true;
                // Delivery acknowledgement is separate from the receiver's final activation approval.
                client.sendPayload(id,Payload.fromBytes("received".getBytes(StandardCharsets.UTF_8)));
                handler.postDelayed(()->{if(current(token)){stop();activity.confirmSetup(raw);}},350);
            }
            @Override public void onPayloadTransferUpdate(String id,PayloadTransferUpdate update){
                if(current(token)&&id.equals(endpoint)&&update.getStatus()==PayloadTransferUpdate.Status.FAILURE&&!delivered)finish("Transfer failed. Please try again.");
            }
        };
    }
    private boolean current(long token){return active&&generation==token&&!activity.isDestroyed()&&!activity.isFinishing();}
    void stop(){
        active=false;generation++;handler.removeCallbacks(timeout);
        client.stopAdvertising();client.stopDiscovery();client.stopAllEndpoints();
        if(verify!=null){verify.dismiss();verify=null;}
        if(screen!=null){screen.dismiss();screen=null;}
        endpoint=null;setup=null;accepted=false;connected=false;delivered=false;
    }
    private void finish(String message){stop();toast(message);}
    private void toast(String text){if(!activity.isDestroyed()&&!activity.isFinishing())Toast.makeText(activity,text,Toast.LENGTH_LONG).show();}
}
