package local.suixing.flhelper;

import java.util.*;
import java.util.regex.*;

// Plain Java so trigger and condition behavior can be replayed without Android.
final class Macro {
    enum Trigger {
        ENTER("打开应用"), LEAVE("离开应用"), UNLOCK("解锁手机"),
        PLUG("接上电源"), UNPLUG("拔掉电源"), HIGH("电量升至"), LOW("电量降至"), TIME("每天定时"), MANUAL("手动运行");
        final String title;
        Trigger(String title){this.title=title;}
        boolean app(){return this==ENTER || this==LEAVE;}
        boolean level(){return this==HIGH || this==LOW;}
    }
    enum Power { ANY("不限"), YES("已接电源"), NO("未接电源");
        final String title; Power(String title){this.title=title;} }
    enum Days { ANY("每天"), WEEK("周一至周五"), WEEKEND("周六、周日");
        final String title; Days(String title){this.title=title;} }
    final String id;
    String title="",guard="",value="";
    final EnumSet<Trigger> triggers=EnumSet.noneOf(Trigger.class);
    final List<Step> steps=new ArrayList<>();
    boolean has(Trigger t){return triggers.contains(t);}
    boolean automatic(){return triggers.size()>(has(Trigger.MANUAL)?1:0);}
    boolean app(){return has(Trigger.ENTER)||has(Trigger.LEAVE);}
    boolean level(){return has(Trigger.HIGH)||has(Trigger.LOW);}
    Power power=Power.ANY;
    Days days=Days.ANY;
    final Set<String> apps=new LinkedHashSet<>();
    boolean enabled=true,limited=false;
    int threshold=80,minute=9*60,start=22*60,end=7*60;
    Macro(){this(UUID.randomUUID().toString());}
    Macro(String id){this.id=id;}
    static String time(int m){return String.format(Locale.ROOT,"%02d:%02d",m/60,m%60);}
    String when(){
        ArrayList<String> items=new ArrayList<>();
        for(Trigger t:triggers)items.add(t==Trigger.TIME?"每天 "+time(minute):t.title+(t.level()?" "+threshold+"%":""));
        return String.join(" 或 ",items);
    }
    String constraints(){
        ArrayList<String> s=new ArrayList<>();
        if(days!=Days.ANY)s.add(days.title);
        if(limited)s.add(time(start)+"–"+time(end)+(start>end?" 次日":""));
        if(power!=Power.ANY)s.add(power.title);
        if(!guard.isEmpty())s.add(guard+" = "+value);
        return String.join(" · ",s);
    }
    boolean matches(int day,int current,int plugged,Map<String,String> vars){
        if(!guard.isEmpty() && !value.equals(vars.get(guard)))return false;
        boolean weekend=day==Calendar.SATURDAY || day==Calendar.SUNDAY;
        if((days==Days.WEEK && weekend)||(days==Days.WEEKEND && !weekend))return false;
        if((power==Power.YES && plugged!=1)||(power==Power.NO && plugged!=0))return false;
        return !limited || (start<end ? current>=start && current<end :
                start>end && (current>=start || current<end));
    }
    boolean battery(int last,int level,int previousPower,int plugged){
        if(has(Trigger.PLUG) && previousPower==0 && plugged==1)return true;
        if(has(Trigger.UNPLUG) && previousPower==1 && plugged==0)return true;
        if(last<0 || level<0)return false;
        return (has(Trigger.HIGH) && last<threshold && level>=threshold) ||
            (has(Trigger.LOW) && last>threshold && level<=threshold);
    }
    enum Op {
        NOTICE("发送通知"), TOAST("屏幕短提示"), WAIT("等待"), VOLUME("设置媒体音量"),
        OPEN("打开应用"), SET("设置变量"), ADD("变量加减"), IF("如果变量等于"),
        ELSE("否则"), END("结束如果"), STOP("结束本次任务");
        final String title;Op(String t){title=t;}
    }
    static final class Step {
        final Op op;
        String a,b;
        Step(Op op,String a,String b){this.op=op;this.a=a;this.b=b;}
        Step(Op op){this(op,"","");}
        Step copy(){return new Step(op,a,b);}
        String label(){
            switch(op){
                case NOTICE:case TOAST:return op.title+" · "+a;
                case WAIT:return "等待 "+a+" 秒";
                case VOLUME:return "媒体音量 "+a+"%";
                case OPEN:return "打开 "+a;
                case SET:return a+" = "+b;
                case ADD:return a+" 加上 "+b;
                case IF:return "如果 "+a+" 等于 "+b;
                default:return op.title;
            }
        }
        String problem(){
            if(a.length()>300 || b.length()>300)return "动作参数过长";
            switch(op){
                case NOTICE:case TOAST:if(a.trim().isEmpty())return "请填写提醒内容";break;
                case WAIT:if(!integer(a,1,3600))return "等待时间为 1 到 3600 秒";break;
                case VOLUME:if(!integer(a,0,100))return "音量为 0 到 100";break;
                case OPEN:if(!validPackage(a) || a.equals("local.suixing.flhelper"))return "请选择目标应用";break;
                case IF:case ADD:case SET:
                    if(!validKey(a))return "变量名限 32 个中英文、数字或下划线，不能使用内置名称";
                    if(op==Op.ADD && !integer(b,-1000000000,1000000000))return "增减量请填写整数，可用负数";
                    break;
                default:break;
            }
            return null;
        }
    }
    static boolean validPackage(String p){return p!=null && p.length()<=255 && p.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+");}
    static boolean integer(String s,int low,int high){
        try{int v=Integer.parseInt(s);return v>=low && v<=high;}catch(NumberFormatException ex){return false;}
    }
    static boolean validKey(String k){
        return k!=null && k.matches("[\\p{L}\\p{N}_]{1,32}") && !k.equals("时间") && !k.equals("电量") && !k.equals("规则");
    }
    String problem(){
        if(title.trim().isEmpty() || title.length()>60)return "规则名称请填写 1 到 60 个字";
        if(triggers.isEmpty())return "请选择触发器";
        if(app() && apps.isEmpty())return "请选择要触发的应用";
        if(apps.size()>1000)return "选择的应用太多";
        for(String p:apps)if(!validPackage(p))return "应用包名不正确";
        if(threshold<1 || threshold>100 || start<0 || start>1439 || end<0 || end>1439 || minute<0 || minute>1439)return "请检查电量或时间";
        if(limited && start==end)return "时段的起止时间需要不同";
        if((!guard.isEmpty() && !validKey(guard)) || value.length()>300)return "请检查变量条件";
        if(triggers.size()==1){
            if(has(Trigger.TIME) && limited && !(start<end?minute>=start && minute<end:minute>=start || minute<end))return "定时时间不在所选时段内";
            if((has(Trigger.PLUG) && power==Power.NO)||(has(Trigger.UNPLUG) && power==Power.YES))return "触发器与电源条件冲突";
        }
        if(steps.isEmpty() || steps.size()>64)return "请设置 1 到 64 步动作";
        ArrayDeque<Boolean> branches=new ArrayDeque<>();
        for(int i=0;i<steps.size();i++){
            Step s=steps.get(i);
            String error=s.problem();
            if(error!=null)return "第 "+(i+1)+" 步 · "+error;
            if(s.op==Op.OPEN && app() && apps.contains(s.a))return "请避免自动打开触发应用本身";
            if(s.op==Op.IF)branches.push(false);
            if(s.op==Op.ELSE){
                if(branches.isEmpty() || branches.pop())return "请检查第 "+(i+1)+" 步「否则」的位置";
                branches.push(true);
            }
            if(s.op==Op.END){if(branches.isEmpty())return "多余的「结束如果」";branches.pop();}
        }
        return branches.isEmpty()?null:"请添加「结束如果」闭合条件分支";
    }
    private static final Pattern TOKEN=Pattern.compile("\\{\\{([\\p{L}\\p{N}_]{1,32})\\}\\}");
    static String expand(String s,Map<String,String> vars){
        Matcher match=TOKEN.matcher(s);StringBuffer result=new StringBuffer();
        while(match.find()){
            String key=match.group(1);
            if(!vars.containsKey(key))throw new IllegalArgumentException("未定义变量 "+key);
            match.appendReplacement(result,Matcher.quoteReplacement(vars.get(key)));
            if(result.length()>2048)throw new IllegalArgumentException("展开内容过长");
        }
        match.appendTail(result);
        if(result.length()>2048)throw new IllegalArgumentException("展开内容过长");
        return result.toString();
    }
    // Walk validated, bounded action lists. Android handles the side effects.
    static final class Cursor {
        final Macro macro;
        int index;
        private final ArrayDeque<Boolean> path=new ArrayDeque<>();
        Cursor(Macro m){macro=m;}
        Step next(Map<String,String> vars){
            while(index<macro.steps.size()){
                Step step=macro.steps.get(index++);
                boolean active=path.isEmpty() || path.peek();
                if(step.op==Op.IF){
                    path.push(active && vars.containsKey(step.a) && vars.get(step.a).equals(expand(step.b,vars)));
                    continue;
                }
                if(step.op==Op.ELSE){boolean prior=path.pop();path.push(!prior && (path.isEmpty()||path.peek()));continue;}
                if(step.op==Op.END){path.pop();continue;}
                if(!active)continue;
                if(step.op==Op.STOP){index=macro.steps.size();return null;}
                Step result=step.copy();
                if(step.op==Op.NOTICE || step.op==Op.TOAST)result.a=expand(step.a,vars);
                if(step.op==Op.SET || step.op==Op.ADD){
                    String val;
                    if(step.op==Op.SET)val=expand(step.b,vars);
                    else try{
                        long n=Long.parseLong(vars.getOrDefault(step.a,"0"));
                        val=Long.toString(Math.addExact(n,Long.parseLong(step.b)));
                    }catch(ArithmeticException | NumberFormatException bad){throw new IllegalArgumentException("变量 "+step.a+" 需要有效整数");}
                    if(val.length()>512)throw new IllegalArgumentException("变量值超过 512 字");
                    if(!vars.containsKey(step.a) && vars.size()>=259)throw new IllegalArgumentException("变量最多 256 个");
                    vars.put(step.a,val);result.b=val;
                }
                return result;
            }
            return null;
        }
    }
    static Macro preset(int which){
        Macro m=new Macro();
        switch(which){
            case 1:
                m.title="充电到 80%";m.triggers.add(Trigger.HIGH);m.power=Power.YES;
                m.steps.add(new Step(Op.NOTICE,"电量已达 {{电量}}%，可以拔掉充电器了。",""));break;
            case 2:
                m.title="夜间轻声播放";m.limited=true;m.triggers.add(Trigger.ENTER);
                m.apps.add("com.google.android.youtube");m.apps.add("com.spotify.music");
                m.steps.add(new Step(Op.VOLUME,"20",""));break;
            case 3:
                m.title="工作日休息提醒";m.triggers.add(Trigger.TIME);m.minute=15*60;m.days=Days.WEEK;
                m.steps.add(new Step(Op.NOTICE,"{{时间}} 了，起身走走，看看远处。",""));break;
            case 4:
                m.title="低电量提示";m.triggers.add(Trigger.LOW);m.threshold=20;m.power=Power.NO;
                m.steps.add(new Step(Op.NOTICE,"电量剩下 {{电量}}%，记得充电。",""));break;
            case 5:
                m.title="拔线后打开应用";m.triggers.add(Trigger.UNPLUG);
                m.steps.add(new Step(Op.WAIT,"2",""));m.steps.add(new Step(Op.OPEN));break;
            case 6:
                m.title="YouTube 打开计数";m.triggers.add(Trigger.ENTER);m.apps.add("com.google.android.youtube");
                m.steps.add(new Step(Op.ADD,"观看次数","1"));
                m.steps.add(new Step(Op.IF,"观看次数","5"));
                m.steps.add(new Step(Op.NOTICE,"已经打开了 5 次 YouTube，休息一下吧。",""));
                m.steps.add(new Step(Op.SET,"观看次数","0"));
                m.steps.add(new Step(Op.ELSE));m.steps.add(new Step(Op.TOAST,"本轮打开 {{观看次数}} 次",""));
                m.steps.add(new Step(Op.END));break;
            case 7:
                m.title="两秒计数器";m.triggers.add(Trigger.MANUAL);
                m.steps.add(new Step(Op.ADD,"演示次数","1"));
                m.steps.add(new Step(Op.WAIT,"2",""));
                m.steps.add(new Step(Op.IF,"演示次数","3"));
                m.steps.add(new Step(Op.TOAST,"已完成三次，计数归零",""));
                m.steps.add(new Step(Op.SET,"演示次数","0"));
                m.steps.add(new Step(Op.ELSE));
                m.steps.add(new Step(Op.TOAST,"第 {{演示次数}} 次 · 现在是 {{时间}}",""));
                m.steps.add(new Step(Op.END));break;
            default:m.triggers.add(Trigger.ENTER);
        }
        return m;
    }
}
