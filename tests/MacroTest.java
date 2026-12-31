package local.suixing.flhelper;

import java.util.*;
import static local.suixing.flhelper.Macro.*;
import static local.suixing.flhelper.Macro.Op.*;

public final class MacroTest {
    static int checks;
    static void check(boolean ok,String msg){
        checks++;if(!ok)throw new AssertionError(msg);
    }
    static void reject(Runnable task,String msg){
        try{task.run();}catch(IllegalArgumentException expected){checks++;return;}
        throw new AssertionError(msg);
    }
    static Macro manual(Step... steps){
        Macro m=new Macro();m.title="手动";m.triggers.add(Trigger.MANUAL);Collections.addAll(m.steps,steps);return m;
    }
    static List<String> replay(Macro m,Map<String,String> vars){
        check(m.problem()==null,"invalid "+m.problem());
        List<String> effects=new ArrayList<>();Cursor c=new Cursor(m);Step s;
        while((s=c.next(vars))!=null)effects.add(s.op+" "+s.a);
        return effects;
    }
    static void logic(){
        Map<String,String> v=new TreeMap<>();
        Macro m=manual(new Step(SET,"名字","甲$1\\乙"),new Step(ADD,"n","-3"),new Step(WAIT,"1",""),
            new Step(IF,"n","-2"),new Step(TOAST,"{{名字}}--{{n}}",""),new Step(ELSE),
            new Step(NOTICE,"不应该出现",""),new Step(END),new Step(STOP),new Step(ADD,"n","50"));
        check(m.problem()==null,"wait program");
        Cursor c=new Cursor(m);
        check(c.next(v).op==SET && "甲$1\\乙".equals(v.get("名字")),"set string");
        check(c.next(v).b.equals("-3"),"default to zero");
        check(c.next(v).op==WAIT && !v.containsKey("时间"),"pause boundary");
        v.put("n","-2");v=new TreeMap<>(v);
        check(c.next(v).a.equals("甲$1\\乙---2"),"read new values after wait");
        check(c.next(v)==null && v.get("n").equals("-2") && c.next(v)==null,"stop and skip else");
        Macro nested=manual(new Step(IF,"x","1"),new Step(IF,"y","2"),new Step(TOAST,"both",""),
            new Step(ELSE),new Step(TOAST,"one",""),new Step(END),new Step(ELSE),new Step(TOAST,"none",""),new Step(END));
        for(int x=0;x<2;x++)for(int y=0;y<3;y++){
            v.put("x",""+x);v.put("y",""+y);
            check(replay(nested,v).equals(Collections.singletonList("TOAST "+(x==0?"none":y==2?"both":"one"))),"nested conditions");
        }
        v.clear();
        for(int i=1;i<=11;i++){
            List<String> events=replay(preset(6),v);
            check(v.get("观看次数").equals(""+(i%5)),"counter reset");
            check(events.get(1).startsWith(i%5==0?"NOTICE":"TOAST"),"fifth notification");
        }
        Map<String,String> shared=v;
        Macro demo=preset(7);shared.put("时间","08:30");
        check(!demo.automatic() && demo.has(Trigger.MANUAL),"manual must work without service");
        for(int i=1;i<=3;i++){
            List<String> effects=replay(demo,shared);
            check(effects.get(1).equals("WAIT 2") && effects.get(2).startsWith("TOAST "),"manual demo order");
            check(shared.get("演示次数").equals(""+(i%3)),"manual demo counter");
        }
        demo.triggers.add(Trigger.UNLOCK);
        check(demo.automatic() && demo.has(Trigger.MANUAL),"mixed trigger");
        reject(()->expand("{{尚未赋值}}",shared),"undefined variable");
        shared.put("n","oops");
        reject(()->replay(manual(new Step(ADD,"n","1")),shared),"invalid integer");
        shared.put("n",Long.toString(Long.MAX_VALUE));
        reject(()->replay(manual(new Step(ADD,"n","1")),shared),"overflow");
        check(("" + Long.MAX_VALUE).equals(shared.get("n")),"overflow changed variable");
        check(new Step(SET,"时间","x").problem()!=null && !validKey("电量") && !validKey("规则"),"builtins are immutable");
        check(validKey("次数_01") && !validKey("var space"),"variable naming");
        check(manual(new Step(END)).problem()!=null,"unmatched end");
        check(manual(new Step(IF,"x","0")).problem()!=null,"missing end");
        check(manual(new Step(IF,"x","0"),new Step(ELSE),new Step(ELSE),new Step(END)).problem()!=null,"extra else");
        check(manual(new Step(WAIT,"0","")).problem()!=null && manual(new Step(WAIT,"3601","")).problem()!=null,"wait bounds");
        check(manual(new Step(VOLUME,"101","")).problem()!=null,"volume bounds");
        check(manual(new Step(OPEN,"local.suixing.flhelper","")).problem()!=null,"self launch");
        check(manual(new Step(OPEN,"file:///a","")).problem()!=null,"invalid package");
        m=preset(2);m.steps.add(new Step(OPEN,"com.google.android.youtube",""));
        check(m.problem()!=null,"trigger loop");
        check(preset(5).problem()!=null,"select app first");
        m=preset(5);m.steps.get(1).a="org.example.app";
        check(m.problem()==null && m.battery(45,45,1,0),"unplug template");
        m=manual();for(int n=0;n<64;n++)m.steps.add(new Step(STOP));
        check(m.problem()==null,"64 steps");
        m.steps.add(new Step(STOP));check(m.problem()!=null,"65 steps");
    }
    static void conditions(){
        Map<String,String> v=new HashMap<>();Macro m=preset(2);
        for(int minute=0;minute<1440;minute++)
            check(m.matches(Calendar.MONDAY,minute,-1,v)==(minute>=1320||minute<420),"overnight "+minute);
        m.start=360;m.end=420;
        check(m.matches(Calendar.MONDAY,360,-1,v)&& !m.matches(Calendar.TUESDAY,420,-1,v),"hour boundaries");
        m=preset(3);
        check(!m.matches(Calendar.SUNDAY,900,-1,v) && m.matches(Calendar.MONDAY,900,-1,v),"weekdays");
        m.days=Days.WEEKEND;m.guard="开关";m.value="开启";
        check(!m.matches(Calendar.SATURDAY,900,-1,v),"missing guard");
        v.put("开关","开启");check(m.matches(Calendar.SATURDAY,900,-1,v),"guard");
        m.limited=true;check(m.problem()!=null,"impossible schedule");
        m=preset(1);check(!m.battery(-1,91,-1,1),"sticky high");
        check(m.battery(79,81,1,1) && !m.battery(80,81,1,1) && !m.battery(81,80,1,1),"upper crossing");
        check(!m.matches(1,500,-1,v) && m.matches(1,500,1,v),"requires power");
        m=preset(4);check(m.battery(21,20,0,0) && !m.battery(20,19,0,0),"lower crossing");
        m.triggers.add(Trigger.PLUG);m.power=Power.ANY;
        check(m.battery(55,55,0,1) && !m.battery(55,55,-1,1),"plug edge");
        check(m.battery(21,19,0,0),"OR triggers");
    }
    static void files(){
        MacroBackup b=new MacroBackup();b.selected.add("com.example.first");b.selected.add("com.example.second");
        b.vpn=true;b.delay=200;b.withVariables=true;b.variables.put("备注","hello=你\\好\n#第二行:$");
        for(int n:new int[]{1,2,3,4,6})b.rules.add(preset(n));
        Macro m=manual(new Step(NOTICE,"{{备注}}\n{{规则}}",""));
        m.title="手动：备份😀";m.guard="值";m.value=" \n:$";m.enabled=false;
        m.triggers.add(Trigger.UNLOCK);b.rules.add(m);
        String raw=b.encode();MacroBackup read=MacroBackup.decode(raw,false);
        check(read.variables.equals(b.variables) && b.selected.equals(read.selected) && read.vpn && read.delay==200,"restore variables and VPN");
        check(read.rules.size()==6 && read.rules.get(5).value.equals(m.value),"Unicode guard");
        for(int i=0;i<b.rules.size();i++){
            Macro a=b.rules.get(i),r=read.rules.get(i);
            check(a.id.equals(r.id) && a.enabled==r.enabled && a.title.equals(r.title) && a.when().equals(r.when())
                && a.apps.equals(r.apps) && a.constraints().equals(r.constraints()),"restore metadata");
            for(int j=0;j<a.steps.size();j++)check(a.steps.get(j).label().equals(r.steps.get(j).label()),"step order");
        }
        MacroBackup imported=MacroBackup.decode(raw,true);
        MacroBackup local=new MacroBackup();
        local.vpn=true;local.selected.add("com.example.home");local.withVariables=true;
        local.variables.put("本机","保留");local.rules.add(preset(2));
        MacroBackup defaults=local.mergedWith(imported,false,false);
        check(defaults.vpn && defaults.delay==500 && defaults.selected.equals(local.selected),"VPN unchanged by default");
        check(defaults.variables.equals(local.variables) && defaults.rules.size()==7,"only append macros");
        check(defaults.rules.get(0).id.equals(local.rules.get(0).id) && defaults.rules.get(0).enabled,"preserve existing rules");
        imported.variables.put("本机","不会覆盖");
        MacroBackup optIn=local.mergedWith(imported,true,true);
        check(!optIn.vpn && optIn.delay==200 && optIn.selected.equals(b.selected),"VPN import stays disabled");
        check(optIn.variables.get("本机").equals("保留") && optIn.variables.get("备注").equals(b.variables.get("备注")),"skip existing keys");
        check(local.variables.size()==1 && local.vpn && local.rules.size()==1,"preview cannot mutate local data");
        check(MacroBackup.decode(optIn.encode(),false).rules.size()==7,"re-export after merge");
        MacroBackup tooMany=new MacroBackup();
        for(int j=0;j<256;j++)tooMany.variables.put("键"+j,"x");
        reject(()->tooMany.mergedWith(imported,false,true),"abort overflowing variable merge");
        check(tooMany.variables.size()==256 && tooMany.rules.isEmpty(),"failed merge is atomic");
        for(int i=0;i<b.rules.size();i++){
            Macro add=imported.rules.get(i);
            check(!add.enabled && !add.id.equals(b.rules.get(i).id),"import must be inert");
        }
        Macro edit=MacroBackup.copy(m,false);edit.steps.get(0).a="mutated";
        check(edit.id.equals(m.id) && !edit.steps.get(0).a.equals(m.steps.get(0).a),"cancel isolation");
        Macro clone=MacroBackup.copy(b.rules.get(0),true);
        check(!clone.enabled && !clone.id.equals(b.rules.get(0).id),"duplicate");
        reject(()->MacroBackup.decode(raw+"x",true),"corruption");
        reject(()->MacroBackup.decode(raw.substring(0,raw.length()/2),true),"truncation");
        reject(()->MacroBackup.decode("SUIXING/2 1\nhello",true),"bad format");
        reject(()->MacroBackup.decode(new String(new char[MacroBackup.MAX+1]),true),"size limit");
        b.withVariables=false;check(MacroBackup.decode(b.encode(),true).variables.isEmpty(),"omitted variables");
        b.rules.clear();for(int i=0;i<201;i++)b.rules.add(preset(1));
        reject(b::encode,"rule limit");
    }
    public static void main(String[] args){
        logic();conditions();files();
        System.out.println("PASS: "+checks+" automation checks including 1,440 time samples, task flow, variables and imports");
    }
}
