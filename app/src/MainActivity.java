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
import java.util.function.Consumer;

public final class MainActivity extends Activity {
    final int ink=Color.rgb(25,45,45),sub=Color.rgb(82,103,102),
        green=Color.rgb(13,110,92), mint=Color.rgb(222,245,235), paper=Color.WHITE,
        canvas=Color.rgb(242,246,245),deep=Color.rgb(17,63,60),gray=Color.rgb(235,241,240);
    LinearLayout page;
    TextView stateTitle, stateLine;
    Button main;
    final Handler ui=new Handler(Looper.getMainLooper());
    boolean flOk, lastConnected;
    String oldState="";
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    GradientDrawable bg(int color,int r) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color);d.setCornerRadius(dp(r));return d;
    }
    TextView label(String t,int size,int color,boolean bold) {
        TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        v.setIncludeFontPadding(false);v.setLineSpacing(dp(2),1);return v;
    }
    LinearLayout col() {LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    LinearLayout row() {LinearLayout v=new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    void add(LinearLayout parent, View child,int top){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(top); parent.addView(child,lp);
    }
    void flex(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    void gap(LinearLayout p,int w){p.addView(new Space(this),dp(w),1);}
    LinearLayout card(int color){
        LinearLayout v=col();v.setBackground(bg(color,22));v.setPadding(dp(17),dp(17),dp(17),dp(17));
        add(page,v,14);return v;
    }
    Button btn(String s,int fill,int text,View.OnClickListener fn){
        Button b=new Button(this);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(text);
        b.setTypeface(Typeface.DEFAULT_BOLD);b.setMinHeight(dp(46));b.setMinimumHeight(dp(46));
        b.setMinWidth(dp(62));b.setMinimumWidth(dp(62));b.setPadding(dp(13),dp(10),dp(13),dp(10));
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24126456),bg(fill,14),null));
        b.setText(s);b.setOnClickListener(fn);return b;
    }
    Button permission(LinearLayout p,String title,String note,View.OnClickListener fn){
        LinearLayout r=row(),t=col();add(t,label(title,15,ink,true),0);add(t,label(note,12,sub,false),5);
        flex(r,t);gap(r,9);Button b=btn("去设置",gray,green,fn);r.addView(b);add(p,r,16);return b;
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}

    private ScrollView scroll;
    private TextView lastRun;
    private int tab;
    private List<Macro> macros;
    private boolean vpnEnabled;
    private int activeCount;
    private TaskPlayer trialPlayer;
    private BackupUi backup;
    private String testResult="";
    void result(String result){testResult=result;refreshState();}
    void refreshAfterImport(){trialPlayer.cancel();testResult="";AppWatchService.pause();go(0);}
    void variablesChanged(){refresh();}
    void edit(Macro m,boolean fresh){new RuleEditor(this,m,fresh).show();}
    void saved(){settingsChanged(true);go(0);}
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(backup!=null)backup.result(request,code,data);
    }
    @Override protected void onDestroy(){
        if(trialPlayer!=null)trialPlayer.cancel();
        super.onDestroy();
    }
    private final int purple=Color.rgb(91,72,155),lavender=Color.rgb(239,235,255);

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        tab=b==null?0:b.getInt("tab",0);
        trialPlayer=new TaskPlayer(this,this::result);backup=new BackupUi(this);
        getWindow().setDecorFitsSystemWindows(false);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(canvas);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsets.CONSUMED;
        });
        page=col();page.setPadding(dp(16),dp(17),dp(16),dp(32));scroll.addView(page);
        setContentView(scroll);
    }
    @Override protected void onSaveInstanceState(Bundle out){out.putInt("tab",tab);super.onSaveInstanceState(out);}
    private void go(int next){tab=next;refresh();scroll.post(()->scroll.scrollTo(0,0));}
    private void refresh(){
        flOk=Bridge.supported(this);lastConnected=AppWatchService.connected();
        vpnEnabled=MacroStore.vpn(this);
        macros=MacroStore.load(this);
        activeCount=vpnEnabled && flOk?1:0;
        for(Macro m:macros)if(m.enabled && m.automatic())activeCount++;
        page.removeAllViews();stateLine=null;lastRun=null;
        LinearLayout head=row();flex(head,label("随行自动化",26,ink,true));
        head.addView(label("2.0.0",13,sub,true));add(page,head,0);
        LinearLayout tabs=row();tabs.setPadding(dp(4),dp(4),dp(4),dp(4));tabs.setBackground(bg(gray,17));
        String[] items={"我的规则","模板","设置"};
        for(int i=0;i<items.length;i++){
            final int ix=i;Button t=btn(items[i],tab==i?paper:Color.TRANSPARENT,tab==i?green:sub,x->go(ix));
            t.setPadding(dp(3),dp(8),dp(3),dp(8));t.setSelected(tab==i);flex(tabs,t);
        }
        add(page,tabs,14);
        if(tab==0)rulesPage();else if(tab==1)templatesPage();else settingsPage();
        oldState="";refreshState();
    }
    private Switch toggleSwitch(boolean enabled,String desc){
        Switch s=new Switch(this);s.setChecked(enabled);s.setContentDescription(desc);
        s.setMinHeight(dp(44));s.setMinimumWidth(dp(54));s.setGravity(Gravity.CENTER);return s;
    }
    private void rulesPage(){
        LinearLayout hero=card(deep);
        LinearLayout title=row();
        stateTitle=label("",21,paper,true);flex(title,stateTitle);
        title.addView(label(activeCount+" 条自动规则",13,Color.rgb(168,229,205),true));add(hero,title,0);
        stateLine=label("",14,Color.rgb(197,232,220),false);add(hero,stateLine,7);
        lastRun=label("",12,Color.rgb(197,232,220),false);add(hero,lastRun,4);
        main=btn("",Color.rgb(142,242,202),deep,x->toggle());add(hero,main,14);
        LinearLayout line=row();flex(line,label("自动化规则",18,ink,true));
        line.addView(btn("＋ 新建",green,paper,x->edit(Macro.preset(0),true)));add(page,line,18);
        LinearLayout vpn=card(paper),top=row();
        flex(top,label("FlClash 自动开关",18,ink,true));
        Switch sw=toggleSwitch(vpnEnabled,"启用 FlClash 自动开关");top.addView(sw);add(vpn,top,0);
        sw.setOnCheckedChangeListener((v,checked)->{
            if(checked && !Bridge.supported(this)){toast("请先安装支持快捷开关的 FlClash。");refresh();return;}
            MacroStore.vpn(this,checked);settingsChanged(false);
        });
        Set<String> group=Bridge.chosen(this);
        add(vpn,label("打开或切回时连接，离开后自动断开",14,green,true),3);
        add(vpn,label(summary(group,5),14,sub,false),8);
        if(!flOk)add(vpn,label("未检测到 FlClash，其他规则仍可单独使用。",13,sub,false),6);
        LinearLayout opts=row();
        flex(opts,btn("应用 · "+group.size(),mint,green,x->pick(group,false,chosen->{
            if(chosen.isEmpty()){toast("至少选择一个应用");return;}
            Bridge.prefs(this).edit().putStringSet("selected",new HashSet<>(chosen)).apply();
            settingsChanged(false);
        })));gap(opts,8);
        flex(opts,btn("延迟 "+Bridge.exitDelay(this).label,gray,ink,x->chooseDelay()));add(vpn,opts,13);
        for(Macro m:macros)showRule(m);
        if(macros.isEmpty()){
            LinearLayout sample=card(lavender);
            add(sample,label("试试第一条自定义规则",16,purple,true),0);
            add(sample,label("比如电量充到 80% 时提醒你拔掉充电器。",14,ink,false),6);
            add(sample,btn("浏览模板",paper,purple,x->go(1)),12);
        }
        add(page,label("只断开随行自动化建立的 VPN。手动连接的 VPN 会保留。",13,sub,false),16);
    }
    void settingsChanged(boolean reload){
        if(reload){trialPlayer.cancel();testResult="";AppWatchService.reloadMacros();}
        else AppWatchService.syncSettings();
        if(AppWatchService.running() && !(MacroStore.vpn(this)&&Bridge.supported(this)) &&
            MacroStore.load(this).stream().noneMatch(m->m.enabled && m.automatic()))AppWatchService.pause();
        refresh();
    }
    String summary(Set<String> pkgs,int limit){
        if(pkgs.isEmpty())return "尚未选择应用";
        ArrayList<String> names=new ArrayList<>();
        for(String p:pkgs)names.add(name(p));
        Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        return TextUtils.join("、",names.subList(0,Math.min(limit,names.size())))+
            (names.size()>limit?" 等 "+names.size()+" 个应用":"");
    }
    String stepTitle(Macro.Step s){
        return s.op==Macro.Op.OPEN?"打开 "+(s.a.isEmpty()?"请选择应用":name(s.a)):s.label();
    }
    String actions(Macro m){
        List<String> parts=new ArrayList<>();
        for(Macro.Step s:m.steps){
            if(parts.size()==3)break;
            String t=stepTitle(s);parts.add(t.length()>28?t.substring(0,27)+"…":t);
        }
        return TextUtils.join(" → ",parts)+(m.steps.size()>3?" 等 "+m.steps.size()+" 步":"");
    }
    private void showRule(Macro m){
        LinearLayout c=card(paper),r=row();flex(r,label(m.title,18,ink,true));
        Switch s=toggleSwitch(m.enabled,"启用"+m.title);r.addView(s);add(c,r,0);
        s.setOnCheckedChangeListener((v,value)->{
            if(value && m.problem()!=null){toast(m.problem());refresh();return;}
            m.enabled=value;
            try{MacroStore.save(this,m);settingsChanged(true);}
            catch(IllegalArgumentException ex){toast("保存失败，请检查规则大小");refresh();}
        });
        add(c,label(m.when()+(m.app()?" · "+summary(m.apps,3):""),14,green,true),3);
        String limits=m.constraints();
        if(!limits.isEmpty())add(c,label(limits,13,sub,false),5);
        add(c,label("→  "+actions(m),15,ink,false),7);
        if(m.has(Macro.Trigger.MANUAL))
            add(c,btn("运行",green,paper,x->manual(m)),12);
        LinearLayout buttons=row();
        flex(buttons,btn("编辑",mint,green,x->edit(m,false)));gap(buttons,8);
        flex(buttons,btn("试运行",gray,ink,x->trial(m)));gap(buttons,8);
        flex(buttons,btn("删除",gray,Color.rgb(156,59,51),x->new AlertDialog.Builder(this)
            .setTitle("删除「"+m.title+"」？").setMessage("这条规则及其设置会从本机移除。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{
                MacroStore.remove(this,m.id);for(int n=1;n<=m.steps.size();n++)getSystemService(NotificationManager.class).cancel(m.id,n);
                settingsChanged(true);
            }).show()));add(c,buttons,13);
    }
    private void manual(Macro m){
        if(!m.enabled){toast("先启用这条规则，或点「试运行」预览执行内容。");return;}
        Calendar now=Calendar.getInstance();
        Intent battery=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int power=battery==null?-1:battery.getIntExtra(BatteryManager.EXTRA_PLUGGED,-1);
        if(!m.matches(now.get(Calendar.DAY_OF_WEEK),MacroRunner.minutes(now),power<0?-1:power>0?1:0,MacroStore.variables(this))){
            toast("当前没有满足全部条件，未执行。");return;
        }
        execute(m);
    }
    private void execute(Macro m){
        testResult="";
        if(AppWatchService.running())AppWatchService.test(m);else trialPlayer.play(m);
        refreshState();
    }
    void trial(Macro m){
        if(m.problem()!=null){toast(m.problem());return;}
        new AlertDialog.Builder(this).setTitle("试运行「"+m.title+"」")
            .setMessage("将跳过触发器和规则条件，按以下步骤实际执行。分支仍生效，音量及变量的更改会保留。\n\n"+fullSteps(m))
            .setNegativeButton("取消",null).setPositiveButton("执行",(d,w)->execute(m)).show();
    }
    private String fullSteps(Macro m){
        ArrayList<String> items=new ArrayList<>();
        for(Macro.Step s:m.steps)items.add((items.size()+1)+"  "+stepTitle(s));
        return TextUtils.join("\n",items);
    }
    private void templatesPage(){
        add(page,label("选择模板后可以修改。第一次用，试试两秒计数器。",14,sub,false),18);
        String[] examples={"","电量升至 80% 且仍接着电源时提醒。","22:00 至次日 07:00 打开 YouTube 或 Spotify，媒体音量调至 20%。",
            "周一至周五 15:00 提醒自己起身走走。","没有接电源且电量降至 20% 时提醒。","拔掉电源后打开你选择的应用，锁屏时跳过。","用变量计数，每打开 5 次 YouTube 提醒一次，然后将计数归零。",
            "无需无障碍权限。保存后点「运行」，等两秒看提示。第三次运行时计数归零。"};
        for(int i:new int[]{7,1,2,3,4,5,6}){
            final int choice=i;Macro m=Macro.preset(i);
            LinearLayout c=card(paper);add(c,label(m.title,18,ink,true),0);
            add(c,label(examples[i],14,sub,false),7);
            add(c,btn("使用模板",i==7?lavender:mint,i==7?purple:green,x->edit(Macro.preset(choice),true)),12);
        }
    }
    private void settingsPage(){
        LinearLayout data=card(paper);
        add(data,label("变量与备份",18,ink,true),0);
        add(data,btn("管理全局变量  ·  "+MacroStore.variables(this).size(),mint,green,x->backup.variables()),12);
        LinearLayout files=row();
        flex(files,btn("导出备份",gray,ink,x->backup.exportFile()));gap(files,8);
        flex(files,btn("导入备份",gray,ink,x->backup.importFile()));add(data,files,8);
        add(data,label("备份包含规则和 VPN 应用名单，可选变量值。导入后新规则默认关闭。",13,sub,false),9);
        add(data,btn("停止等待中的任务",gray,ink,x->{trialPlayer.cancel();testResult="";AppWatchService.cancelTasks();toast("已停止等待中的步骤");}),10);
        LinearLayout grants=card(paper);add(grants,label("运行权限",18,ink,true),0);
        Button a=permission(grants,"无障碍服务","在系统中找到「随行自动化」，授权后回首页点开始运行。",x->{if(AppWatchService.connected())accessSettings();else explainAccess();});
        a.setText(lastConnected?"已连接":"去设置");
        Button alerts=permission(grants,"状态与提醒通知","显示运行状态和通知提醒。未开启时，解锁状态下改用短提示。",x->notice());
        alerts.setText(getSystemService(NotificationManager.class).areNotificationsEnabled()?"已允许":"去设置");
        LinearLayout test=card(paper);add(test,label("检查 FlClash",17,ink,true),0);
        add(test,label(flOk?"已找到连接和断开指令。请先在 FlClash 选好节点，手动连通再断开。":"尚未找到 FlClash 快捷开关，其他规则可正常使用。",14,sub,false),7);
        LinearLayout buttons=row();
        flex(buttons,btn("测试连接",mint,green,x->testAction(true)));gap(buttons,9);
        flex(buttons,btn("测试断开",gray,ink,x->testAction(false)));add(test,buttons,12);
        add(test,btn("打开 FlClash",gray,green,x->openFl()),9);
        LinearLayout help=card(paper);add(help,label("小米手机",17,ink,true),0);
        add(help,label("自动开关或打开应用没有反应时，请检查「其他权限 → 后台弹出界面」。更新后若有旧的 VPN 连接，请手动断开一次。",14,sub,false),8);
        add(help,btn("查看应用信息",gray,green,x->details()),10);
        LinearLayout privacy=card(paper);
        add(privacy,label("本机运行",17,ink,true),0);
        add(privacy,label("服务只用系统窗口事件的包名、页面类型、窗口编号和全屏标记判断应用切换，用桌面焦点补充识别返回手势。不读取屏幕文字、模拟点击或上传使用记录。",13,sub,false),7);
        add(privacy,label("自定义规则保存在本机。音量动作仅调整媒体音量，不会自动恢复。系统休眠可能跳过定时提醒。重启手机或更新后请重新点开始运行。",13,sub,false),7);
    }
    private void refreshState(){
        if(lastConnected!=AppWatchService.connected()){refresh();return;}
        if(tab!=0 || stateLine==null)return;
        boolean run=AppWatchService.running();
        String state=AppWatchService.state(),result=run?AppWatchService.lastResult():testResult;
        String key=run+"|"+state+"|"+result;if(key.equals(oldState))return;oldState=key;
        stateTitle.setText(run?"正在运行":"自动化已暂停");
        if(!run){
            if(activeCount==0)state="可以直接运行手动规则，或从模板添加自动规则";
            else if(!lastConnected)state="首次使用请开启无障碍服务";
            else if(state.equals("已暂停") || state.startsWith("已就绪"))state="点下方按钮启动已启用的规则";
        }
        stateLine.setText(state);
        lastRun.setVisibility(!result.isEmpty()?View.VISIBLE:View.GONE);
        lastRun.setText("最近执行 · "+result);
        main.setText(run?"暂停全部规则":activeCount==0?"浏览模板":lastConnected?"开始运行":"设置无障碍服务");
    }
    private void toggle(){
        if(AppWatchService.running()){AppWatchService.pause();trialPlayer.cancel();testResult="";refresh();return;}
        if(activeCount==0){go(1);return;}
        if(!AppWatchService.connected()){explainAccess();return;}
        if(vpnEnabled && flOk && Bridge.vpn(this)!=Rules.NONE)
            toast("已有 VPN 或状态未知，当前连接不会由自动化断开。");
        trialPlayer.cancel();testResult="";if(!AppWatchService.begin())toast("服务启动失败，请检查无障碍设置。");
        refresh();
    }
    private final Runnable monitor=new Runnable(){public void run(){refreshState();ui.postDelayed(this,750);}};
    @Override public void onResume(){super.onResume();AppWatchService.syncSettings();refresh();ui.removeCallbacks(monitor);ui.post(monitor);}
    @Override public void onPause(){ui.removeCallbacks(monitor);super.onPause();}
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
        catch(RuntimeException ex){toast("请在手机设置中搜索「无障碍」，找到随行自动化。");}
    }
    private void explainAccess(){
        new AlertDialog.Builder(this).setTitle("允许检测应用切换")
            .setMessage("请在系统无障碍设置里启用「随行自动化」。开始运行后，应用规则只用事件包名、页面类型、窗口编号、全屏标记和桌面焦点识别应用切换。其他规则可按时间、电量和解锁等事件触发。不会读取窗口内容、截图、代替你点击或保存使用记录。\n\n可随时在这里暂停，或在系统设置中关闭服务。")
            .setNegativeButton("暂不开启",null).setPositiveButton("前往设置",(d,w)->accessSettings()).show();
    }
    private void details(){
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
        catch(RuntimeException ignored){toast("请长按随行自动化图标，再打开应用信息。");}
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
        if(AppWatchService.running()) {toast("请先暂停全部规则，再单独测试。");return;}
        if(on && Bridge.vpn(this)!=Rules.NONE) {toast("已存在 VPN 或无法确认当前状态，请先检查连接。");return;}
        if(!Bridge.dispatch(this,on))toast("找不到 FlClash 开关，请检查是否已安装支持的版本。");
        else toast(on?"已发送连接指令，请检查 VPN 图标。":"已发送断开指令，请检查 VPN 图标。");
    }
    private void openFl(){
        Intent i=getPackageManager().getLaunchIntentForPackage(Foreground.FL);
        if(i==null) {toast("未找到 FlClash");return;}
        try{startActivity(i);}catch(RuntimeException ignored){toast("请从桌面打开 FlClash");}
    }
    String name(String p){
        if(p.equals("com.twitter.android"))return "X";
        if(p.equals("com.google.android.youtube"))return "YouTube";
        if(p.equals("com.android.vending"))return "Google Play 商店";
        try{return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(p,0)).toString();}
        catch(Exception ignore){return p;}
    }
    void pick(Set<String> initial,boolean single,Consumer<Set<String>> onSave){
        final LinkedHashSet<String> chosen=new LinkedHashSet<>(initial);
        new Thread(()->{
            final Map<String,String> all=new LinkedHashMap<>();
            if(!single)for(String p:Foreground.INITIAL)all.put(p,name(p));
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
                showPicker(all,chosen,single,onSave);
            });
        },"app-list").start();
    }
    private void showPicker(Map<String,String> all,LinkedHashSet<String> chosen,boolean single,Consumer<Set<String>> onSave){
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout panel=col();panel.setPadding(dp(17),dp(18),dp(17),dp(12));panel.setBackgroundColor(canvas);
        panel.setOnApplyWindowInsetsListener((v,win)->{
            Insets in=win.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(dp(17)+in.left,dp(16)+in.top,dp(17)+in.right,dp(10)+in.bottom);
            return WindowInsets.CONSUMED;
        });
        LinearLayout head=row();flex(head,label(single?"打开哪个应用":"选择应用",22,ink,true));
        head.addView(btn("取消",gray,ink,v->dialog.dismiss()));add(panel,head,0);
        EditText filter=new EditText(this);filter.setSingleLine();filter.setHint("搜索名称或包名");
        filter.setTextSize(16);filter.setImeOptions(EditorInfo.IME_ACTION_DONE);filter.setBackground(bg(paper,13));
        filter.setPadding(dp(14),dp(13),dp(14),dp(13));add(panel,filter,13);
        Button save=btn("保存选择（"+chosen.size()+"）",green,paper,v->{
            if(chosen.isEmpty()){toast("至少选择一个应用");return;}
            dialog.dismiss();onSave.accept(chosen);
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
            String pkg=visible.get(i);if(single){dialog.dismiss();onSave.accept(Collections.singleton(pkg));return;}
            if(!chosen.remove(pkg))chosen.add(pkg);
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
        panel.addView(lv,new LinearLayout.LayoutParams(-1,0,1));if(!single)add(panel,save,8);
        dialog.setContentView(panel);dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.getWindow().setDecorFitsSystemWindows(false);dialog.show();
        dialog.getWindow().setLayout(-1,-1);
    }
}
