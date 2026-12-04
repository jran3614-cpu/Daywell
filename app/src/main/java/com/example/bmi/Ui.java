package com.example.bmi;

import android.content.Context;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.*;

final class Ui {
    private Ui() { }
    static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static LinearLayout card(LinearLayout parent,boolean hero) {
        Context c=parent.getContext();LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);
        int p=dp(c,16);l.setPadding(p,p,p,p);l.setBackgroundResource(hero?R.drawable.hero:R.drawable.panel);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(c,12);parent.addView(l,lp);return l;
    }
    static TextView text(LinearLayout parent,String s,int size,int color,boolean bold) {
        Context c=parent.getContext();TextView v=new TextView(c);v.setText(s);v.setTextSize(size);v.setTextColor(c.getResources().getColor(color));
        if(bold)v.setTypeface(null,Typeface.BOLD);v.setLineSpacing(dp(c,3),1);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(c,9);parent.addView(v,lp);return v;
    }
    static TextView text(LinearLayout p,int resource,int size){return text(p,p.getContext().getString(resource),size,R.color.text,false);}
    static void title(LinearLayout p,int id){text(p,p.getContext().getString(id),19,R.color.text,true);}
    static Button button(LinearLayout p,int label,boolean primary,View.OnClickListener click) {
        Context c=p.getContext();Button b=new Button(c);b.setText(label);b.setTextSize(15);b.setAllCaps(false);b.setMinHeight(dp(c,48));
        if(primary){b.setBackgroundResource(R.drawable.action);b.setTextColor(c.getResources().getColor(R.color.white));}
        else {b.setTextColor(c.getResources().getColor(R.color.blue));b.setBackgroundResource(R.drawable.quiet_action);b.setStateListAnimator(null);b.setElevation(0);}
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(c,8);lp.bottomMargin=dp(c,4);p.addView(b,lp);b.setOnClickListener(click);return b;
    }
    static void pair(Button first,Button second) {
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1),right=new LinearLayout.LayoutParams(0,-2,1);
        left.setMarginEnd(dp(first.getContext(),8));left.topMargin=right.topMargin=dp(first.getContext(),8);
        first.setLayoutParams(left);second.setLayoutParams(right);
    }
    static EditText field(LinearLayout p,int label,boolean numeric,String value,int id) {
        TextView t=text(p,p.getContext().getString(label),13,R.color.muted,false);
        EditText e=new EditText(p.getContext());e.setId(id);t.setLabelFor(id);e.setContentDescription(p.getContext().getString(label));e.setTextSize(17);e.setSingleLine(true);
        e.setInputType(numeric?InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(numeric?16:400)});e.setMinHeight(dp(p.getContext(),48));e.setText(value);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(p.getContext(),14);p.addView(e,lp);return e;
    }
    static Spinner spinner(LinearLayout p,int label,int array,int selected,int id) {
        TextView t=text(p,p.getContext().getString(label),13,R.color.muted,false);
        Spinner s=new Spinner(p.getContext());s.setId(id);t.setLabelFor(id);s.setContentDescription(p.getContext().getString(label));
        ArrayAdapter<CharSequence> a=ArrayAdapter.createFromResource(p.getContext(),array,android.R.layout.simple_spinner_item);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);s.setSelection(selected);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(p.getContext(),52));lp.bottomMargin=dp(p.getContext(),14);p.addView(s,lp);return s;
    }
}
