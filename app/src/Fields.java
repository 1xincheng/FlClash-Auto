package local.suixing.flhelper;

import android.app.AlertDialog;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.*;
import java.util.*;
import java.util.function.Supplier;

// Validate before dismissing so an invalid number never loses the user's edit.
final class Fields {
    final MainActivity a;
    private final LinearLayout box;
    private final String title;
    Fields(MainActivity a,String title){
        this.a=a;this.title=title;box=a.col();box.setPadding(a.dp(22),a.dp(6),a.dp(22),a.dp(6));
    }
    EditText edit(String title,String hint,String value,int max,boolean numeric){
        a.add(box,a.label(title,14,a.green,true),12);
        EditText e=new EditText(a);
        e.setSingleLine(numeric || max<=60);
        if(numeric)e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        else if(max>60)e.setMaxLines(5);
        e.setTextSize(16);e.setTextColor(a.ink);e.setHintTextColor(a.sub);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setHint(hint);e.setText(value);e.setSelection(e.length());a.add(box,e,4);
        return e;
    }
    void note(String s){a.add(box,a.label(s,13,a.sub,false),8);}
    void variablePicker(EditText input,Macro draft,boolean asToken){
        Set<String> names=new LinkedHashSet<>();
        if(asToken)Collections.addAll(names,"时间","电量","规则");
        names.addAll(MacroStore.variables(a).keySet());
        for(Macro.Step s:draft.steps)if(s.op==Macro.Op.SET || s.op==Macro.Op.ADD)names.add(s.a);
        if(names.isEmpty())return;
        String[] keys=names.toArray(new String[0]);
        String label=asToken?"插入变量":"选择已有变量";
        a.add(box,a.btn(label,a.mint,a.green,v->new AlertDialog.Builder(a).setTitle(label)
            .setItems(keys,(dialog,i)->{
                if(!asToken){input.setText(keys[i]);input.setSelection(input.length());return;}
                int start=Math.max(0,input.getSelectionStart()),end=Math.max(0,input.getSelectionEnd());
                String token="{{"+keys[i]+"}}";
                if(input.length()-Math.abs(end-start)+token.length()>300){a.toast("插入后会超过 300 字");return;}
                input.getText().replace(Math.min(start,end),Math.max(start,end),token);
            }).setNegativeButton("取消",null).show()),4);
    }
    void show(String accept,Supplier<String> commit){
        ScrollView scroll=new ScrollView(a);scroll.addView(box);
        AlertDialog d=new AlertDialog.Builder(a).setTitle(title).setView(scroll)
            .setNegativeButton("取消",null).setPositiveButton(accept,null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String problem=commit.get();
            if(problem==null)d.dismiss();else a.toast(problem);
        });
    }
    static String text(EditText field){return field.getText().toString();}
}
