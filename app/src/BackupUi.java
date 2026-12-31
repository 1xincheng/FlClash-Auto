package local.suixing.flhelper;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class BackupUi {
    private static final int WRITE=640,WRITE_VARS=641,READ=642;
    private final MainActivity a;
    BackupUi(MainActivity a){this.a=a;}
    private LinearLayout box(){
        LinearLayout v=a.col();v.setPadding(a.dp(23),a.dp(10),a.dp(23),a.dp(6));return v;
    }
    private CheckBox option(LinearLayout box,String title){
        CheckBox c=new CheckBox(a);c.setText(title);c.setTextColor(a.ink);c.setMinHeight(a.dp(48));
        a.add(box,c,5);return c;
    }
    void exportFile(){
        LinearLayout v=box();
        a.add(v,a.label("导出所有自定义规则、FlClash 应用名单及断开延迟。文件为明文，包含动作中填写的文字，请妥善保存。",15,a.ink,false),0);
        CheckBox values=option(v,"同时导出全局变量的当前值");
        new AlertDialog.Builder(a).setTitle("导出到文件").setView(v).setNegativeButton("取消",null)
            .setPositiveButton("选择位置",(d,w)->{
                String stamp=new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date());
                Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"随行自动化-"+stamp+".sxa");
                open(i,values.isChecked()?WRITE_VARS:WRITE);
            }).show();
    }
    void importFile(){
        open(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),READ);
    }
    private void open(Intent i,int request){
        try{a.startActivityForResult(i,request);}catch(RuntimeException ex){a.toast("无法打开系统文件选择器");}
    }
    private void ui(Runnable action){
        a.runOnUiThread(()->{if(!a.isDestroyed() && !a.isFinishing())action.run();});
    }
    void result(int request,int code,Intent data){
        if((request!=READ && request!=WRITE && request!=WRITE_VARS) || code!=Activity.RESULT_OK || data==null)return;
        Uri uri=data.getData();
        if(uri==null || !"content".equals(uri.getScheme())){a.toast("请通过系统文件选择器选择文件");return;}
        ContentResolver resolver=a.getContentResolver();
        if(request==READ){
            new Thread(()->{
                try(InputStream stream=resolver.openInputStream(uri)){
                    if(stream==null)throw new IOException();
                    ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] bytes=new byte[8192];
                    for(int n;(n=stream.read(bytes))!=-1;){
                        MacroBackup.require(n<=MacroBackup.MAX-out.size());
                        out.write(bytes,0,n);
                    }
                    MacroBackup b=MacroBackup.decode(new String(out.toByteArray(),UTF_8),true);
                    ui(()->preview(b));
                }catch(IOException | RuntimeException ex){
                    ui(()->a.toast("读取失败，请选择完整的随行自动化 .sxa 备份（最多 2 MB）。原数据未更改。"));
                }
            },"read-automation").start();
        }else{
            new Thread(()->{
                try{
                    MacroBackup b=MacroStore.snapshot(a,request==WRITE_VARS);
                    byte[] bytes=b.encode().getBytes(UTF_8);
                    try(OutputStream out=resolver.openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException();
                        out.write(bytes);
                    }
                    ui(()->a.toast("已导出 "+b.rules.size()+" 条自定义规则和 "+b.variables.size()+" 个变量"));
                }catch(IOException | RuntimeException ex){
                    ui(()->a.toast("未能导出。请检查文件位置、可用空间或备份大小。"));
                }
            },"write-automation").start();
        }
    }
    private void preview(MacroBackup b){
        LinearLayout v=box();ScrollView scroll=new ScrollView(a);scroll.addView(v);
        a.add(v,a.label("追加 "+b.rules.size()+" 条规则，同名也保留两份。导入的规则全部关闭，原有规则不覆盖。确认后会暂停自动化，请检查后再运行。",15,a.ink,false),0);
        StringBuilder names=new StringBuilder();
        for(int i=0;i<Math.min(6,b.rules.size());i++)names.append("• ").append(b.rules.get(i).title).append('\n');
        if(b.rules.size()>6)names.append("另有 ").append(b.rules.size()-6).append(" 条");
        if(names.length()>0)a.add(v,a.label(names.toString().trim(),14,a.sub,false),10);
        CheckBox vpn=option(v,"替换原 VPN 名单（"+b.selected.size()+" 个应用）和延迟（"+Rules.Delay.fromMs(b.delay).label+"），并关闭该规则");
        if(b.selected.isEmpty())vpn.setVisibility(android.view.View.GONE);
        CheckBox vars=option(v,"补充 "+b.variables.size()+" 个变量，跳过已有名称");
        if(b.variables.isEmpty())vars.setVisibility(android.view.View.GONE);
        new AlertDialog.Builder(a).setTitle("检查备份内容").setView(scroll).setNegativeButton("取消",null)
            .setPositiveButton("导入",(d,w)->{
                if(b.rules.isEmpty()&&!vpn.isChecked()&&!vars.isChecked()){a.toast("没有选择可导入的内容");return;}
                try{
                    MacroStore.merge(a,b,vpn.isChecked(),vars.isChecked());
                    a.refreshAfterImport();
                    a.toast("导入完成，请确认规则后再启用。");
                }catch(IllegalArgumentException bad){a.toast("未导入，合并后超过 200 条规则、256 个变量或 2 MB。");}
            }).show();
    }
    void variables(){
        Map<String,String> vars=MacroStore.variables(a);
        String[] keys=vars.keySet().toArray(new String[0]),labels=new String[keys.length];
        for(int i=0;i<keys.length;i++){
            String value=vars.get(keys[i]).replace('\n',' ');
            labels[i]=keys[i]+"  =  "+(value.length()>48?value.substring(0,48)+"…":value);
        }
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle("全局变量 · "+keys.length)
            .setNegativeButton("完成",null).setPositiveButton("新建",(d,w)->edit(null));
        if(keys.length==0)b.setMessage("变量在本机保存，所有规则都能使用。例如新建「次数」，初始值填 0。可在通知中写 {{次数}}。");
        else b.setItems(labels,(d,which)->{
            String k=keys[which];
            new AlertDialog.Builder(a).setTitle(k).setItems(new String[]{"查看或修改值","删除变量"},(pick,index)->{
                if(index==0)edit(k);
                else new AlertDialog.Builder(a).setTitle("删除「"+k+"」？").setMessage("引用它的规则可能无法继续执行。")
                    .setNegativeButton("取消",null).setPositiveButton("删除",(confirm,n)->{
                        MacroStore.set(a,k,null);a.variablesChanged();variables();
                    }).show();
            }).setNegativeButton("返回",(dialog,n)->variables()).show();
        });
        b.show();
    }
    private void edit(String key){
        Fields f=new Fields(a,key==null?"新建变量":"修改变量");
        EditText k=f.edit("变量名","例如 次数",key==null?"":key,32,false);
        if(key!=null)k.setEnabled(false);
        EditText v=f.edit("值","例如 0",key==null?"":MacroStore.variables(a).getOrDefault(key,""),512,false);
        f.note("可输入文字或整数。时间、电量和规则为内置名称。请勿存放密码等敏感内容。");
        f.show("保存",()->{
            String id=Fields.text(k).trim();
            if(!Macro.validKey(id))return "请用 1 到 32 个中英文、数字或下划线，避开内置名称";
            if(key==null && MacroStore.variables(a).containsKey(id))return "已存在同名变量";
            try{MacroStore.set(a,id,Fields.text(v));}catch(IllegalArgumentException e){return "最多 256 个变量，每个值不超过 512 字";}
            a.variablesChanged();variables();return null;
        });
    }
}
