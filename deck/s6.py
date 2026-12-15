import sys; sys.path.insert(0,'/tmp/deck')
from deck import *
img=Image.new("RGB",(dp(760),dp(630)),PAGE); d=ImageDraw.Draw(img)
text(d,24,18,"The floating control",F(SANSB,15),NAVY)
text(d,24,40,"Left: running, with the current step. Right: it needs one thing from you.",F(SANS,10.5),GRAY)
PW,PH=330,470
def frame(x,y):
    d.rounded_rectangle([dp(x),dp(y),dp(x+PW),dp(y+PH)],radius=dp(26),fill=ICE,outline=HAIR,width=1)
    d.rounded_rectangle([dp(x),dp(y),dp(x+PW),dp(y+34)],radius=dp(26),fill=NAVY)
    d.rectangle([dp(x),dp(y+22),dp(x+PW),dp(y+34)],fill=NAVY)
    text(d,x+16,y+10,"Hunar",F(SANSB,11),WHITE)
x=24; y=70; frame(x,y)
pw=PW-44; px=x+22; py=y+PH-76
d.rounded_rectangle([dp(px),dp(py),dp(px+pw),dp(py+52)],radius=dp(26),fill=NAVY)
text(d,px+16,py+9,"Step 3 of 4",F(SANSB,11),WHITE)
text(d,px+16,py+26,"typing the body",F(SANS,9.5),ICE)
cx=px+pw-26; cy=py+26; r=13
d.ellipse([dp(cx-r),dp(cy-r),dp(cx+r),dp(cy+r)],outline=ICE,width=dp(2.5))
d.arc([dp(cx-r),dp(cy-r),dp(cx+r),dp(cy+r)],start=-90,end=180,fill=ORANGE,width=dp(2.5))
text(d,px+16,py+62,"replay \u00b7 no model \u00b7 0 tokens",F(MONO,8),GRAY)
x=24+PW+26; frame(x,y)
cw=PW-36; cx=x+18; cy=y+PH-238
d.rounded_rectangle([dp(cx),dp(cy),dp(cx+cw),dp(cy+214)],radius=dp(22),fill=WHITE,outline=HAIR,width=1)
text(d,cx+14,cy+14,"Paused - guide it once",F(SANS,9),OD)
text(d,cx+14,cy+30,"The keyboard is covering",F(SANSB,12),NAVY)
text(d,cx+14,cy+46,"the note field.",F(SANSB,12),NAVY)
d.rounded_rectangle([dp(cx+14),dp(cy+66),dp(cx+cw-14),dp(cy+98)],radius=dp(10),fill=ICE)
text(d,cx+22,cy+76,"Say what to do differently, in your words",F(SANS,8),GRAY)
d.rounded_rectangle([dp(cx+14),dp(cy+108),dp(cx+cw-14),dp(cy+144)],radius=dp(12),fill=NAVY)
text(d,cx+14+(cw-28-tw(d,"Compile guard",F(SANSB,10)))/2,cy+118,"Compile guard",F(SANSB,10),WHITE)
text(d,cx+14,cy+156,"voice: system recognizer, offline preferred",F(SANS,7.5),GRAY)
text(d,cx,cy+224,"Hunar - paused",F(MONO,8),GRAY)
finish(img,'/downloads/deck-6-overlay.png')
print("ok6")
