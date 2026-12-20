package com.hunar.agent.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.hunar.agent.core.TravelPlan;

import java.util.Locale;

/** Travel workflow entry, local plan review and live execution receipt. */
public final class TravelActivity extends Activity implements Agent.Observer {
    private Agent agent;
    private LinearLayout body,footer;
    private EditText goal,from,to,budget,passenger;
    private CheckBox consent;
    private TextView note,dayToday,dayTomorrow,planButton,planStatus;
    private String day="tomorrow";
    private boolean planning,showReceipt;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);Tokens.applyFor(this);agent=Agent.get(this);agent.addObserver(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        showReceipt=agent.travelRunning||agent.travelResult!=null;
        if(showReceipt)renderReceipt();else renderForm();
    }
    @Override protected void onResume(){super.onResume();if(showReceipt)renderReceipt();}
    @Override protected void onDestroy(){agent.removeObserver(this);super.onDestroy();}
    @Override public void onAgentState(){if(showReceipt&&!isFinishing())renderReceipt();}

    private void shell(String sub){
        LinearLayout root=Ui.column(this);root.setFocusableInTouchMode(true);root.setBackgroundColor(Tokens.WHITE);
        root.addView(Ui.screenHeader(this,"Travel booking",sub,this::finish));root.addView(Ui.hairline(this));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=Ui.column(this);Ui.pad(body,this,18,16,18,24);
        scroll.addView(body);root.addView(scroll,Ui.weightLp(-1,0,1));
        footer=Ui.column(this);Ui.pad(footer,this,18,8,18,12);footer.setBackgroundColor(Tokens.WHITE);root.addView(Ui.hairline(this));root.addView(footer);
        setContentView(root);root.requestFocus();
    }

    private void renderForm(){
        showReceipt=false;shell("Live redBus workflow");
        body.addView(Ui.medium(this,"Prepare your journey",25,Tokens.NAVY));
        body.addView(Ui.vspace(this,5));body.addView(Ui.sans(this,"Live search, verified seat selection and checkout review.",14,Tokens.GRAY));
        body.addView(Ui.vspace(this,12));

        LinearLayout request=Ui.card(this);
        request.addView(Ui.label(this,"Describe your trip"));
        goal=field("Find an AC sleeper bus from Bengaluru to Hyderabad tomorrow under 1800 rupees.",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        goal.setMinLines(2);goal.setMaxLines(4);request.addView(goal,Ui.lp(-1,-2));
        request.addView(Ui.vspace(this,7));
        planButton=Ui.action(this,"Plan with local AI",false);planButton.setOnClickListener(v->plan());request.addView(planButton);
        planStatus=Ui.sans(this,"Local Qwen · review the plan before running",11.5f,Tokens.GRAY);Ui.pad(planStatus,this,0,6,0,0);request.addView(planStatus);
        body.addView(request);body.addView(Ui.vspace(this,12));

        LinearLayout trip=Ui.card(this);trip.addView(Ui.label(this,"Route and budget"));trip.addView(Ui.vspace(this,7));
        LinearLayout route=Ui.row(this);
        LinearLayout source=Ui.column(this),dest=Ui.column(this);
        route.addView(source,Ui.weightLp(0,-2,1));route.addView(Ui.icon(this,"arrow",Tokens.ORANGE,26,null,"To"),Ui.lp(Ui.dp(this,28),Ui.dp(this,28)));route.addView(dest,Ui.weightLp(0,-2,1));
        from=entry(source,"From","Bengaluru",InputType.TYPE_CLASS_TEXT);to=entry(dest,"To","Hyderabad",InputType.TYPE_CLASS_TEXT);trip.addView(route);
        trip.addView(Ui.label(this,"Journey"));trip.addView(Ui.vspace(this,5));
        LinearLayout days=Ui.row(this);dayToday=dayChoice("Today","today");dayTomorrow=dayChoice("Tomorrow","tomorrow");
        days.addView(dayToday,Ui.weightLp(0,Ui.dp(this,44),1));View spacer=new View(this);days.addView(spacer,Ui.lp(Ui.dp(this,8),1));days.addView(dayTomorrow,Ui.weightLp(0,Ui.dp(this,44),1));trip.addView(days);updateDay();trip.addView(Ui.vspace(this,12));
        budget=entry(trip,"Maximum fare (INR)","1800",InputType.TYPE_CLASS_NUMBER);
        trip.addView(Ui.sans(this,"AC sleeper · lowest listed fare · one seat",12,Tokens.GRAY));body.addView(trip);
        body.addView(Ui.vspace(this,12));

        LinearLayout access=Ui.card(this);access.addView(Ui.medium(this,"Checkout boundary",16,Tokens.NAVY));
        access.addView(Ui.sans(this,"To reach payment choices, explicitly allow your saved redBus passenger. The runner will stop on the payment screen.",13,Tokens.GRAY));
        access.addView(Ui.vspace(this,8));passenger=entry(access,"Saved passenger name","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);passenger.setHint("Name as saved in redBus");
        consent=new CheckBox(this);consent.setText("Use saved profile and open payment options");consent.setTextColor(Tokens.SLATE);consent.setTextSize(13);access.addView(consent);body.addView(access);body.addView(Ui.vspace(this,10));
        if(!HunarAccessibilityService.connected()){
            TextView enable=Ui.action(this,"Enable phone control",false);enable.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));body.addView(enable);
            body.addView(Ui.vspace(this,6));
        }
        TextView run=Ui.action(this,"Run booking workflow",true);run.setOnClickListener(v->run());footer.addView(run);
        note=Ui.sans(this,"",12,Tokens.ORANGE);Ui.pad(note,this,0,3,0,1);footer.addView(note);
    }

    private TextView dayChoice(String name,String value){TextView t=Ui.medium(this,name,13,Tokens.NAVY);t.setGravity(android.view.Gravity.CENTER);t.setOnClickListener(v->{day=value;updateDay();});return t;}
    private void updateDay(){
        dayToday.setBackground(Ui.bg(this,day.equals("today")?Tokens.ICE:Tokens.WHITE,day.equals("today")?Tokens.ORANGE:Tokens.HAIRLINE,10));
        dayTomorrow.setBackground(Ui.bg(this,day.equals("tomorrow")?Tokens.ICE:Tokens.WHITE,day.equals("tomorrow")?Tokens.ORANGE:Tokens.HAIRLINE,10));
    }
    private EditText entry(LinearLayout parent,String label,String value,int type){
        parent.addView(Ui.label(this,label));EditText field=field(value,type);parent.addView(field,Ui.lp(-1,Ui.dp(this,46)));parent.addView(Ui.vspace(this,10));return field;
    }
    private EditText field(String value,int type){
        EditText field=new EditText(this);field.setText(value);field.setTextSize(15);field.setTextColor(Tokens.SLATE);field.setHintTextColor(Tokens.GRAY);
        field.setInputType(type);field.setBackground(Ui.bg(this,Tokens.WHITE,Tokens.HAIRLINE_DARK,10));Ui.pad(field,this,12,8,12,8);return field;
    }
    private void plan(){
        if(planning)return;String text=goal.getText().toString().trim();if(text.isEmpty()){note.setText("Describe your journey first.");return;}
        planning=true;planButton.setText("Reading with Qwen locally…");planStatus.setText("Preparing a travel plan on your phone");
        long started=android.os.SystemClock.elapsedRealtime();
        agent.planTrip(text,(draft,error)->{
            planning=false;if(isFinishing()||isDestroyed())return;planButton.setText("Plan with local AI");
            if(draft!=null){if(!draft.from.isEmpty())from.setText(draft.from);if(!draft.to.isEmpty())to.setText(draft.to);if(draft.budget>0)budget.setText(String.valueOf(draft.budget));if(draft.day.equals("today")||draft.day.equals("tomorrow")){day=draft.day;updateDay();}}
            planStatus.setText(error.isEmpty()?String.format(Locale.US,"Local AI plan ready · %.1f s · review the fields",(android.os.SystemClock.elapsedRealtime()-started)/1000d):error);
            planStatus.setTextColor(error.isEmpty()?Tokens.GREEN:Tokens.ORANGE);
        });
    }
    private void run(){
        if(planning||agent.travelRunning)return;
        int max;try{max=Integer.parseInt(budget.getText().toString().trim());}catch(NumberFormatException e){note.setText("Enter a valid fare limit.");return;}
        TravelPlan plan=new TravelPlan(from.getText().toString(),to.getText().toString(),day,max);
        if(!plan.problem().isEmpty()){note.setText(plan.problem());return;}
        if(!HunarAccessibilityService.connected()){note.setText("Enable Hunar accessibility in Settings first.");return;}
        String name=passenger.getText().toString().trim();if(consent.isChecked()&&name.isEmpty()){note.setText("Enter the saved passenger name to open checkout.");return;}
        showReceipt=true;agent.runTravel(plan,name,consent.isChecked());renderReceipt();
    }

    private void renderReceipt(){
        shell("Execution trace");TravelRunner.Result result=agent.travelResult;
        String heading=agent.travelRunning?"Working on your journey":result!=null&&result.paymentReady?"Checkout is ready":"Workflow paused";
        body.addView(Ui.medium(this,heading,27,Tokens.NAVY));body.addView(Ui.vspace(this,7));
        body.addView(Ui.sans(this,agent.travelRunning?"Hunar is navigating the live redBus app.":result==null?"":result.outcome,14,Tokens.GRAY));body.addView(Ui.vspace(this,15));
        if(result!=null){
            LinearLayout summary=Ui.card(this);summary.addView(Ui.label(this,result.paymentReady?"Stopped before payment":"Last run"));
            summary.addView(Ui.vspace(this,6));summary.addView(Ui.medium(this,result.fare.isEmpty()?"Review required":result.fare,29,result.paymentReady?Tokens.GREEN:Tokens.NAVY));
            summary.addView(Ui.vspace(this,7));summary.addView(Ui.kv(this,"Verified actions",String.valueOf(result.actions),Tokens.NAVY));summary.addView(Ui.hairline(this));summary.addView(Ui.kv(this,"Elapsed",String.format(Locale.US,"%.1f s",result.elapsedMs/1000d),Tokens.NAVY));
            summary.addView(Ui.hairline(this));summary.addView(Ui.kv(this,"Seat map",result.visionUsed?"Visual detection":"No visual selection",result.visionUsed?Tokens.GREEN:Tokens.GRAY));body.addView(summary);body.addView(Ui.vspace(this,16));
        }
        body.addView(Ui.label(this,"Execution steps"));body.addView(Ui.vspace(this,8));
        for(String event:agent.travelEvents){LinearLayout row=Ui.row(this);Ui.pad(row,this,0,7,0,7);row.addView(Ui.dot(this,event.startsWith("Paused")?Tokens.ORANGE:Tokens.GREEN));row.addView(Ui.sans(this,event,14,Tokens.SLATE),Ui.weightLp(0,-2,1));body.addView(row);body.addView(Ui.hairline(this));}
        body.addView(Ui.vspace(this,12));
        if(agent.travelRunning){TextView stop=Ui.action(this,"Stop workflow",false);stop.setOnClickListener(v->agent.cancel());footer.addView(stop);}
        else{TextView newTrip=Ui.action(this,"Plan another journey",true);newTrip.setOnClickListener(v->renderForm());footer.addView(newTrip);}
    }
}
