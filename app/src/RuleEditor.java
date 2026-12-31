package local.suixing.flhelper;

import android.app.*;
import android.graphics.Insets;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.*;
import static local.suixing.flhelper.Macro.*;

final class RuleEditor {
    private final MainActivity a;
    private final Macro m;
    private final boolean fresh;
    private final Dialog dialog;
    private final ScrollView scroll;
    private final LinearLayout body;
    private final EditText name;
    private boolean modified;
    private final String initialName;

    RuleEditor(MainActivity a,Macro source,boolean fresh){
        this.a=a;this.fresh=fresh;m=fresh?source:MacroBackup.copy(source,false);
        initialName=m.title;
        dialog=new Dialog(a,android.R.style.Theme_Material_Light_NoActionBar){
            @Override public void onBackPressed(){discard();}
        };
        scroll=new ScrollView(a);body=a.col();name=new EditText(a);
    }
    void show(){
        LinearLayout root=a.col();root.setBackgroundColor(a.canvas);
        root.setOnApplyWindowInsetsListener((v,win)->{
            Insets i=win.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsets.CONSUMED;
        });
        LinearLayout bar=a.row();bar.setPadding(a.dp(14),a.dp(9),a.dp(14),a.dp(9));bar.setBackgroundColor(a.paper);
        bar.addView(a.btn("取消",a.gray,a.sub,v->discard()));a.gap(bar,10);
        TextView header=a.label(fresh?"新建规则":"编辑规则",18,a.ink,true);header.setGravity(Gravity.CENTER);
        a.flex(bar,header);a.gap(bar,10);bar.addView(a.btn("保存",a.green,a.paper,v->save(false)));
        a.add(root,bar,0);
        LinearLayout content=a.col();content.setPadding(a.dp(15),a.dp(16),a.dp(15),a.dp(32));
        content.setFocusableInTouchMode(true);
        name.setSingleLine();name.setTextSize(18);name.setHint("规则名称");name.setTextColor(a.ink);
        name.setHintTextColor(a.sub);name.setBackground(a.bg(a.paper,15));
        name.setPadding(a.dp(15),a.dp(14),a.dp(15),a.dp(14));
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});name.setText(m.title);
        a.add(content,name,0);a.add(content,body,0);
        scroll.addView(content);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        render();content.requestFocus();
        dialog.setContentView(root);
        dialog.getWindow().setDecorFitsSystemWindows(false);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();dialog.getWindow().setLayout(-1,-1);
    }
    private void discard(){
        if(!modified && Fields.text(name).equals(initialName)){dialog.dismiss();return;}
        new AlertDialog.Builder(a).setTitle("放弃本次修改？").setNegativeButton("继续编辑",null)
            .setPositiveButton("放弃",(d,i)->dialog.dismiss()).show();
    }
    private void save(boolean duplicate){
        m.title=Fields.text(name).trim();
        String problem=m.problem();
        if(problem!=null){a.toast(problem);return;}
        if(!m.app())m.apps.clear();
        Macro target=duplicate?MacroBackup.copy(m,true):m;
        if(duplicate)target.title=(m.title.length()>56?m.title.substring(0,56):m.title)+" 副本";
        try{MacroStore.save(a,target);}
        catch(IllegalArgumentException ex){a.toast("保存失败，请检查规则数量和大小。最多 200 条、共 2 MB。");return;}
        dialog.dismiss();a.saved();
        a.toast(duplicate?"已新建副本，默认关闭":!target.enabled?"已保存，规则当前关闭":
            !target.automatic()?"已保存，可直接点「运行」":AppWatchService.running()?"已保存并启用":"已保存，自动运行还需开启总开关");
    }
    private LinearLayout section(String heading,String detail){
        LinearLayout box=a.col();box.setBackground(a.bg(a.paper,19));
        box.setPadding(a.dp(15),a.dp(15),a.dp(15),a.dp(15));a.add(body,box,13);
        a.add(box,a.label(heading,17,a.ink,true),0);a.add(box,a.label(detail,13,a.sub,false),5);
        return box;
    }
    private void choice(LinearLayout p,String title,Runnable onClick){
        Button b=a.btn(title,a.gray,a.ink,v->onClick.run());b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        a.add(p,b,8);
    }
    private void changed(){
        int y=scroll.getScrollY();modified=true;render();scroll.post(()->scroll.scrollTo(0,y));
    }
    private void render(){
        body.removeAllViews();
        LinearLayout first=section("01   触发器","选中的任一事件发生时检查条件。");
        choice(first,m.triggers.isEmpty()?"＋ 选择触发器":m.when()+"    ›",this::triggers);
        if(m.app())choice(first,"应用组   "+a.summary(m.apps,4)+"    ›",()->a.pick(m.apps,false,pkgs->{
            m.apps.clear();m.apps.addAll(pkgs);changed();
        }));
        if(m.app() && m.apps.size()>1)a.add(first,a.label("在同一组应用之间直接切换，不重复触发。",13,a.sub,false),6);
        if(m.level())choice(first,"电量阈值   "+m.threshold+"%    ›",this::threshold);
        if(m.has(Trigger.TIME))choice(first,"每天   "+Macro.time(m.minute)+"    ›",()->time(m.minute,n->m.minute=n));
        if(m.has(Trigger.MANUAL))a.add(first,a.label("在规则卡片点「运行」即可手动触发，同样会检查条件。",13,a.sub,false),8);
        LinearLayout cond=section("02   条件","以下各项都满足才执行，可保留默认值。");
        choice(cond,"日期   "+m.days.title+"    ›",()->choose("日期",Days.values(),v->v.title,v->m.days=v));
        choice(cond,"电源   "+m.power.title+"    ›",()->choose("电源",Power.values(),v->v.title,v->m.power=v));
        Switch limit=new Switch(a);limit.setText("限制生效时段");limit.setTextSize(15);limit.setTextColor(a.ink);
        limit.setMinHeight(a.dp(46));limit.setChecked(m.limited);
        limit.setOnCheckedChangeListener((b,on)->{m.limited=on;changed();});a.add(cond,limit,5);
        if(m.limited){
            LinearLayout times=a.row();
            a.flex(times,a.btn("从 "+Macro.time(m.start),a.mint,a.green,v->time(m.start,n->m.start=n)));a.gap(times,6);
            a.flex(times,a.btn("到 "+(m.start>m.end?"次日 ":"")+Macro.time(m.end),a.mint,a.green,v->time(m.end,n->m.end=n)));
            a.add(cond,times,0);
        }
        choice(cond,m.guard.isEmpty()?"＋ 变量条件":"变量   "+m.guard+" = "+m.value+"    ›",this::guard);
        LinearLayout steps=section("03   执行动作   ·   "+m.steps.size()+"/64","依次执行。点任一步可以修改、插入、移动或移除。");
        int depth=0;
        for(int i=0;i<m.steps.size();i++){
            int index=i;Step s=m.steps.get(i);
            boolean branch=s.op==Op.IF||s.op==Op.ELSE||s.op==Op.END;
            if(s.op==Op.ELSE || s.op==Op.END)depth=Math.max(0,depth-1);
            LinearLayout row=a.row();
            row.setPadding(a.dp(9+Math.min(depth,4)*11),a.dp(10),a.dp(10),a.dp(10));
            row.setMinimumHeight(a.dp(48));row.setBackground(a.bg(branch?0xffefebff:a.gray,12));
            row.addView(a.label(String.format(Locale.ROOT,"%02d",i+1),13,branch?0xff594399:a.green,true));
            a.gap(row,10);a.flex(row,a.label(a.stepTitle(s),15,a.ink,branch));a.gap(row,6);row.addView(a.label("⋯",18,a.sub,true));
            row.setOnClickListener(v->stepMenu(index));a.add(steps,row,7);
            if(s.op==Op.IF||s.op==Op.ELSE)depth++;
        }
        a.add(steps,a.btn("＋ 添加动作",a.mint,a.green,v->insert(m.steps.size())),10);
        Switch enabled=new Switch(a);enabled.setText("保存后启用这条规则");enabled.setTextSize(15);
        enabled.setTextColor(a.ink);enabled.setMinHeight(a.dp(48));enabled.setChecked(m.enabled);
        enabled.setOnCheckedChangeListener((b,on)->{m.enabled=on;modified=true;});a.add(body,enabled,9);
        a.add(body,a.label("保存时会停止当前等待中的自定义任务。",13,a.sub,false),3);
        if(!fresh)a.add(body,a.btn("另存为关闭的副本",a.paper,a.green,v->save(true)),13);
    }
    private <T> void choose(String title,T[] options,Function<T,String> label,Consumer<T> apply){
        String[] names=new String[options.length];
        for(int i=0;i<options.length;i++)names[i]=label.apply(options[i]);
        new AlertDialog.Builder(a).setTitle(title).setItems(names,(d,i)->{apply.accept(options[i]);changed();})
            .setNegativeButton("取消",null).show();
    }
    private void time(int minute,IntConsumer save){
        new TimePickerDialog(a,(v,h,min)->{save.accept(h*60+min);changed();},minute/60,minute%60,true).show();
    }
    private void triggers(){
        Trigger[] types=Trigger.values();String[] titles=new String[types.length];boolean[] chosen=new boolean[types.length];
        for(int i=0;i<types.length;i++){titles[i]=types[i].title;chosen[i]=m.has(types[i]);}
        new AlertDialog.Builder(a).setTitle("选择触发器 · 可多选")
            .setMultiChoiceItems(titles,chosen,(d,index,on)->chosen[index]=on)
            .setNegativeButton("取消",null).setPositiveButton("确定",(d,w)->{
                m.triggers.clear();
                for(int i=0;i<types.length;i++)if(chosen[i])m.triggers.add(types[i]);
                changed();
            }).show();
    }
    private void threshold(){
        Fields f=new Fields(a,"电量阈值");
        EditText t=f.edit("电量百分比","1 至 100",String.valueOf(m.threshold),3,true);
        f.note("只在电量越过阈值时触发一次。");
        f.show("确定",()->{
            String s=Fields.text(t);
            if(!Macro.integer(s,1,100))return "请输入 1 至 100 的整数";
            m.threshold=Integer.parseInt(s);changed();return null;
        });
    }
    private void guard(){
        Fields f=new Fields(a,"变量条件");
        EditText k=f.edit("全局变量名","留空可以取消条件",m.guard,32,false);
        f.variablePicker(k,m,false);
        EditText v=f.edit("必须等于","填写要匹配的值",m.value,300,false);
        f.note("按文字完全匹配，变量不存在时不会触发。可在「设置」里管理变量。");
        f.show("确定",()->{
            String key=Fields.text(k).trim();
            if(!key.isEmpty()&&!Macro.validKey(key))return "请检查变量名，不能使用内置名称";
            m.guard=key;m.value=key.isEmpty()?"":Fields.text(v);changed();return null;
        });
    }
    private void stepMenu(int index){
        Step s=m.steps.get(index);
        ArrayList<String> items=new ArrayList<>();
        if(s.op!=Op.END && s.op!=Op.ELSE && s.op!=Op.STOP)items.add("编辑参数");
        if(index>0)items.add("上移");
        if(index+1<m.steps.size())items.add("下移");
        items.add("在前面插入");items.add("在后面插入");items.add("复制这一步");items.add("移除这一步");
        new AlertDialog.Builder(a).setTitle("第 "+(index+1)+" 步 · "+s.op.title)
            .setItems(items.toArray(new String[0]),(dialog,which)->{
                switch(items.get(which)){
                    case "编辑参数":editStep(s.copy(),step->{m.steps.set(index,step);changed();});return;
                    case "上移":Collections.swap(m.steps,index,index-1);break;
                    case "下移":Collections.swap(m.steps,index,index+1);break;
                    case "在前面插入":insert(index);return;
                    case "在后面插入":insert(index+1);return;
                    case "复制这一步":if(!room())return;m.steps.add(index+1,s.copy());break;
                    case "移除这一步":m.steps.remove(index);break;
                }
                changed();
            }).setNegativeButton("取消",null).show();
    }
    private boolean room(){if(m.steps.size()<64)return true;a.toast("每条规则最多 64 步");return false;}
    private void insert(int at){
        if(!room())return;
        Op[] ops=Op.values();String[] names=new String[ops.length];
        for(int i=0;i<ops.length;i++)names[i]=ops[i].title;
        new AlertDialog.Builder(a).setTitle("添加动作").setItems(names,(dialog,which)->{
            Step s=new Step(ops[which]);
            editStep(s,step->{
                m.steps.add(at,step);changed();
                if(at==m.steps.size()-1)scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
            });
        }).setNegativeButton("取消",null).show();
    }
    private void editStep(Step step,Consumer<Step> apply){
        Op op=step.op;
        if(op==Op.ELSE || op==Op.END || op==Op.STOP){apply.accept(step);return;}
        if(op==Op.OPEN){
            Set<String> initial=new LinkedHashSet<>();
            if(!step.a.isEmpty())initial.add(step.a);
            a.pick(initial,true,chosen->{step.a=chosen.iterator().next();apply.accept(step);});return;
        }
        Fields f=new Fields(a,op.title);
        boolean pair=op==Op.IF||op==Op.SET||op==Op.ADD;
        boolean number=op==Op.WAIT||op==Op.VOLUME;
        String title=pair?"全局变量名":op==Op.WAIT?"等待秒数":op==Op.VOLUME?"媒体音量百分比":"显示内容";
        String hint=pair?"例如 观看次数":op==Op.WAIT?"1 至 3600":op==Op.VOLUME?"0 至 100":"例如 现在是 {{时间}}";
        EditText first=f.edit(title,hint,step.a,pair?32:number?4:300,number);
        if(!number)f.variablePicker(first,m,!pair);
        EditText second=pair?f.edit(op==Op.IF?"等于":op==Op.ADD?"增减量":"设为",
            op==Op.ADD?"例如 1 或 -1":"输入值或引用变量",step.b,op==Op.ADD?11:300,op==Op.ADD):null;
        if(second!=null && op!=Op.ADD)f.variablePicker(second,m,true);
        if(op==Op.IF)f.note("在本步之后添加要执行的动作，按需加「否则」，最后加「结束如果」。可嵌套使用。");
        if(op==Op.ADD)f.note("没有这个变量时从 0 开始。已有值需要是整数。");
        if(op==Op.VOLUME)f.note("会改变当前媒体音量，离开后不会自动恢复。");
        if(op==Op.WAIT)f.note("等待期间可在设置中停止任务。暂停、修改规则或服务重启会取消等待。");
        if(!number && op!=Op.ADD)f.note("可用 {{时间}}、{{电量}}、{{规则}} 或 {{变量名}}。未定义的引用会让任务停止。");
        f.show("确定",()->{
            step.a=number||pair?Fields.text(first).trim():Fields.text(first);
            if(second!=null)step.b=Fields.text(second);
            String problem=step.problem();
            if(problem!=null)return problem;
            apply.accept(step);return null;
        });
    }
}
