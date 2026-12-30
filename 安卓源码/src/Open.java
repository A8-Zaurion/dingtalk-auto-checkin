package cn.local.ninebell;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.TextView;
import android.view.Gravity;

public class Open extends Activity {
    boolean done=false;
    Handler h=new Handler(Looper.getMainLooper());
    public void onCreate(Bundle b){
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        TextView v=new TextView(this);
        v.setText("正在打开钉钉…");
        v.setGravity(Gravity.CENTER);
        v.setTextSize(19);
        setContentView(v);
        h.postDelayed(()->{
            if(!done){Timer.status(this,"请解锁并点通知打开"); finish();}
        },6000);
    }
    public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused || done)return;
        KeyguardManager k=getSystemService(KeyguardManager.class);
        if(!k.isKeyguardLocked()){launch();return;}
        if(k.isDeviceSecure()){finish();return;}
        k.requestDismissKeyguard(this,new KeyguardManager.KeyguardDismissCallback(){
            public void onDismissSucceeded(){launch();}
            public void onDismissError(){if(!k.isKeyguardLocked())launch();}
        });
    }
    void launch(){
        if(done || isFinishing() || isDestroyed())return;
        done=true;
        Timer.stopRetry(this);
        Intent d=getPackageManager().getLaunchIntentForPackage(Timer.PKG);
        try{
            if(d==null)throw new ActivityNotFoundException();
            startActivity(d.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            Timer.status(this,"已请求打开钉钉");
            if(getIntent().getBooleanExtra("manual",false)){
                getSystemService(NotificationManager.class).cancel(21);
            }else if(!AttendanceService.begin(this,getIntent().getBooleanExtra("dry",false),getIntent().getBooleanExtra("screenOff",false))){
                Timer.status(this,"钉钉已打开。请启用无障碍以执行打卡");
                Timer.notice(this,"请在「你的商大」启用无障碍，或打开钉钉手动打卡。");
            }
        }catch(RuntimeException ex){
            Timer.status(this,"未能启动，请检查钉钉");
            Timer.notice(this,"未能启动，请检查手机是否安装了钉钉。");
        }
        finish();
    }
    public void onDestroy(){h.removeCallbacksAndMessages(null);super.onDestroy();}
}
