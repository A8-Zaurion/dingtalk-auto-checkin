package cn.local.ninebell;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.os.PowerManager;
import android.util.Log;
import java.text.SimpleDateFormat;
import java.util.*;

public class Timer extends BroadcastReceiver {
    static final String PKG="com.alibaba.android.rimet", CHANNEL="ninebell", RESULT_CHANNEL="ninebell_result";
    static final String DAILY="daily", TEST="test", AGAIN="retry";
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("ninebell",0);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",false);}
    static boolean exact(Context c){return Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();}
    static String format(long t){return new SimpleDateFormat("MM月dd日 HH:mm:ss",Locale.CHINA).format(new Date(t));}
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
    /** 有密码锁屏等待解锁时的高优先级提醒：点此通知会走自动核验与结果弹窗流程。 */
    static void unlockNotice(Context c,boolean dry){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel ch=new NotificationChannel(RESULT_CHANNEL,"打卡结果弹窗",NotificationManager.IMPORTANCE_HIGH);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
        Intent ui=new Intent(c,Open.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("dry",dry).putExtra("screenOff",false).putExtra("unlockPrompt",true);
        String msg="21:00 已到，请解锁手机后自动跳转钉钉打卡（1 小时内解锁均有效，也可点此立即解锁）。";
        Notification n=new Notification.Builder(c,RESULT_CHANNEL)
              .setSmallIcon(R.drawable.small)
              .setContentTitle("你的商大 · 等待解锁")
              .setContentText(msg)
              .setStyle(new Notification.BigTextStyle().bigText(msg))
              .setVisibility(Notification.VISIBILITY_PUBLIC)
              .setOnlyAlertOnce(true)
              .setAutoCancel(true)
              .setTimeoutAfter(3600000L)
              .setContentIntent(PendingIntent.getActivity(c,5,ui,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE))
              .build();
        try{nm.notify(21,n);}catch(SecurityException ignored){}
    }
    /** 高优先级结果通知（锁屏可见、横幅弹出）：用于展示「打卡成功」或「打卡失败，不在学校请自行打卡」。 */
    static void resultNotice(Context c,boolean success,String title,String msg){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.cancel(21);
        NotificationChannel ch=new NotificationChannel(RESULT_CHANNEL,"打卡结果弹窗",NotificationManager.IMPORTANCE_HIGH);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
        Intent ui=success
                ? new Intent(c,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP)
                : new Intent(c,Open.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("manual",true);
        Notification n=new Notification.Builder(c,RESULT_CHANNEL)
              .setSmallIcon(R.drawable.small)
              .setContentTitle(title)
              .setContentText(msg)
              .setStyle(new Notification.BigTextStyle().bigText(msg))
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
            status(c,"等待解锁（1 小时内解锁即跳转打卡）");
            unlockNotice(c,isDry);
            long until=prefs(c).getLong("until",0);
            if(now+300000L<=until)schedule(c,AGAIN,now+300000L);
            // 首次到点直接亮屏弹窗并唤起系统解锁框；后续后台保底轮询不再反复亮屏打扰
            if(!AGAIN.equals(type)){
                try{
                    c.startActivity(new Intent(c,Open.class)
                        .putExtra("dry",isDry)
                        .putExtra("screenOff",false)
                        .putExtra("unlockPrompt",true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
                }catch(RuntimeException ignored){}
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
