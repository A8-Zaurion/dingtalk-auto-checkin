package cn.local.ninebell;

import android.app.*;
import android.content.*;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import java.text.SimpleDateFormat;
import java.util.*;

public class Timer extends BroadcastReceiver {
    static final String PKG="com.alibaba.android.rimet", CHANNEL="ninebell", RESULT_CHANNEL="ninebell_heads_up";
    static final String DAILY="daily", TEST="test", AGAIN="retry";
    static final Handler AUDIO_HANDLER = new Handler(Looper.getMainLooper());
    private static Runnable pendingRestore;

    static SharedPreferences prefs(Context c){return c.getSharedPreferences("ninebell",0);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",false);}
    static boolean soundEnabled(Context c){return prefs(c).getBoolean("sound_on",true);}
    static int soundLevel(Context c){return prefs(c).getInt("sound_level",70);}
    static boolean exact(Context c){return Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();}
    static String format(long t){return new SimpleDateFormat("MM月dd日 HH:mm:ss",Locale.CHINA).format(new Date(t));}

    /** 21:00 触发前临时按用户设定比例调高媒体音量（让钉钉「极速打卡成功」语音与结果提示音都能听清），并在超时后自动恢复原音量。 */
    static void boostVolume(Context c, long autoRestoreMs){
        if(!soundEnabled(c)) return;
        int pct=soundLevel(c);
        if(pct<=0) return;
        try{
            AudioManager am=c.getSystemService(AudioManager.class);
            if(am==null) return;
            int max=am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int cur=am.getStreamVolume(AudioManager.STREAM_MUSIC);
            SharedPreferences p=prefs(c);
            if(!p.contains("orig_vol")) p.edit().putInt("orig_vol",cur).commit();
            int target=Math.max(1, Math.min(max, Math.round(max * pct / 100f)));
            if(cur<target) am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
            Log.i("NineBell","音量已临时调整: "+cur+" -> "+Math.max(cur,target)+"/"+max+" ("+pct+"%)");
            scheduleRestoreVolume(c.getApplicationContext(), autoRestoreMs);
        }catch(RuntimeException ex){
            Log.w("NineBell","boostVolume",ex);
        }
    }

    static void scheduleRestoreVolume(Context c, long delayMs){
        if(pendingRestore!=null) AUDIO_HANDLER.removeCallbacks(pendingRestore);
        Context app=c.getApplicationContext();
        pendingRestore=()->restoreVolume(app);
        AUDIO_HANDLER.postDelayed(pendingRestore, delayMs);
    }

    static void restoreVolume(Context c){
        if(pendingRestore!=null){ AUDIO_HANDLER.removeCallbacks(pendingRestore); pendingRestore=null; }
        SharedPreferences p=prefs(c);
        if(!p.contains("orig_vol")) return;
        int orig=p.getInt("orig_vol",-1);
        p.edit().remove("orig_vol").apply();
        if(orig<0) return;
        try{
            AudioManager am=c.getSystemService(AudioManager.class);
            if(am!=null){
                int max=am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.min(orig, max), 0);
                Log.i("NineBell","音量已恢复为原值: "+orig);
            }
        }catch(RuntimeException ignored){}
    }

    /** 通过媒体通道播放系统提示铃声（可穿透免打扰静音，按用户设置的音量大小播放）。 */
    static void playChime(Context c, boolean previewOnly){
        if(!previewOnly && !soundEnabled(c)) return;
        int pct=soundLevel(c);
        if(pct<=0) return;
        Context app=c.getApplicationContext();
        try{
            if(previewOnly) boostVolume(app, 3000L);
            Uri uri=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            if(uri==null) uri=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if(uri==null) return;
            MediaPlayer mp=new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            mp.setDataSource(app, uri);
            float vol=Math.max(0.15f, Math.min(1f, pct/100f));
            mp.setVolume(vol, vol);
            mp.setOnCompletionListener(MediaPlayer::release);
            mp.setOnErrorListener((m,w,e)->{ m.release(); return true; });
            mp.prepare();
            mp.start();
            AUDIO_HANDLER.postDelayed(()->{
                try{ if(mp.isPlaying()) mp.stop(); mp.release(); }catch(Exception ignored){}
            }, 2500L);
        }catch(Exception ex){
            Log.w("NineBell","playChime",ex);
        }
    }

    static void status(Context c,String message){
        String entry=format(System.currentTimeMillis())+"   "+message;
        SharedPreferences p=prefs(c);
        String old=p.getString("history","");
        StringBuilder sb=new StringBuilder(entry);
        if(!old.isEmpty()){
            String[] lines=old.split("\n");
            for(int idx=0;idx<lines.length && idx<9;idx++){
                if(!lines[idx].isEmpty())sb.append('\n').append(lines[idx]);
            }
        }
        p.edit().putString("status",entry).putString("history",sb.toString()).commit();
        Log.i("NineBell",message);
    }
    static PendingIntent alarm(Context c,String type,long when){
        return PendingIntent.getBroadcast(c,0,new Intent(c,Timer.class).setAction(type).putExtra("at",when),
          PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void schedule(Context c,String type,long t){
        AlarmManager a=c.getSystemService(AlarmManager.class);
        PendingIntent p=alarm(c,type,t);
        if(exact(c)){
            try{a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,t,p);return;}
            catch(SecurityException ignored){}
        }
        a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,t,p);
    }
    static void daily(Context c){
        if(!enabled(c)){
            c.getSystemService(AlarmManager.class).cancel(alarm(c,DAILY,0));
            prefs(c).edit().remove("next").apply();
            return;
        }
        Calendar time=Calendar.getInstance();
        time.set(Calendar.HOUR_OF_DAY,21);
        time.set(Calendar.MINUTE,0);
        time.set(Calendar.SECOND,0);
        time.set(Calendar.MILLISECOND,0);
        if(time.getTimeInMillis()<=System.currentTimeMillis()) time.add(Calendar.DATE,1);
        long t=time.getTimeInMillis();
        schedule(c,DAILY,t);
        prefs(c).edit().putLong("next",t).commit();
        Log.i("NineBell","Next "+format(t));
    }
    static void stopRetry(Context c){
        c.getSystemService(AlarmManager.class).cancel(alarm(c,AGAIN,0));
        prefs(c).edit().remove("until").remove("wait_dry").apply();
    }
    static void stop(Context c){
        AttendanceService.cancel();
        stopRetry(c);
        restoreVolume(c);
        c.getSystemService(AlarmManager.class).cancel(alarm(c,TEST,0));
        c.getSystemService(NotificationManager.class).cancelAll();
    }
    static void notice(Context c,String msg){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"打卡进度",NotificationManager.IMPORTANCE_DEFAULT));
        Intent ui=new Intent(c,Open.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("manual",true);
        Notification n=new Notification.Builder(c,CHANNEL)
              .setSmallIcon(R.drawable.small).setContentTitle("你的商大 · 打开钉钉")
              .setContentText(msg).setStyle(new Notification.BigTextStyle().bigText(msg))
              .setOnlyAlertOnce(true).setAutoCancel(true).setTimeoutAfter(3600000L)
              .setContentIntent(PendingIntent.getActivity(c,2,ui,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE)).build();
        try{nm.notify(21,n);}catch(SecurityException ignored){}
    }
    /** 点亮原生锁屏界面，让用户直接看到手机自带锁屏通知卡片（不弹任何自定义全屏页）。 */
    @SuppressWarnings("deprecation")
    static void wakeScreenBrief(Context c){
        try{
            PowerManager pm=c.getSystemService(PowerManager.class);
            if(pm!=null && !pm.isInteractive()){
                PowerManager.WakeLock wl=pm.newWakeLock(
                        PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                                | PowerManager.ACQUIRE_CAUSES_WAKEUP
                                | PowerManager.ON_AFTER_RELEASE,
                        "ninebell:wake");
                wl.acquire(5000L);
            }
        }catch(RuntimeException ex){
            Log.w("NineBell","wakeScreenBrief",ex);
        }
    }

    /** 有密码锁屏等待解锁时的手机原生高优先级锁屏通知：解锁即自动跳转，点通知也可直接拉起解锁。 */
    static void unlockNotice(Context c,boolean dry){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel ch=new NotificationChannel(RESULT_CHANNEL,"打卡通知弹窗",NotificationManager.IMPORTANCE_HIGH);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
        Intent ui=new Intent(c,Open.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("dry",dry).putExtra("screenOff",false);
        String msg="解锁手机即自动跳转钉钉打卡（1 小时内有效），也可点此立即解锁。";
        Notification n=new Notification.Builder(c,RESULT_CHANNEL)
              .setSmallIcon(R.drawable.small)
              .setContentTitle("21:00 打卡时间已到")
              .setContentText(msg)
              .setStyle(new Notification.BigTextStyle().bigText(msg))
              .setCategory(Notification.CATEGORY_REMINDER)
              .setVisibility(Notification.VISIBILITY_PUBLIC)
              .setOnlyAlertOnce(true)
              .setAutoCancel(true)
              .setTimeoutAfter(3600000L)
              .setContentIntent(PendingIntent.getActivity(c,5,ui,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE))
              .build();
        try{nm.notify(21,n);}catch(SecurityException ignored){}
    }
    /** 手机自带高优先级系统通知（顶部横幅 + 锁屏卡片）：用于展示「打卡成功」或「打卡失败，不在学校请自行打卡」。 */
    static void resultNotice(Context c,boolean success,String title,String msg){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.cancel(21);
        NotificationChannel ch=new NotificationChannel(RESULT_CHANNEL,"打卡通知弹窗",NotificationManager.IMPORTANCE_HIGH);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
        Intent ui=success
                ? new Intent(c,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP)
                : new Intent(c,Open.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("manual",true);
        Notification n=new Notification.Builder(c,RESULT_CHANNEL)
              .setSmallIcon(R.drawable.small)
              .setContentTitle(title)
              .setContentText(msg)
              .setStyle(new Notification.BigTextStyle().bigText(msg))
              .setCategory(Notification.CATEGORY_REMINDER)
              .setVisibility(Notification.VISIBILITY_PUBLIC)
              .setAutoCancel(true)
              .setTimeoutAfter(success ? 14400000L : 7200000L)
              .setContentIntent(PendingIntent.getActivity(c,success?3:4,ui,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE))
              .build();
        try{nm.notify(22,n);}catch(SecurityException ignored){}
    }
    public void onReceive(Context c,Intent i){
        String type=i.getAction();
        long now=System.currentTimeMillis();
        if(DAILY.equals(type)||TEST.equals(type)){
            if(DAILY.equals(type)){
                if(!enabled(c))return;
                daily(c);
            }
            long age=now-i.getLongExtra("at",0L);
            if(age< -2000 || age>3600000L){
                status(c,"定时已过，未自动打开");
                resultNotice(c,false,"你的商大 · 打卡失败","定时延迟超过 1 小时未自动触发，请自行打开钉钉打卡");
                return;
            }
            prefs(c).edit().putLong("until",now+(TEST.equals(type)?120000L:3600000L))
                .putBoolean("wait_dry",TEST.equals(type)).commit();
        }else if(AGAIN.equals(type)){
            if(now>prefs(c).getLong("until",0))return;
        }else{
            daily(c);
            return;
        }
        boolean isDry=TEST.equals(type) || (AGAIN.equals(type) && prefs(c).getBoolean("wait_dry",false));
        PowerManager pm=c.getSystemService(PowerManager.class);
        boolean wasScreenOff=(pm!=null && !pm.isInteractive());
        status(c,isDry?"测试定时已触发":"定时已触发");
        KeyguardManager k=c.getSystemService(KeyguardManager.class);
        if(k.isKeyguardLocked() && k.isDeviceSecure()){
            status(c,"等待解锁（已发手机原生锁屏通知，1 小时内解锁即跳转）");
            unlockNotice(c,isDry);
            long until=prefs(c).getLong("until",0);
            if(now+300000L<=until)schedule(c,AGAIN,now+300000L);
            if(!AGAIN.equals(type)){
                wakeScreenBrief(c);
                boostVolume(c, 16000L);
                playChime(c, false);
            }
            return;
        }
        notice(c,"正在唤醒钉钉执行极速打卡…");
        try{
            c.startActivity(new Intent(c,Open.class)
                .putExtra("dry",isDry)
                .putExtra("screenOff",wasScreenOff)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
        }catch(RuntimeException ex){
            status(c,"请点通知打开钉钉");
        }
    }
}
