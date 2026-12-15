import sys; sys.path.insert(0,'/tmp/deck')
from deck import *
img,d = screen(); header(d)
y=74
text(d,18,y,"Hunar",F(SANSB,12.5),NAVY); y+=17
y=para(d,18,y,"I stopped at the note field. The keyboard is covering it, so I did not tap through it.",F(SANS,14.5),SLATE,324)+18
card(d,16,y,328,250,fill=WHITE,radius=20)
text(d,34,y+18,"What should I do differently?",F(SANSB,15.5),NAVY)
y2=para(d,34,y+44,"The keyboard is covering the note field, so I did not tap through it.",F(SANS,12.5),GRAY,292)+16
d.rounded_rectangle([dp(34),dp(y2),dp(310),dp(y2+46)],radius=dp(14),fill=ICE)
text(d,46,y2+14,"hide the keyboard, then type",F(SANS,13.5),SLATE)
y2+=58
text(d,34,y2,"heard: hide the keyboard, then type",F(SANS,9.5),GRAY); y2+=20
d.rounded_rectangle([dp(34),dp(y2),dp(310),dp(y2+50)],radius=dp(16),fill=NAVY)
text(d,34+(276-tw(d,"Compile guard",F(SANSB,14)))/2,y2+16,"Compile guard",F(SANSB,14),WHITE)
y2+=62
text(d,34,y2,"voice: system recognizer, offline preferred",F(SANS,9),GRAY)
y+=264
para(d,18,y,"One correction is all it needs. Nothing is saved until I approve the change.",F(SANS,12),GRAY,324)
finish(img,'/downloads/deck-3-correction.png')
print("ok3")
