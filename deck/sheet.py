import sys; sys.path.insert(0,'/tmp/deck')
from deck import *
files=['deck-1-entry','deck-2-slow-path','deck-3-correction','deck-4-guard']
ims=[Image.open('/downloads/%s.png'%f) for f in files]
Ht=int(dp(300))
scaled=[]
for im in ims:
    w=int(im.width*Ht/im.height); scaled.append(im.resize((w,Ht),Image.LANCZOS))
gap=int(dp(26))
total=sum(s.width for s in scaled)+gap*(len(scaled)-1)+int(dp(80))
img=Image.new("RGB",(total,Ht+int(dp(120))),NAVY); d=ImageDraw.Draw(img)
text(d,40,30,"Hunar  \u00b7  one job, one correction, then zero tokens",F(SANSB,20),WHITE)
text(d,40,62,"Illustrative render of the Round 2 build, not a device capture.",F(SANS,10),ICE)
x=int(dp(40)); y=int(dp(86))
for s in scaled:
    img.paste(s,(x,y)); x+=s.width+gap
img.save('/downloads/deck-7-sheet.png')
print("sheet", img.size)
