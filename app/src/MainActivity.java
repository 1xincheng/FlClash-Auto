package local.suixing.flhelper;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;

public final class MainActivity extends Activity {
    private final int ink=Color.rgb(25,45,45),sub=Color.rgb(82,103,102),
        green=Color.rgb(13,110,92), mint=Color.rgb(222,245,235), paper=Color.WHITE,
        canvas=Color.rgb(242,246,245),deep=Color.rgb(17,63,60),gray=Color.rgb(235,241,240);
    private LinearLayout page;
    private TextView stateTitle, stateLine, appList, flState, pickTitle;
    private Button main, access, alerts, change, delayButton;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private boolean flOk, lastConnected;
    private String oldState="";
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private GradientDrawable bg(int color,int r) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color);d.setCornerRadius(dp(r));return d;
    }
    private TextView label(String t,int size,int color,boolean bold) {
        TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        v.setIncludeFontPadding(false);v.setLineSpacing(dp(2),1);return v;
    }
    private LinearLayout col() {LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row() {LinearLayout v=new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private void add(LinearLayout parent, View child,int top){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(top); parent.addView(child,lp);
    }
    private void flex(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    private void gap(LinearLayout p,int w){p.addView(new Space(this),dp(w),1);}
    private LinearLayout card(int color){
        LinearLayout v=col();v.setBackground(bg(color,22));v.setPadding(dp(17),dp(17),dp(17),dp(17));
        add(page,v,14);return v;
    }
    private Button btn(String s,int fill,int text,View.OnClickListener fn){
        Button b=new Button(this);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(text);
        b.setTypeface(Typeface.DEFAULT_BOLD);b.setMinHeight(dp(46));b.setMinimumHeight(dp(46));
        b.setMinWidth(dp(62));b.setMinimumWidth(dp(62));b.setPadding(dp(13),dp(10),dp(13),dp(10));
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24126456),bg(fill,14),null));
        b.setText(s);b.setOnClickListener(fn);return b;
    }
    private Button permission(LinearLayout p,String title,String note,View.OnClickListener fn){
        LinearLayout r=row(),t=col();add(t,label(title,15,ink,true),0);add(t,label(note,12,sub,false),5);
        flex(r,t);gap(r,9);Button b=btn("去设置",gray,green,fn);r.addView(b);add(p,r,16);return b;
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setDecorFitsSystemWindows(false);
        ScrollView v=new ScrollView(this);v.setFillViewport(true);v.setBackgroundColor(canvas);
        v.setOnApplyWindowInsetsListener((view,insets)->{
            Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            view.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsets.CONSUMED;
        });
        page=col();page.setPadding(dp(16),dp(20),dp(16),dp(30));v.addView(page);
        LinearLayout head=row();
        flex(head,label("随行开关",26,ink,true));head.addView(label("FlClash  ·  1.1.1",13,green,true));add(page,head,0);
        LinearLayout hero=card(deep);
        stateTitle=label("自动开关已暂停",21,paper,true);add(hero,stateTitle,0);
        stateLine=label("",14,Color.rgb(190,227,216),false);add(hero,stateLine,8);
        main=btn("开启自动开关",Color.rgb(142,242,202),deep,x->toggle());add(hero,main,16);
        LinearLayout apps=card(paper);LinearLayout line=row();
        pickTitle=label("关联应用",17,ink,true);flex(line,pickTitle);
        change=btn("编辑",mint,green,x->chooseApps());line.addView(change);add(apps,line,0);
        appList=label("",15,ink,false);add(apps,appList,8);
        add(apps,label("打开所选应用就连接，直接在它们之间切换时保持连接。",13,sub,false),9);
        LinearLayout timing=row();
        flex(timing,label("断开延迟",16,ink,true));
        delayButton=btn("",mint,green,x->chooseDelay());
        timing.addView(delayButton);add(apps,timing,14);
        add(apps,label("回到桌面或切到未选应用后开始计时。等待期间切回所选应用就不会断开。",13,sub,false),6);
        LinearLayout grants=card(paper);add(grants,label("首次设置",17,ink,true),0);
        flState=label("",13,sub,false);add(grants,flState,7);
        access=permission(grants,"无障碍服务","在「已下载的应用」或「已安装的服务」中选「随行开关」。打开后回到这里，再点「开启自动开关」。",x->{if(AppWatchService.connected())accessSettings();else explainAccess();});
        add(grants,label("只识别前台应用包名，不读取屏幕文字、不截图、不模拟点击。无需使用情况访问权限和悬浮窗。",13,sub,false),10);
        alerts=permission(grants,"状态通知（可选）","可以在通知里查看状态、暂停自动开关。",x->notice());
        LinearLayout test=card(paper);add(test,label("检查 FlClash",17,ink,true),0);
        add(test,label("先在 FlClash 选好可用节点，开启 VPN 模式并手动连通一次。测试后先断开，再试自动开关。",13,sub,false),8);
        LinearLayout buttons=row();
        flex(buttons,btn("测试连接",mint,green,x->testAction(true)));gap(buttons,9);
        flex(buttons,btn("测试断开",gray,ink,x->testAction(false)));add(test,buttons,12);
        add(test,btn("打开 FlClash",gray,green,x->openFl()),9);
        LinearLayout help=card(paper);add(help,label("小米手机提示",16,ink,true),0);
        add(help,label("请允许「随行开关」的「后台弹出界面」，否则手动测试可能成功，自动切换却没有反应。",13,sub,false),7);
        add(help,btn("查看应用信息",gray,green,x->details()),10);
        add(page,label("保留已经手动开启的 VPN。锁屏时暂停识别。手机重启或系统重连服务后，请再点一次开启。",13,sub,false),17);
        add(page,label("应用切换和建立连接需要时间，最早的请求可能先走直连。退出时后台下载可能中断。",13,sub,false),8);
        add(page,label("应用名单和延迟设置保存在本机。不保存使用记录，不读节点或密码，无联网权限。",12,sub,false),9);
        setContentView(v);
    }
    private void chooseDelay(){
        Rules.Delay[] choices=Rules.Delay.values();
        String[] labels=new String[choices.length];
        for(int i=0;i<choices.length;i++){
            Rules.Delay d=choices[i];
            labels[i]=d.label+(d==Rules.Delay.DEFAULT?"（默认）":"");
        }
        new AlertDialog.Builder(this).setTitle("断开延迟")
            .setSingleChoiceItems(labels,Bridge.exitDelay(this).ordinal(),(dialog,which)->{
                Bridge.saveDelay(this,choices[which]);
                AppWatchService.syncSettings();
                refresh();
                dialog.dismiss();
            }).setNegativeButton("取消",null).show();
    }
    private void accessSettings(){
        try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
        catch(RuntimeException ex){toast("请在手机设置中搜索「无障碍」，找到随行开关。");}
    }
    private void explainAccess(){
        new AlertDialog.Builder(this).setTitle("允许识别前台应用")
            .setMessage("你需要亲自在系统无障碍设置里启用「随行开关」。服务只取窗口切换事件的应用包名，判断是否连接 FlClash。不会读取窗口内容、截图、代替你点击或保存使用记录。\n\n可随时在这里暂停，或在系统设置中关闭服务。")
            .setNegativeButton("暂不开启",null).setPositiveButton("前往设置",(d,w)->accessSettings()).show();
    }
    private void details(){
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
        catch(RuntimeException ignored){toast("请长按随行开关图标，再打开应用信息。");}
    }
    private void notice(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED
                && !Bridge.prefs(this).getBoolean("asked",false)) {
            Bridge.prefs(this).edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},21);
        } else {
            try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
            catch(RuntimeException e){details();}
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] result) {
        super.onRequestPermissionsResult(code,p,result);
        if(code==21) refresh();
    }
    private void testAction(boolean on){
        if(AppWatchService.running()) {toast("请先暂停自动开关，再单独测试。");return;}
        if(on && Bridge.vpn(this)!=Rules.NONE) {toast("已存在 VPN 或无法确认当前状态，请先检查连接。");return;}
        if(!Bridge.dispatch(this,on))toast("找不到 FlClash 开关，请检查是否已安装支持的版本。");
        else toast(on?"已发送连接指令，请检查 VPN 图标。":"已发送断开指令，请检查 VPN 图标。");
    }
    private void openFl(){
        Intent i=getPackageManager().getLaunchIntentForPackage(Foreground.FL);
        if(i==null) {toast("未找到 FlClash");return;}
        try{startActivity(i);}catch(RuntimeException ignored){toast("请从桌面打开 FlClash");}
    }
    private void toggle(){
        if (AppWatchService.running()) {AppWatchService.pause();refresh();return;}
        if(!AppWatchService.connected()){explainAccess();return;}
        if(!Bridge.supported(this)){toast("请先安装带快捷开关的 FlClash，已核对 0.9.7 版。");return;}
        if(Bridge.chosen(this).isEmpty()){chooseApps();return;}
        if(Bridge.vpn(this)!=Rules.NONE)toast("检测到已有 VPN 或状态未知，不会接管当前连接。");
        if(!AppWatchService.begin())toast("无障碍服务尚未连接，请检查设置并稍后重试。");
        refresh();
    }
    private String name(String p){
        if(p.equals("com.twitter.android"))return "X";
        if(p.equals("com.google.android.youtube"))return "YouTube";
        if(p.equals("com.android.vending"))return "Google Play 商店";
        try{return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(p,0)).toString();}
        catch(Exception ignore){return p;}
    }
    private void refresh(){
        String timing=Bridge.exitDelay(this).label;
        delayButton.setText(timing+"  ▾");
        delayButton.setContentDescription("断开延迟，"+timing+"，点按修改");
        flOk=Bridge.supported(this);
        flState.setText(flOk?"已找到 FlClash 的启动与停止接口。":"未找到开关接口。请检查 FlClash 版本。");
        lastConnected=AppWatchService.connected();
        access.setText(lastConnected?"已连接":"去设置");
        alerts.setText(getSystemService(NotificationManager.class).areNotificationsEnabled()?"已允许":"去设置");
        Set<String> selected=Bridge.chosen(this);
        ArrayList<String> names=new ArrayList<>();
        for(String p:selected)names.add(name(p));
        Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        pickTitle.setText("关联应用  ·  "+names.size());
        appList.setText(names.isEmpty()?"请选择要关联的应用":TextUtils.join("   /   ",names));
        oldState="";refreshState();
    }
    private void refreshState() {
        if(lastConnected!=AppWatchService.connected()){refresh();return;}
        boolean enabled=AppWatchService.running();
        String state=AppWatchService.state();
        String key=enabled+state;
        if(key.equals(oldState))return;
        oldState=key;stateTitle.setText(enabled?"正在自动切换":"自动开关已暂停");
        if(!enabled && !flOk)state="请确认已安装带快捷开关的 FlClash。";
        stateLine.setText(state);
        main.setText(enabled?"暂停自动开关":lastConnected?"开启自动开关":"设置无障碍服务");
    }
    private final Runnable monitor=new Runnable(){public void run(){refreshState();ui.postDelayed(this,650);}};
    @Override public void onResume(){super.onResume();AppWatchService.syncSettings();refresh();ui.removeCallbacks(monitor);ui.post(monitor);}
    @Override public void onPause(){ui.removeCallbacks(monitor);super.onPause();}

    private void chooseApps(){
        change.setEnabled(false);change.setText("载入中");
        final LinkedHashSet<String> chosen=new LinkedHashSet<>(Bridge.chosen(this));
        new Thread(()->{
            final Map<String,String> all=new LinkedHashMap<>();
            for(String p:Foreground.INITIAL)all.put(p,name(p));
            for(String p:chosen)all.put(p,name(p));
            try {
                Intent list=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for(ResolveInfo r:getPackageManager().queryIntentActivities(list,0)){
                    String p=r.activityInfo.packageName;
                    if(p.equals(getPackageName())||p.equals(Foreground.FL)||all.containsKey(p))continue;
                    all.put(p,r.loadLabel(getPackageManager()).toString());
                }
            }catch(RuntimeException ignored){}
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed())return;
                change.setEnabled(true);change.setText("编辑");showPicker(all,chosen);
            });
        },"app-list").start();
    }
    private void showPicker(Map<String,String> all,LinkedHashSet<String> chosen){
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout panel=col();panel.setPadding(dp(17),dp(18),dp(17),dp(12));panel.setBackgroundColor(canvas);
        panel.setOnApplyWindowInsetsListener((v,win)->{
            Insets in=win.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(dp(17)+in.left,dp(16)+in.top,dp(17)+in.right,dp(10)+in.bottom);
            return WindowInsets.CONSUMED;
        });
        LinearLayout head=row();flex(head,label("选择应用",22,ink,true));
        head.addView(btn("取消",gray,ink,v->dialog.dismiss()));add(panel,head,0);
        EditText filter=new EditText(this);filter.setSingleLine();filter.setHint("搜索名称或包名");
        filter.setTextSize(16);filter.setImeOptions(EditorInfo.IME_ACTION_DONE);filter.setBackground(bg(paper,13));
        filter.setPadding(dp(14),dp(13),dp(14),dp(13));add(panel,filter,13);
        Button save=btn("保存选择（"+chosen.size()+"）",green,paper,v->{
            if(chosen.isEmpty()){toast("至少选择一个应用，或在首页暂停自动开关。");return;}
            Bridge.prefs(this).edit().putStringSet("selected",new HashSet<>(chosen)).apply();
            AppWatchService.syncSettings();dialog.dismiss();refresh();
        });
        ListView lv=new ListView(this);lv.setDivider(null);
        ArrayList<String> ordered=new ArrayList<>(all.keySet());
        Collections.sort(ordered,(a,b)->{
            int c=Boolean.compare(chosen.contains(b),chosen.contains(a));
            return c!=0?c:all.get(a).compareToIgnoreCase(all.get(b));
        });
        ArrayList<String> visible=new ArrayList<>(ordered);
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return visible.size();}
            public Object getItem(int i){return visible.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                LinearLayout r;
                if(recycled==null){
                    r=row();r.setPadding(dp(4),dp(10),dp(4),dp(10));
                    LinearLayout words=col();add(words,label("",16,ink,true),0);add(words,label("",12,sub,false),3);
                    flex(r,words);
                    CheckBox cb=new CheckBox(MainActivity.this);cb.setFocusable(false);cb.setClickable(false);r.addView(cb);
                }else r=(LinearLayout)recycled;
                String p=visible.get(i); LinearLayout words=(LinearLayout)r.getChildAt(0);
                ((TextView)words.getChildAt(0)).setText(all.get(p));
                ((TextView)words.getChildAt(1)).setText(p);
                ((CheckBox)r.getChildAt(1)).setChecked(chosen.contains(p));return r;
            }
        };
        lv.setAdapter(adapter);
        lv.setOnItemClickListener((p,v,i,id)->{
            String pkg=visible.get(i);if(!chosen.remove(pkg))chosen.add(pkg);
            save.setText("保存选择（"+chosen.size()+"）");adapter.notifyDataSetChanged();
        });
        filter.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable text){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                String key=s.toString().trim().toLowerCase(Locale.ROOT);visible.clear();
                for(String p:ordered)if((all.get(p)+" "+p).toLowerCase(Locale.ROOT).contains(key))visible.add(p);
                adapter.notifyDataSetChanged();
            }
        });
        panel.addView(lv,new LinearLayout.LayoutParams(-1,0,1));add(panel,save,8);
        dialog.setContentView(panel);dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.getWindow().setDecorFitsSystemWindows(false);dialog.show();
        dialog.getWindow().setLayout(-1,-1);
    }
}
