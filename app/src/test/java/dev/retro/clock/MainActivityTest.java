package dev.retro.clock;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={34,35}, qualifiers="zh-rCN-w390dp-h844dp-notnight-xhdpi")
public class MainActivityTest {
    private Context app;
    private MainActivity activity;
    @Before public void offline(){
        app=RuntimeEnvironment.getApplication();
        app.getSharedPreferences("updates",0).edit().putBoolean("automatic",false).commit();
    }
    private View find(View v,String text){
        if(text.contentEquals(String.valueOf(v.getContentDescription())) ||
            (v instanceof TextView && ((TextView)v).getText().toString().trim().equals(text)))return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                View found=find(g.getChildAt(i),text);if(found!=null)return found;
            }
        }
        return null;
    }
    private View require(String text){
        View v=find(activity.getWindow().getDecorView(),text);assertNotNull(text,v);return v;
    }
    private void click(String text){
        View v=require(text);
        while(!v.isClickable()&&v.getParent() instanceof View)v=(View)v.getParent();
        assertTrue(text,v.performClick());
    }
    @Test public void themesClockAndEmptyState(){
        activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        SharedPreferences ui=app.getSharedPreferences("ui",0);
        require("轻触敲响");click("统计");click("切换深色");assertEquals(2,ui.getInt("theme",-1));require("切换浅色");
        click("设置并开启悬浮钟");click("统计");
        assertTrue(ui.getBoolean("details",false));click("显示时钟秒数");assertFalse(ui.getBoolean("seconds",true));
        click("设置");click("浅色");assertEquals(1,ui.getInt("theme",-1));
        click("跟随系统");assertEquals(0,ui.getInt("theme",-1));
        click("统计");require("切换深色");
    }
    @Test public void healthPageAndManualChecks(){
        activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        click("设置");click("运行保障");require("自启动");require("后台耗电管理");
        require("最近任务锁定");require("进程退出原因");require("复制诊断摘要");
        assertFalse(ClockRecovery.enabled(app));click("重启或更新后恢复");assertTrue(ClockRecovery.enabled(app));
        activity.onBackPressed();require("权限与后台");
        click("悬浮钟");click("运行保障");require("服务事件");
        activity.onBackPressed();require("背景透明度");
    }
    @Test @Config(qualifiers="zh-rCN-sw800dp-w1280dp-h800dp-land-night-xhdpi")
    public void tabletHealthPage(){
        activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        click("设置");click("运行保障");require("今日自动恢复");require("服务事件");
        click("后台耗电管理");
        android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(dialog.isShowing());dialog.dismiss();
        click("复制诊断摘要");dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(app.getSystemService(android.content.ClipboardManager.class).getPrimaryClip()
            .getItemAt(0).getText().toString().contains("系统进程退出记录"));
    }
    @Test public void existingUsageAndRanking(){
        app.getSharedPreferences("usage",0).edit().putString("day",ClockService.today())
            .putLong("test.reader",5160000L).putLong("count:test.reader",12L)
            .putLong("test.music",60000L).putLong("count:test.music",14L).commit();
        activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        click("统计");require("应用排行");require("1 小时 26 分钟");click("按时长");require("按次数");
        click("reader");require("应用详情");require("00:07:10");click("应用详情");require("应用排行");
    }

    @Test public void avoidanceSettingsAndRemoval(){
        OverlayPolicy policy=new OverlayPolicy(app);
        policy.prefs.edit().putStringSet(OverlayPolicy.PACKAGES,java.util.Collections.singleton("test.reader")).apply();
        activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        click("设置");click("悬浮窗避让");require("选择避让应用");
        click("避让期间继续统计");assertFalse(policy.count());
        click("自动避让");assertFalse(policy.enabled());
        click("移除");assertTrue(policy.packages().isEmpty());
        activity.onBackPressed();require("权限与后台");click("悬浮钟");click("悬浮窗避让");require("使用提示");
    }

    private View child(View v,Class<?> type){
        if(type.isInstance(v))return v;
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                View found=child(group.getChildAt(i),type);if(found!=null)return found;
            }
        }
        return null;
    }
    @Test public void pickerSearchAndSaveAcrossFilters(){
        activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        OverlayPolicy policy=new OverlayPolicy(app);
        AvoidPicker picker=new AvoidPicker(activity,new Ui(activity,false),policy.packages());
        picker.show(java.util.Arrays.asList("demo.reader","demo.pay",app.getPackageName()),()->{},Runnable::run);
        android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        View root=dialog.getWindow().getDecorView();
        android.widget.EditText search=(android.widget.EditText)child(root,android.widget.EditText.class);
        android.widget.ListView list=(android.widget.ListView)child(root,android.widget.ListView.class);
        search.setText("DEMO.PAY");assertEquals(1,picker.getCount());
        list.performItemClick(picker.getView(0,null,list),0,0);
        search.setText("demo.reader");assertEquals(1,picker.getCount());
        list.performItemClick(picker.getView(0,null,list),0,0);
        assertTrue(policy.packages().isEmpty());
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue(policy.avoids("demo.pay"));assertTrue(policy.avoids("demo.reader"));
        assertFalse(policy.avoids(app.getPackageName()));
    }
}
