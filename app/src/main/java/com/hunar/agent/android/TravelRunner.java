package com.hunar.agent.android;

import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import com.hunar.agent.core.PruneResult;
import com.hunar.agent.core.PrunedNode;
import com.hunar.agent.core.SeatMapVision;
import com.hunar.agent.core.TravelPlan;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A bounded, replayable workflow through redBus's live native UI, ending on its payment choices. */
final class TravelRunner {
    static final String PACKAGE="in.redbus.android";
    private static final Pattern FARE=Pattern.compile("₹\\s*([\\d,]+(?:\\.\\d+)?)");
    private static final Pattern LIST_PRICE=Pattern.compile("New Price:\\s*₹\\s*([\\d,]+)",Pattern.CASE_INSENSITIVE);
    private final HunarAccessibilityService service;
    private final ExecutorUi ui;
    private final TravelPlan plan;
    private final String passenger;
    private final boolean allowCheckout;
    private final BooleanSupplier cancelled;
    private final java.util.function.Consumer<String> progress;
    private int actions;
    private String stage="Opening redBus";

    static final class Result {
        boolean paymentReady;
        String outcome="";
        int actions;
        long elapsedMs;
        boolean visionUsed;
        String fare="";
    }

    TravelRunner(HunarAccessibilityService service,TravelPlan plan,String passenger,boolean allowCheckout,
                 BooleanSupplier cancelled,java.util.function.Consumer<String> progress){
        this.service=service;this.ui=new ExecutorUi(service);this.plan=plan;this.passenger=passenger.trim();
        this.allowCheckout=allowCheckout;this.cancelled=cancelled;this.progress=progress;
    }

    Result run(){
        Result result=new Result(); long started=SystemClock.elapsedRealtime();
        try{
            if(!plan.problem().isEmpty())throw new Stop(plan.problem());
            announce("Open redBus · live inventory");
            if(!ui.launchApp(PACKAGE))throw new Stop("Install or open redBus first.");
            if(!waitScreen(t->find(t,n->starts(n,"Search buses from"))!=null||has(t,"Book bus tickets"),9000))
                throw new Stop("Open the bus search home screen in redBus, then retry.");
            announce("Set route · "+plan.from+" → "+plan.to);
            city("from",plan.from,"boarding");city("to",plan.to,"dropping");
            announce("Set journey date · "+plan.day);
            tap(need(n->label(n).equals(plan.day),4000,"journey date"),false);
            String date=(plan.day.equals("tomorrow")?LocalDate.now().plusDays(1):LocalDate.now())
                    .format(DateTimeFormatter.ofPattern("d MMM",Locale.ENGLISH)).toLowerCase(Locale.US);
            String from=plan.from.toLowerCase(Locale.US),to=plan.to.toLowerCase(Locale.US);
            boolean dateOnScreen=waitScreen(t->has(t,date)&&(has(t,"date of journey")||has(t,"buses")),10000);
            if(!dateOnScreen)throw new Stop("Could not verify the requested journey date.");
            PruneResult dated=read();
            PrunedNode search=find(dated,n->starts(n,"search buses from")&&label(n).contains(from)&&label(n).contains(to));
            if(search!=null)tap(search,false);
            announce("Search live departures · filter AC sleeper");
            need(n->starts(n,"sort & filter"),15000,"bus search results");
            if(!waitScreen(t->has(t,date)&&(has(t,from)&&has(t,to)),6000))
                throw new Stop("The live results did not match the requested route and date.");
            filters();
            announce("Compare listed fares · under ₹"+plan.budget);
            chooseBus();
            announce("Read the visual seat map · sleeper berth");
            selectSeat();result.visionUsed=true;
            result.fare=selectedFare();
            if(amount(result.fare)>plan.budget)throw new Stop("The selected berth exceeds the budget. Choose another bus or berth.");
            announce("Verify seat · "+result.fare);
            tap(need(n->label(n).equals("select boarding & dropping points"),6000,"boarding and dropping button"),false);
            announce("Choose available boarding and dropping stops");
            need(n->label(n).contains("boarding points"),6500,"boarding and dropping list");
            if(!droppingList(read())){
                tap(need(TravelRunner::location,6500,"available boarding point"),false);
                if(!waitScreen(TravelRunner::droppingList,6000))throw new Stop("The dropping point list did not open.");
            }
            PruneResult stops=read();
            if(find(stops,n->location(n)&&checked(n))==null)
                tap(need(TravelRunner::location,6500,"available dropping point"),false);
            if(!waitScreen(t->has(t,"passenger information"),3000)){
                PrunedNode proceed=need(n->label(n).equals("proceed"),4500,"confirmed boarding and dropping stops");
                tap(proceed,false);
            }
            need(n->label(n).contains("passenger information"),9000,"passenger review");
            if(!allowCheckout||passenger.isEmpty())throw new Stop("Seat and stops are selected. Review passenger details in redBus.");
            announce("Review saved passenger · skip extras");
            awaitSavedPassengers();
            selectPassenger();skipExtras();
            announce("Review checkout total · open payment options");
            PruneResult review=read();
            if(!has(review,"passenger information")||isPaymentPage(review)||!has(review,"amount"))throw new Stop("Checkout screen could not be verified.");
            PrunedNode total=find(review,n->n.text!=null&&n.text.trim().matches("₹[\\d,.]+"));
            if(total==null||amount(total.text)>plan.budget)throw new Stop("The checkout total is missing or exceeds your budget.");
            result.fare=total.text;
            tap(need(n->label(n).equals("pay now"),3000,"verified checkout button"),true);
            announce("Wait for redBus payment options");
            long end=SystemClock.elapsedRealtime()+65000;
            java.util.Set<String> declinedSheets=new java.util.HashSet<>();
            while(SystemClock.elapsedRealtime()<end){
                PruneResult t=read();
                if(isPaymentPage(t)){
                    PrunedNode pay=find(t,n->starts(n,"pay ₹"));if(pay!=null) result.fare=pay.label().replaceFirst("(?i)^pay\\s+","");
                    if(amount(result.fare)>plan.budget)throw new Stop("The payment page total exceeds your fare limit. No payment was selected.");
                    result.paymentReady=true;result.outcome="Payment options reached. Hunar stopped before selecting a payment method.";
                    announce("Payment options reached · stopped safely");break;
                }
                if(has(t,"tentative_booking_return_failure")||has(t,"back to seat selection"))
                    throw new Stop("redBus could not reserve this berth for checkout. No payment was selected; retry with a fresh search.");
                // Some operators present an additional confirmation sheet after Pay now.
                PrunedNode decline=find(t,n->isDecline(n)&&!n.role.equals("CHK"));
                if(decline!=null&&(has(t,"add trip guarantee for")||has(t,"travel insurance")||has(t,"redpass"))
                        &&declinedSheets.add(label(decline))){
                    announce("Decline optional checkout add-on");
                    tap(decline,false);
                    end=SystemClock.elapsedRealtime()+65000;
                    SystemClock.sleep(650);
                    continue;
                }
                PrunedNode later=find(t,n->label(n).equals("remind me later"));
                if(later!=null && has(t,"trip reward logo")&&declinedSheets.add(label(later))){tap(later,false);SystemClock.sleep(650);}
                service.awaitScreenEvent(200);
            }
            if(!result.paymentReady)throw new Stop("Checkout review reached. Payment options did not load or require user input.");
        }catch(Stop stop){result.outcome=stop.getMessage();progress.accept("Paused · "+result.outcome);android.util.Log.i("HunarTravel","Paused · "+result.outcome);}
        catch(RuntimeException e){result.outcome="Stopped at "+stage+". The app changed or a control became unavailable.";progress.accept(result.outcome);android.util.Log.w("HunarTravel",result.outcome,e);}
        result.actions=actions;result.elapsedMs=SystemClock.elapsedRealtime()-started;
        return result;
    }

    private void city(String side,String city,String pointType){
        tap(need(n->starts(n,side+" ")||label(n).equals(side),5000,side+" city"),false);
        PrunedNode field=need(n->n.editable||n.role.equals("EDIT"),5500,side+" city search");
        if(!ui.setText(field,city))throw new Stop("Could not enter the "+side+" city.");actions++;
        String prefix=city.toLowerCase(Locale.US)+", all "+pointType+" points";
        PrunedNode choice=need(n->starts(n,prefix),11000,"live city match for "+city);
        if(choice.occluded){if(!ui.hideKeyboard())throw new Stop("The keyboard is covering the city result.");choice=need(n->starts(n,prefix),4000,"visible city result");}
        tap(choice,false);
        need(n->label(n).equals(side+" "+city.toLowerCase(Locale.US)),5500,"selected "+side+" city");
    }

    private void filters(){
        tap(need(n->starts(n,"sort & filter"),5000,"sort and filter"),false);
        tap(need(n->label(n).contains("bus typefilter type"),5000,"bus type filters"),false);
        ensureChecked(n->starts(n,"sleeper")&&n.role.equals("CHK"),"sleeper filter");
        ensureChecked(n->starts(n,"ac")&&n.role.equals("CHK"),"AC filter");
        tap(need(n->label(n).contains("sort byfilter type"),5000,"sort section"),false);
        ensureChecked(n->starts(n,"price - low to high"),"price sorting");
        tap(need(n->label(n).matches("view [\\d,]+ buses")||label(n).equals("apply"),5000,"apply filters"),false);
        need(n->starts(n,"sort & filter"),10000,"filtered bus list");
    }

    private void chooseBus(){
        int height=service.getResources().getDisplayMetrics().heightPixels;
        java.util.Set<String> tried=new java.util.HashSet<>();
        for(int pass=0;pass<36;pass++){
            List<PrunedNode> candidates=new ArrayList<>();
            for(PrunedNode n:read().nodes){
                String text=label(n);Matcher price=LIST_PRICE.matcher(n.label());
                if(tried.contains(text))continue;
                if(!text.contains("sleeper")||!(text.contains("a/c")||text.contains(" ac "))||text.contains("non a/c")||text.contains("non ac")||!text.contains("number of seats available:")||!price.find())continue;
                // A pure sleeper listing quotes a berth fare rather than a cheaper seated fare.
                if(text.contains("seater"))continue;
                if(text.contains("number of seats available: 0")||!n.enabled||n.occluded||Integer.parseInt(price.group(1).replace(",",""))>plan.budget)continue;
                // Avoid partially clipped cards covered by the fixed filter header or Ask Ray.
                if(Math.min(n.y2,height*.84)-Math.max(n.y1,height*.34)<height*.10)continue;
                candidates.add(n);
            }
            if(!candidates.isEmpty()){
                candidates.sort(Comparator.comparingDouble(n->{Matcher m=LIST_PRICE.matcher(n.label());return m.find()?Double.parseDouble(m.group(1).replace(",","")):Double.MAX_VALUE;}));
                PrunedNode chosen=candidates.get(0);
                tried.add(label(chosen));
                PruneResult fresh=read();
                PrunedNode current=find(fresh,n->label(n).equals(label(chosen)));
                if(current!=null&&has(fresh,"sort & filter")){
                    android.util.Log.i("HunarTravel","Open matching sleeper listing");
                    tap(current,false);
                    if(!waitScreen(t->has(t,"select seats"),3000)){
                        fresh=read();current=find(fresh,n->label(n).equals(label(chosen)));
                        if(current!=null&&has(fresh,"sort & filter")){
                            int y=(int)((Math.max(current.y1,height*.34)+Math.min(current.y2,height*.84))/2);
                            if(service.gestureTap(current.cx(),y)){actions++;waitScreen(t->has(t,"select seats"),5000);}
                        }
                    }
                    if(has(read(),"select seats")){
                        if(waitScreen(t->has(t,"lower deck"),12000))return;
                        announce("Seat map did not load · try another bus");
                        if(!ui.back())throw new Stop("The seat map is unavailable.");
                        actions++;
                        need(n->starts(n,"sort & filter"),7000,"bus results");
                    }
                }
                if(!has(read(),"sort & filter"))throw new Stop("The selected bus seat map did not load.");
            }
            scroll();
            SystemClock.sleep(450);
        }
        throw new Stop("No visible AC sleeper within the requested budget.");
    }

    private void selectSeat(){
        need(n->label(n).equals("lower deck"),12000,"lower seat deck");
        PruneResult map=read();
        boolean alreadySelected=has(map,"1 seat selected");
        Bitmap image=service.captureScreen();
        if(image==null)throw new Stop("Visual seat map could not be read. Select a seat manually.");
        try{
            int width=image.getWidth(),height=image.getHeight();int[] pixels=new int[width*height];image.getPixels(pixels,0,width,0,0,width,height);
            List<SeatMapVision.Seat> seats=new ArrayList<>();
            for(PrunedNode deck:map.nodes){
                if(!label(deck).equals("lower deck")&&!label(deck).equals("upper deck"))continue;
                if(alreadySelected)seats.addAll(SeatMapVision.selectedSleeperSeats(pixels,width,height,deck.x1,deck.y1,deck.x2,deck.y2));
                else seats.addAll(SeatMapVision.availableSleeperSeats(pixels,width,height,deck.x1,deck.y1,deck.x2,deck.y2));
            }
            if(alreadySelected){
                if(seats.size()!=1)throw new Stop("The existing seat selection could not be verified as a sleeper berth.");
                announce("Verified existing sleeper selection");
                return;
            }
            if(seats.isEmpty())throw new Stop("No clearly available green sleeper berth was detected. Select a seat manually.");
            SeatMapVision.Seat seat=seats.get(0);
            if(!has(read(),"select seats")||!service.gestureTap(seat.cx(),seat.cy()))throw new Stop("Seat selection could not be performed.");
            actions++;
            need(n->label(n).equals("1 seat selected"),5500,"one selected seat");
        }finally{image.recycle();}
    }

    private String selectedFare(){
        PrunedNode selected=need(n->label(n).equals("1 seat selected"),5000,"selection total");
        PrunedNode fare=null;
        for(PrunedNode n:read().nodes)if(n.text!=null&&n.text.trim().matches("₹[\\d,.]+")&&Math.abs(n.cy()-selected.cy())<selected.y2-selected.y1+40&&(fare==null||n.x2>fare.x2))fare=n;
        if(fare!=null)return fare.text;
        throw new Stop("The selected seat total could not be verified.");
    }
    private static boolean location(PrunedNode n){return label(n).startsWith("time:")&&label(n).contains("location:")&&n.role.equals("CHK");}
    private static boolean droppingList(PruneResult t){return has(t,"all dropping points")||has(t,"preferred dropping point");}

    private void awaitSavedPassengers(){
        need(n->label(n).contains("passenger details"),9000,"saved passenger section");
        if(waitScreen(t->has(t,"0/1 selected")||has(t,"1/1 selected")
                ||find(t,n->n.role.equals("CHK")&&label(n).contains("years"))!=null,18000))return;
        // A redBus passenger request occasionally stalls. Reopen the same verified review once.
        if(!has(read(),"loading passenger details"))throw new Stop("Saved passengers are unavailable.");
        announce("Retry saved passenger request");
        if(!ui.back())throw new Stop("Saved passengers did not load.");
        actions++;
        need(n->label(n).contains("select boarding & dropping points"),6000,"previous stops review");
        tap(need(n->label(n).equals("proceed"),6000,"reopen passenger review"),false);
        need(n->label(n).contains("passenger information"),9000,"passenger review");
        if(!waitScreen(t->has(t,"0/1 selected")||has(t,"1/1 selected")
                ||find(t,n->n.role.equals("CHK")&&label(n).contains("years"))!=null,20000))
            throw new Stop("redBus did not load the saved passengers. Review the saved profile and retry.");
    }

    private void selectPassenger(){
        String prefix=passenger.toLowerCase(Locale.US);
        for(int i=0;i<5;i++){
            List<PrunedNode> hits=new ArrayList<>();
            for(PrunedNode n:read().nodes)if(n.role.equals("CHK")&&label(n).startsWith(prefix)&&label(n).contains("years"))hits.add(n);
            if(hits.size()>1)throw new Stop("More than one saved passenger matches. Review the passenger list.");
            if(hits.size()==1){
                if(!checked(hits.get(0)))tap(hits.get(0),false);
                if(!waitScreen(t->has(t,"1/1 selected")||find(t,n->n.role.equals("CHK")
                        &&label(n).startsWith(prefix)&&label(n).contains("years")&&checked(n))!=null,5000))
                    throw new Stop("Saved passenger selection was not verified.");
                return;
            }
            scroll();
        }
        throw new Stop("The specified saved passenger was not found. Choose a passenger in redBus.");
    }

    private void skipExtras(){
        for(int pass=0;pass<14;pass++){
            PruneResult t=read();
            PrunedNode extra=find(t,n->n.role.equals("CHK")&&!checked(n)&&isDecline(n));
            if(extra!=null){tap(extra,false);service.awaitScreenEvent(250);continue;}
            if(find(t,n->label(n).equals("pay now"))!=null&&has(t,"amount"))return;
            scroll();
        }
        throw new Stop("The order summary did not appear after reviewing optional extras.");
    }
    private static boolean isDecline(PrunedNode n){String text=label(n);return text.startsWith("no, proceed without redpass")||text.startsWith("don't add trip guarantee")||text.startsWith("don't add travel insurance");}

    /** Payment choices are the terminal state of this runner. */
    private static boolean isPaymentPage(PruneResult t){
        return find(t,n->starts(n,"pay ₹"))!=null && (has(t,"preferred options")||has(t,"secure payment")||has(t,"upi"));
    }
    private void ensureChecked(Predicate<PrunedNode> predicate,String name){PrunedNode n=need(predicate,5000,name);if(!checked(n)){tap(n,false);service.awaitScreenEvent(250);}}
    private static boolean checked(PrunedNode n){AccessibilityNodeInfo raw=ExecutorUi.raw(n);return raw!=null&&raw.isChecked();}
    private static double amount(String text){Matcher m=FARE.matcher(text);return m.find()?Double.parseDouble(m.group(1).replace(",","")):Double.MAX_VALUE;}
    private static String label(PrunedNode n){return n.label().toLowerCase(Locale.US).trim();}
    private static boolean starts(PrunedNode n,String text){return label(n).startsWith(text.toLowerCase(Locale.US));}
    private static boolean has(PruneResult tree,String text){return find(tree,n->label(n).contains(text.toLowerCase(Locale.US)))!=null;}
    private static PrunedNode find(PruneResult tree,Predicate<PrunedNode> predicate){
        if(tree!=null)for(PrunedNode n:tree.nodes)if(n.enabled&&!n.occluded&&predicate.test(n))return n;return null;
    }
    private PruneResult read(){
        long until=SystemClock.elapsedRealtime()+2500;
        do{
            if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new Stop("Stopped by the user.");
            PruneResult tree=service.snapshot();
            if(PACKAGE.equals(tree.pkg)&&!tree.nodes.isEmpty())return tree;
            service.awaitScreenEvent(200);
        }while(SystemClock.elapsedRealtime()<until);
        throw new Stop("redBus is no longer in front or its window is unavailable. Hunar stopped.");
    }
    private boolean waitScreen(Predicate<PruneResult> predicate,int timeout){
        long end=SystemClock.elapsedRealtime()+timeout;
        while(SystemClock.elapsedRealtime()<end){
            if(cancelled.getAsBoolean())throw new Stop("Stopped by the user.");
            PruneResult tree=service.snapshot();
            if(PACKAGE.equals(tree.pkg)&&predicate.test(tree))return true;
            service.awaitScreenEvent(150);
        }return false;
    }
    private PrunedNode need(Predicate<PrunedNode> predicate,int timeout,String name){
        long end=SystemClock.elapsedRealtime()+timeout;
        while(SystemClock.elapsedRealtime()<end){PrunedNode n=find(read(),predicate);if(n!=null)return n;service.awaitScreenEvent(150);}
        throw new Stop("Could not identify "+name+". Hunar paused.");
    }
    private void tap(PrunedNode n,boolean openCheckout){
        PruneResult t=read();String text=label(n);
        if(find(t,node->starts(node,"pay ₹"))!=null||isPaymentPage(t))throw new Stop("Payment screen reached. Further actions are blocked.");
        if(text.equals("pay now")&&(!openCheckout||!allowCheckout||!has(t,"passenger information")||!has(t,"amount")))throw new Stop("Payment action blocked.");
        if(text.contains("upi")||text.contains("credit card")||text.contains("debit card")||text.contains("netbanking")||text.contains("wallet"))throw new Stop("Payment action blocked.");
        if(!ui.tap(n))throw new Stop("A required control would not respond.");actions++;service.awaitScreenEvent(180);
    }
    private void scroll(){
        if(find(read(),node->starts(node,"pay ₹"))!=null)throw new Stop("Payment screen reached. Further actions are blocked.");
        int w=service.getResources().getDisplayMetrics().widthPixels,h=service.getResources().getDisplayMetrics().heightPixels;
        if(!service.gestureSwipe((int)(w*.59),(int)(h*.84),(int)(h*.34)))throw new Stop("Could not scroll the page.");
        actions++;service.awaitScreenEvent(180);
    }
    private void announce(String message){stage=message;progress.accept(message);android.util.Log.i("HunarTravel",message);}
    private static final class Stop extends RuntimeException {Stop(String message){super(message);}}
}
