package cn.local.ninebell;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class Main extends Activity {
    static final int INK=0xff123b3a, FAINT=0xff526b67, BG=0xfff3f6f3, MINT=0xffadeecb;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout box(LinearLayout parent,int bg,int pad,int gap){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(pad),dp(pad),dp(pad),dp(pad));
        l.setBackground(round(bg,23));
        if(parent!=null){
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
            p.topMargin=dp(gap);
            parent.addView(l,p);
        }
        return l;
    }
    GradientDrawable round(int c,int r){
        GradientDrawable b=new GradientDrawable();b.setCornerRadius(dp(r));b.setColor(c);return b;
    }
    TextView line(LinearLayout l,String s,int size,int color,boolean bold,int gap){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);
        t.setTextColor(color);t.setTypeface(Typeface.create("sans-serif",bold?1:0));
        t.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(gap);
        l.addView(t,p);return t;
    }
    TextView action(LinearLayout l,String title,View.OnClickListener click){
        TextView t=line(l,title,16,INK,true,12);
        t.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x22000000),round(MINT,15),null));
        t.setGravity(Gravity.CENTER);t.setMinHeight(dp(52));t.setOnClickListener(click);
        return t;
    }
    void settings(String action){
        try{startActivity(new Intent(action,Uri.parse("package:"+getPackageName())));}
        catch(Exception e){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
    }
    @Override public void onResume(){
        super.onResume();
        Timer.daily(this);
        draw();
    }
    void draw(){
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            if(Build.VERSION.SDK_INT>=35)v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());
            return i;
        });
        LinearLayout root=box(null,BG,21,0);scroll.addView(root);
        line(root,"自动打卡",28,INK,true,8);
        LinearLayout card=box(root,INK,22,21);
        boolean on=Timer.enabled(this);
        Switch toggle=new Switch(this);
        toggle.setText("每天定时打卡");toggle.setTextColor(Color.WHITE);toggle.setTextSize(17);
        toggle.setChecked(on);toggle.setMinHeight(dp(40));
        toggle.setThumbTintList(ColorStateList.valueOf(on?MINT:0xffe6eeea));
        toggle.setTrackTintList(ColorStateList.valueOf(on?0xff418970:0xff647877));
        card.addView(toggle,new LinearLayout.LayoutParams(-1,-2));
        toggle.setOnCheckedChangeListener((v,b)->{
            Timer.prefs(this).edit().putBoolean("enabled",b).commit();
            if(!b)Timer.stop(this);
            Timer.daily(this);
            if(b && Build.VERSION.SDK_INT>=33 && !getSystemService(NotificationManager.class).areNotificationsEnabled())
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},11);
            draw();
        });
        TextView time=line(card,"21:00",59,Color.WHITE,true,9);time.setLetterSpacing(0.015f);
        long next=Timer.prefs(this).getLong("next",0);
        line(card,on?"下次   "+Timer.format(next).replaceFirst(":00$",""):"定时已关闭",14,MINT,false,4);
        LinearLayout state=box(root,Color.WHITE,19,14);
        line(state,"运行条件",17,INK,true,0);
        boolean overlay=Settings.canDrawOverlays(this);
        line(state,overlay?"后台启动权限已开":"后台启动可能被系统拦截",15,FAINT,false,12);
        if(!overlay)action(state,"设置悬浮窗权限",v->settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        if(!Timer.exact(this))action(state,"允许准时提醒",v->settings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
        if(!getSystemService(NotificationManager.class).areNotificationsEnabled())
            action(state,"开启通知",v->settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS));
        if(AttendanceService.isEnabled(this)){
            line(state,"自动打卡权限已开",15,FAINT,false,8);
        }else{
            action(state,"开启自动打卡权限",v->new AlertDialog.Builder(this)
                .setTitle("开启自动打卡")
                .setMessage("开启无障碍后，只在定时触发后短时间读取钉钉极速打卡结果（弹窗和首页工作通知），不会盲点外勤或写原因页面。")
                .setNegativeButton("取消",null)
                .setPositiveButton("去设置",(d,w)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .show());
        }
        PowerManager pm=getSystemService(PowerManager.class);
        boolean batteryOk=pm!=null && pm.isIgnoringBatteryOptimizations(getPackageName());
        if(batteryOk){
            line(state,"电池优化白名单已开",15,FAINT,false,8);
        }else{
            action(state,"允许忽略电池优化",v->{
                try{startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:"+getPackageName())));}
                catch(Exception e){
                    try{startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
                    catch(Exception e2){settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);}
                }
            });
        }
        boolean secure=getSystemService(KeyguardManager.class).isDeviceSecure();
        line(state,secure?"已设锁屏密码：到点发高优提醒，10 分钟内一解锁立即自动打卡。":"无锁屏密码：熄屏到点自动唤醒打卡，完成后自动关屏。",14,FAINT,false,6);
        line(state,"建议在系统「应用管理 / 权限管理」中允许自启动、后台弹出界面和后台活动（各品牌名称略有不同）。",14,FAINT,false,6);
        action(root,"15 秒后演练",v->new AlertDialog.Builder(this).setTitle("演练极速打卡流程")
            .setMessage("15 秒后自动打开钉钉并退出：亮屏时弹出「打卡成功」卡片，息屏时发锁屏通知并自动关屏（不点击任何打卡按钮）。")
            .setNegativeButton("取消",null).setPositiveButton("开始测试",(d,w)->{
                Timer.schedule(this,Timer.TEST,System.currentTimeMillis()+15000);
                Timer.status(this,"15 秒测试已安排");
                Toast.makeText(this,"定时已开始",Toast.LENGTH_SHORT).show();
                moveTaskToBack(true);
            }).show());
        line(root,Timer.prefs(this).getString("status","暂无运行记录"),13,FAINT,false,21);
        line(root,"成功自动退出钉钉并弹「打卡成功」（息屏时自动关屏）；不在学校则提示「打卡失败，不在学校请自行打卡」。",13,FAINT,false,7);
        setContentView(scroll);
    }
}
