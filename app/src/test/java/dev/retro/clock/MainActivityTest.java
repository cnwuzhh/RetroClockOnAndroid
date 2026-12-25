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
        click("切换深色");assertEquals(2,ui.getInt("theme",-1));require("切换浅色");
        click("设置并开启悬浮钟");click("统计");
        assertTrue(ui.getBoolean("details",false));click("显示时钟秒数");assertFalse(ui.getBoolean("seconds",true));
        click("设置");click("浅色");assertEquals(1,ui.getInt("theme",-1));
        click("跟随系统");assertEquals(0,ui.getInt("theme",-1));
        click("统计");require("切换深色");
    }
    @Test public void existingUsageAndRanking(){
        app.getSharedPreferences("usage",0).edit().putString("day",ClockService.today())
            .putLong("test.reader",5160000L).putLong("count:test.reader",12L)
            .putLong("test.music",60000L).putLong("count:test.music",14L).commit();
        activity=Robolectric.buildActivity(MainActivity.class).setup().get();
        require("应用排行");require("1 小时 26 分钟");click("按时长");require("按次数");
        click("reader");require("应用详情");require("00:07:10");click("应用详情");require("应用排行");
    }
}
