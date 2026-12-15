import sys; sys.path.insert(0,'/tmp/deck')
from deck import *
img,d = screen(); header(d,active="Library")
y=70
card(d,16,y,328,430,fill=WHITE,radius=20)
text(d,34,y+18,"Guard ready  \u00b7  v1 \u2192 v2",F(SANSB,13.5),ORANGE)
y2=para(d,34,y+44,"I failed once: soft keyboard covered edit_note_text. Now I hide the keyboard before typing.",F(SANS,13.5),SLATE,292)+14
lines=["version: 2","guards:","- id: g1","  attached_to: s4","  when:","    condition: ime_covers_target",
       "  do:","  - action: hide_keyboard","  - action: retry_step","  verify:","    condition: node_visible_above_ime"]
d.rounded_rectangle([dp(34),dp(y2),dp(310),dp(y2+158)],radius=dp(14),fill=ICE)
ly=y2+13
for ln in lines:
    text(d,44,ly,"+ "+ln,F(MONO,9.5),OD if "hide_keyboard" in ln else NAVY); ly+=13
y2+=170
d.rounded_rectangle([dp(34),dp(y2),dp(310),dp(y2+52)],radius=dp(16),fill=NAVY)
text(d,34+(276-tw(d,"Approve guard",F(SANSB,14)))/2,y2+17,"Approve guard",F(SANSB,14),WHITE)
y2+=62
d.rounded_rectangle([dp(34),dp(y2),dp(310),dp(y2+48)],radius=dp(16),fill=ICE)
text(d,34+(276-tw(d,"Not now",F(SANS,13.5)))/2,y2+15,"Not now",F(SANS,13.5),NAVY)
y+=446
para(d,18,y,"One tap writes v2 and appends a SHA-256 line to the ledger. The next run needs no model.",F(SANS,11.5),GRAY,324)
finish(img,'/downloads/deck-4-guard.png')
print("ok4")
