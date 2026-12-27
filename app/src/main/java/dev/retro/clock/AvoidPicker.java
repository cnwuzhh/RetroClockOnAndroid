package dev.retro.clock;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.text.Collator;
import java.util.*;

/** Search only launchable apps, previously observed packages and existing choices. */
final class AvoidPicker extends BaseAdapter {
    private final Activity activity;
    private final Ui ui;
    private final Set<String> selected;
    private final List<String> all=new ArrayList<>(),visible=new ArrayList<>();
    private final Map<String,String> labels=new HashMap<>();
    private final TextView counter;

    AvoidPicker(Activity activity,Ui ui,Set<String> saved){
        this.activity=activity;this.ui=ui;selected=new HashSet<>(saved);
        counter=ui.text("正在加载应用…",13,ui.muted,false);
    }
    void show(Collection<String> observed,Runnable saved){
        show(observed,saved,work->new Thread(work,"clock-app-list").start());
    }
    void show(Collection<String> observed,Runnable saved,java.util.concurrent.Executor worker){
        LinearLayout content=ui.stack();content.setPadding(ui.dp(18),ui.dp(8),ui.dp(18),0);
        EditText search=new EditText(activity);search.setSingleLine();search.setHint("搜索应用名或包名");
        search.setTextColor(ui.ink);search.setHintTextColor(ui.muted);search.setTextSize(15);
        ui.put(content,search,0);ui.put(content,counter,4);
        ListView list=new ListView(activity);list.setAdapter(this);list.setDivider(null);
        int height=Math.min(410,Math.max(125,activity.getResources().getConfiguration().screenHeightDp-310));
        ui.add(content,list,-1,height,0,6);
        list.setOnItemClickListener((parent,view,index,id)->{
            String pkg=visible.get(index);
            if(!selected.remove(pkg))selected.add(pkg);
            refresh();
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){filter(s.toString());}
        });
        AlertDialog dialog=new AlertDialog.Builder(activity,ui.dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("选择避让应用").setView(content).setNegativeButton("取消",null)
            .setPositiveButton("保存",(d,w)->{
                new OverlayPolicy(activity).prefs.edit().putStringSet(OverlayPolicy.PACKAGES,new HashSet<>(selected)).apply();
                saved.run();
            }).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        Set<String> initial=new HashSet<>(selected);
        Set<String> packages=new HashSet<>(observed);packages.addAll(initial);
        Context context=activity.getApplicationContext();
        worker.execute(()->{
            Map<String,String> names=new HashMap<>();
            try{
                Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for(ResolveInfo r:context.getPackageManager().queryIntentActivities(intent,0)){
                    if(r.activityInfo!=null)packages.add(r.activityInfo.packageName);
                }
                packages.remove(context.getPackageName());
                for(String key:packages)names.put(key,MainActivity.name(context,key));
                Collator collator=Collator.getInstance(Locale.CHINA);
                List<String> sorted=new ArrayList<>(packages);
                sorted.sort(Comparator.comparing((String key)->!initial.contains(key))
                    .thenComparing(names::get,collator).thenComparing(Comparator.naturalOrder()));
                activity.runOnUiThread(()->{
                    if(!dialog.isShowing()||activity.isDestroyed())return;
                    labels.putAll(names);all.addAll(sorted);filter(search.getText().toString());
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                });
            }catch(RuntimeException e){
                activity.runOnUiThread(()->{if(dialog.isShowing())counter.setText("无法读取应用列表，请稍后重试");});
            }
        });
    }
    private void filter(String s){
        String query=s.trim().toLowerCase(Locale.ROOT);visible.clear();
        for(String key:all)if(key.toLowerCase(Locale.ROOT).contains(query)||labels.get(key).toLowerCase(Locale.ROOT).contains(query))visible.add(key);
        refresh();
    }
    private void refresh(){
        counter.setText("已选 "+selected.size()+" 个　"+(visible.isEmpty()?"没有匹配的应用":"当前列表 "+visible.size()+" 个"));notifyDataSetChanged();
    }
    @Override public int getCount(){return visible.size();}
    @Override public String getItem(int i){return visible.get(i);}
    @Override public long getItemId(int i){return i;}
    @Override public View getView(int i,View convert,ViewGroup parent){
        LinearLayout row=(LinearLayout)convert;
        if(row==null){
            row=ui.row(58);LinearLayout title=ui.stack();
            ui.put(title,ui.single("",15,ui.ink,true),0);ui.put(title,ui.single("",12,ui.muted,false),3);ui.fill(row,title);
            CheckBox mark=new CheckBox(activity);mark.setFocusable(false);mark.setClickable(false);
            mark.setButtonTintList(android.content.res.ColorStateList.valueOf(ui.accent));row.addView(mark);
        }
        String key=visible.get(i);LinearLayout title=(LinearLayout)row.getChildAt(0);
        ((TextView)title.getChildAt(0)).setText(labels.get(key));((TextView)title.getChildAt(1)).setText(key);
        ((CheckBox)row.getChildAt(1)).setChecked(selected.contains(key));return row;
    }
}
