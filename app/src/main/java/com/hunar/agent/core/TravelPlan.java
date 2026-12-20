package com.hunar.agent.core;

import java.util.Locale;
import java.util.Map;

/** A bounded travel request validated before the phone automation starts. */
public final class TravelPlan {
    public final String from,to,day;
    public final int budget;
    public TravelPlan(String from,String to,String day,int budget){
        this.from=clean(from);this.to=clean(to);this.day=clean(day).toLowerCase(Locale.US);this.budget=budget;
    }
    private static String clean(String value){ return value==null?"":value.trim(); }
    public String problem(){
        if(from.length()<2||from.length()>45||to.length()<2||to.length()>45||from.equalsIgnoreCase(to))return "Choose two different cities.";
        if(!from.matches("[\\p{L} .'-]+")||!to.matches("[\\p{L} .'-]+"))return "Enter city names using letters.";
        if(!day.equals("today")&&!day.equals("tomorrow"))return "Choose today or tomorrow.";
        if(budget<100||budget>100000)return "Enter a budget of INR 100–100,000.";
        return "";
    }
    public static String prompt(String request){
        return "Extract a bus travel plan from the user's request. Return exactly JSON with keys from, to, day, budget. "
                +"Use the city names verbatim, day must be today or tomorrow, budget is an integer INR maximum. "
                +"If a value is absent use empty strings or 0. Never invent a city or date. No prose. Request: "+Json.write(request);
    }
    public static TravelPlan fromJson(String text){
        Map<String,Object> data=Json.parseObjectLoose(text);
        if(data==null)return null;
        return new TravelPlan(Y.str(data,"from",""),Y.str(data,"to",""),Y.str(data,"day",""),Y.i(data,"budget",0));
    }
}
