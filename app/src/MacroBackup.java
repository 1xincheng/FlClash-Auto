package local.suixing.flhelper;

import java.io.*;
import java.util.*;
import java.util.zip.CRC32;
import static java.nio.charset.StandardCharsets.UTF_8;

// UTF-8 data format, no object deserialization or scripts. CRC detects accidental corruption.
final class MacroBackup {
    static final int MAX=2*1024*1024;
    final List<Macro> rules=new ArrayList<>();
    final Map<String,String> variables=new TreeMap<>();
    final Set<String> selected=new LinkedHashSet<>();
    int delay=500;
    boolean vpn,withVariables;
    static void require(boolean ok){if(!ok)throw new IllegalArgumentException("文件不完整、格式不兼容或超过限制");}
    static String field(Properties p,String k){String s=p.getProperty(k);require(s!=null);return s;}
    static int number(Properties p,String k,int max){int i=Integer.parseInt(field(p,k));require(i>=0 && i<=max);return i;}
    static boolean flag(Properties p,String k){String s=field(p,k);require(s.equals("true")||s.equals("false"));return Boolean.parseBoolean(s);}
    static void packages(String s,Set<String> dest){
        if(s.isEmpty())return;
        for(String name:s.split(",",1001)){require(Macro.validPackage(name));dest.add(name);require(dest.size()<=1000);}
    }
    static void put(Properties p,String k,Object value){p.setProperty(k,String.valueOf(value));}
    static void writeRule(Properties p,String k,Macro m){
        require(m.problem()==null);
        put(p,k+"id",m.id);put(p,k+"title",m.title);put(p,k+"enabled",m.enabled);
        ArrayList<String> events=new ArrayList<>();for(Macro.Trigger t:m.triggers)events.add(t.name());
        put(p,k+"events",String.join(",",events));put(p,k+"apps",String.join(",",m.apps));
        put(p,k+"power",m.power.name());put(p,k+"days",m.days.name());put(p,k+"limited",m.limited);
        put(p,k+"start",m.start);put(p,k+"end",m.end);put(p,k+"minute",m.minute);
        put(p,k+"threshold",m.threshold);put(p,k+"guard",m.guard);put(p,k+"value",m.value);
        put(p,k+"count",m.steps.size());
        int n=0;
        for(Macro.Step s:m.steps){
            String key=k+"step."+(n++)+".";
            put(p,key+"op",s.op.name());put(p,key+"a",s.a);put(p,key+"b",s.b);
        }
    }
    static Macro readRule(Properties p,String k,boolean copy){
        String id=UUID.fromString(field(p,k+"id")).toString();
        Macro m=copy?new Macro():new Macro(id);
        m.title=field(p,k+"title");m.enabled=flag(p,k+"enabled") && !copy;
        for(String event:field(p,k+"events").split(",",Macro.Trigger.values().length+1))m.triggers.add(Macro.Trigger.valueOf(event));
        packages(field(p,k+"apps"),m.apps);
        m.power=Macro.Power.valueOf(field(p,k+"power"));m.days=Macro.Days.valueOf(field(p,k+"days"));
        m.limited=flag(p,k+"limited");m.start=number(p,k+"start",1439);m.end=number(p,k+"end",1439);
        m.minute=number(p,k+"minute",1439);m.threshold=number(p,k+"threshold",100);
        m.guard=field(p,k+"guard");m.value=field(p,k+"value");
        int count=number(p,k+"count",64);
        for(int i=0;i<count;i++){
            String key=k+"step."+i+".";
            m.steps.add(new Macro.Step(Macro.Op.valueOf(field(p,key+"op")),field(p,key+"a"),field(p,key+"b")));
        }
        require(m.problem()==null);return m;
    }
    static Macro copy(Macro m,boolean fresh){
        Properties p=new Properties();writeRule(p,"",m);return readRule(p,"",fresh);
    }
    // Plan an additive import before touching preferences. Never silently
    // replace a local value or activate a rule downloaded from another device.
    MacroBackup mergedWith(MacroBackup incoming,boolean replaceVpn,boolean addVariables){
        MacroBackup merged=new MacroBackup();
        require(rules.size()+incoming.rules.size()<=200);
        merged.rules.addAll(rules);
        for(Macro rule:incoming.rules)merged.rules.add(copy(rule,true));
        merged.withVariables=true;
        merged.variables.putAll(variables);
        if(addVariables && incoming.withVariables)for(Map.Entry<String,String> var:incoming.variables.entrySet())
            merged.variables.putIfAbsent(var.getKey(),var.getValue());
        require(merged.variables.size()<=256);
        boolean useVpn=replaceVpn && !incoming.selected.isEmpty();
        merged.selected.addAll(useVpn?incoming.selected:selected);
        merged.delay=useVpn?incoming.delay:delay;
        merged.vpn=!useVpn && vpn;
        return merged;
    }
    static String crc(byte[] data){CRC32 c=new CRC32();c.update(data);return Long.toHexString(c.getValue());}
    String encode(){
        require(rules.size()<=200 && variables.size()<=256 && Rules.Delay.fromMs(delay).ms==delay);
        require(selected.size()<=1000 && (!vpn || !selected.isEmpty()));
        for(String pkg:selected)require(Macro.validPackage(pkg));
        Properties p=new Properties();
        put(p,"version",1);put(p,"count",rules.size());put(p,"vpn",vpn);
        put(p,"delay",delay);put(p,"selected",String.join(",",selected));
        put(p,"withVariables",withVariables);
        if(withVariables)for(Map.Entry<String,String> v:variables.entrySet()){
            require(Macro.validKey(v.getKey()) && v.getValue().length()<=512);
            put(p,"var."+v.getKey(),v.getValue());
        }
        for(int i=0;i<rules.size();i++)writeRule(p,"rule."+i+".",rules.get(i));
        StringWriter w=new StringWriter();
        try{p.store(w,null);}catch(IOException ex){throw new IllegalStateException(ex);}
        String body=w.toString();
        String result="SUIXING/1 "+crc(body.getBytes(UTF_8))+"\n"+body;
        require(result.getBytes(UTF_8).length<=MAX);
        return result;
    }
    static MacroBackup decode(String data,boolean imported){
        require(data.getBytes(UTF_8).length<=MAX);
        int pos=data.indexOf('\n');require(pos>0 && pos<40);
        String body=data.substring(pos+1);
        require(data.substring(0,pos).equals("SUIXING/1 "+crc(body.getBytes(UTF_8))));
        Properties p=new Properties();
        try{p.load(new StringReader(body));}catch(IOException ex){throw new IllegalArgumentException(ex);}
        require("1".equals(field(p,"version")));
        MacroBackup bag=new MacroBackup();
        bag.vpn=flag(p,"vpn");bag.delay=number(p,"delay",2000);
        require(Rules.Delay.fromMs(bag.delay).ms==bag.delay);
        packages(field(p,"selected"),bag.selected);
        require(!bag.vpn || !bag.selected.isEmpty());
        bag.withVariables=flag(p,"withVariables");
        int count=number(p,"count",200);
        HashSet<String> ids=new HashSet<>();
        for(int i=0;i<count;i++){
            Macro m=readRule(p,"rule."+i+".",imported);
            require(ids.add(m.id));bag.rules.add(m);
        }
        if(bag.withVariables)for(String k:p.stringPropertyNames())if(k.startsWith("var.")){
            String var=k.substring(4),value=field(p,k);
            require(Macro.validKey(var) && value.length()<=512 && bag.variables.size()<256);
            bag.variables.put(var,value);
        }
        return bag;
    }
}
