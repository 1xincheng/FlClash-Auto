package local.suixing.flhelper;

import android.content.*;
import java.util.*;

// Keep "rules"/"selected" and "exit_delay_ms" as the VPN rule's source of
// truth. Upgrades from 1.x need no destructive migration or permission reset.
final class MacroStore {
    private static final String DATA="automation.v2",VAR="uservar.";
    static boolean vpn(Context c){
        SharedPreferences p=Bridge.prefs(c);
        if(p.contains("vpn_enabled"))return p.getBoolean("vpn_enabled",false);
        return p.contains("selected") || p.contains("exit_delay_ms") || Bridge.supported(c);
    }
    static void vpn(Context c,boolean enabled){
        Bridge.prefs(c).edit().putBoolean("vpn_enabled",enabled).apply();
    }
    static List<Macro> load(Context c){
        String raw=Bridge.prefs(c).getString(DATA,"");
        return raw.isEmpty()?new ArrayList<>():MacroBackup.decode(raw,false).rules;
    }
    private static String data(List<Macro> list){
        MacroBackup b=new MacroBackup();b.rules.addAll(list);return b.encode();
    }
    static void save(Context c,Macro m){
        List<Macro> list=load(c);
        int found=-1;
        for(int i=0;i<list.size();i++)if(list.get(i).id.equals(m.id)){found=i;break;}
        if(found<0)list.add(0,m);else list.set(found,m);
        Bridge.prefs(c).edit().putString(DATA,data(list)).apply();
    }
    static void remove(Context c,String id){
        List<Macro> list=load(c);list.removeIf(m->m.id.equals(id));
        Bridge.prefs(c).edit().putString(DATA,data(list)).apply();
    }
    static Map<String,String> variables(Context c){
        Map<String,String> out=new TreeMap<>();
        for(Map.Entry<String,?> e:Bridge.prefs(c).getAll().entrySet())
            if(e.getKey().startsWith(VAR) && e.getValue() instanceof String)
                out.put(e.getKey().substring(VAR.length()),(String)e.getValue());
        return out;
    }
    static void set(Context c,String key,String value){
        MacroBackup.require(Macro.validKey(key));
        SharedPreferences p=Bridge.prefs(c);
        if(value==null)p.edit().remove(VAR+key).apply();
        else{
            MacroBackup.require(value.length()<=512 && (p.contains(VAR+key)||variables(c).size()<256));
            p.edit().putString(VAR+key,value).apply();
        }
    }
    static MacroBackup snapshot(Context c,boolean withVars){
        MacroBackup b=new MacroBackup();b.rules.addAll(load(c));b.selected.addAll(Bridge.chosen(c));
        b.delay=Bridge.exitDelay(c).ms;b.vpn=vpn(c);b.withVariables=withVars;
        if(withVars)b.variables.putAll(variables(c));
        return b;
    }
    // Imported macros get fresh IDs and are disabled. A single preference edit
    // keeps the rule, VPN and variable changes together.
    static void merge(Context c,MacroBackup b,boolean useVpn,boolean vars){
        MacroBackup current=snapshot(c,true);
        MacroBackup merged=current.mergedWith(b,useVpn,vars);
        merged.encode(); // A successful import must still fit a complete backup.
        SharedPreferences p=Bridge.prefs(c);
        SharedPreferences.Editor e=p.edit().putString(DATA,data(merged.rules));
        if(useVpn && !b.selected.isEmpty())e.putStringSet("selected",new HashSet<>(merged.selected))
            .putInt("exit_delay_ms",merged.delay).putBoolean("vpn_enabled",merged.vpn);
        if(vars){
            for(Map.Entry<String,String> v:merged.variables.entrySet())if(!current.variables.containsKey(v.getKey()))
                e.putString(VAR+v.getKey(),v.getValue());
        }
        e.apply();
    }
}
