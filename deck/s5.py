import sys; sys.path.insert(0,'/tmp/deck')
from deck import *
img,d = screen(); header(d,active="Library")
y=70
text(d,18,y,"SKILL LIBRARY",F(SANS,9.5),GRAY); y+=18
big(d,18,y,"25","shipped",NAVY,GRAY,34)
big(d,120,y,"0","learned",NAVY,GRAY,34)
y+=52
para(d,18,y,"Shipped skills are written by hand. A learned one is compiled from a correction.",F(SANS,11.5),SLATE,324)
y+=34
groups=[("Settings",7,[("Open battery saver","v1"),("Open Wi-Fi settings","v1"),("Open display brightness","v1")]),
        ("Clock",3,[("Set a 7 am alarm","v1"),("Start a five minute timer","v1")]),
        ("Keep",3,[("Log an update to Keep","v1"),("Start a new note","v1")]),
        ("Chrome",2,[("Open a new browser tab","v1"),("Open browser history","v1")]),
        ("Phone",2,[("Open recent calls","v1"),("Open the keypad","v1")]),
        ("Gmail",2,[("Search the inbox","v1"),("Open Gmail drafts","v1")])]
for app,count,rows in groups:
    d.line([(0,dp(y)),(dp(W),dp(y))],fill=HAIR,width=1); y+=12
    text(d,18,y,app,F(SANSB,12.5),NAVY)
    text(d,W-18-tw(d,str(count),F(MONO,10.5)),y+1,str(count),F(MONO,10.5),GRAY)
    y+=20
    for title,ver in rows:
        text(d,18,y,title,F(SANS,13.5),SLATE)
        text(d,240,y+1,ver,F(MONO,9.5),GRAY)
        chip(d,W-18-56,y-2,"shipped",NAVY,ICE,8.5)
        y+=22
finish(img,'/downloads/deck-5-library.png')
print("ok5")
