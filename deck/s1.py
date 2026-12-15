import sys; sys.path.insert(0,'/tmp/deck')
from deck import *
img,d = screen()
header(d)
y=68
y=para(d,18,y,"No model attached. Everything except the slow path works without one.",F(SANS,10.5),GRAY,324)+8
text(d,18,y,"Hunar",F(SANSB,12.5),NAVY); y+=17
y=para(d,18,y,"Tell me a job and I will try it. If something gets in the way I will stop and ask, then remember the fix.",F(SANS,15),SLATE,324)+12
bub="Save this to Keep: courier at 16:30"
f=F(SANS,15); w=tw(d,bub,f)+30
d.rounded_rectangle([dp(W-18-w),dp(y),dp(W-18),dp(y+40)],radius=dp(18),fill=ICE)
text(d,W-18-w+15,y+11,bub,f,SLATE)
y+=58
# previous run, compact: the promise, visible from the first screen
card(d,16,y,328,104,fill=NAVY,radius=20,stroke=NAVY)
text(d,32,y+14,"Replay",F(SANSB,15),WHITE)
chip(d,W-32-tw(d,"replay \u00b7 no model",F(MONO,9))-16,y+13,"replay \u00b7 no model",NAVY,ICE,9)
big(d,32,y+38,"0","tokens",WHITE,ICE,26)
big(d,140,y+38,"1","guard",WHITE,ICE,26)
text(d,32,y+78,"4 steps  \u00b7  screen read 1 row",F(SANS,10.5),ICE)
chip(d,W-32-tw(d,"passed",F(SANS,10.5))-16,y+76,"passed",GREEN,ICE,10.5,mono=False)
y+=118
text(d,18,y,"Hunar",F(SANSB,12.5),NAVY); y+=17
y=para(d,18,y,"Running that again now. Same job, no model, nothing leaves the screen.",F(SANS,15),SLATE,324)
cy=y+22
d.rectangle([0,dp(cy),dp(W),dp(H)],fill=WHITE)
d.line([(0,dp(cy)),(dp(W),dp(cy))],fill=HAIR,width=1)
d.rounded_rectangle([dp(16),dp(cy+14),dp(W-70),dp(cy+58)],radius=dp(16),fill=ICE)
text(d,30,cy+27,"Message Hunar",F(SANS,14),GRAY)
d.ellipse([dp(W-58),dp(cy+12),dp(W-18),dp(cy+56)],fill=NAVY)
text(d,W-46,cy+24,"mic",F(SANSB,9.5),WHITE)
text(d,18,cy+66,"voice: system recognizer, offline preferred",F(SANS,9),GRAY)
finish(img,'/downloads/deck-1-entry.png')
print("ok")
