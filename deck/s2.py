import sys; sys.path.insert(0,'/tmp/deck')
from deck import *
img,d = screen()
header(d,active="Runs")
y=70
# the run card: navy ground, the two numbers at display size
card(d,16,y,328,132,fill=NAVY,radius=20,stroke=NAVY)
text(d,32,y+14,"Slow attempt",F(SANSB,15),WHITE)
chip(d,W-32-tw(d,"slow path \u00b7 model",F(MONO,9))-16,y+13,"slow path \u00b7 model",OD,SAND,9)
big(d,32,y+40,"648","chars to the model",WHITE,ICE,26)
big(d,196,y+40,"0","guards",WHITE,ICE,26)
text(d,32,y+96,"4 steps  \u00b7  screen read 1 row",F(SANS,10.5),ICE)
chip(d,W-32-tw(d,"stopped",F(SANS,10.5))-16,y+94,"stopped",RED,TINT,10.5,mono=False)
y+=148
steps=[("Opened Keep","com.google.android.keep",NAVY),
       ("Tapped","Take a note",NAVY),
       ("Typed the title","Courier update",NAVY),
       ("Typed the body","Packed 14:05, courier at 16:30",NAVY)]
for i,(a,sub,col) in enumerate(steps):
    d.line([(dp(27),dp(y)),(dp(27),dp(y+34))],fill=HAIR,width=dp(1.5))
    d.ellipse([dp(22),dp(y+13),dp(32),dp(y+23)],fill=col)
    text(d,40,y+9,a,F(SANSB,14.5),NAVY)
    text(d,40,y+28,sub,F(SANS,12),SLATE)
    y+=34
d.line([(dp(27),dp(y)),(dp(27),dp(y+40))],fill=HAIR,width=dp(1.5))
d.ellipse([dp(22),dp(y+13),dp(32),dp(y+23)],fill=RED)
text(d,40,y+9,"Stopped",F(SANSB,14.5),RED)
y=para(d,40,y+28,"soft keyboard covers id=edit_note_text",F(MONO,11),RED,300)+6
y+=6
# the plain sentence the app says, verbatim
text(d,18,y,"Hunar",F(SANSB,12.5),NAVY); y+=17
para(d,18,y,"I stopped at the note field. The keyboard is covering it, so I did not tap through it.",F(SANS,14.5),SLATE,324)
finish(img,'/downloads/deck-2-slow-path.png')
print("ok")
