from PIL import Image, ImageDraw, ImageFont
NAVY="#0B2C4A"; NAVY2="#1B3F60"; ORANGE="#E06620"; OD="#B44E14"
ICE="#EEF5FA"; SAND="#FDF3E7"; SLATE="#1E293B"; GRAY="#64748B"
WHITE="#FFFFFF"; HAIR="#DCE4EC"; GREEN="#2E7D5B"; RED="#B23A2E"; TINT="#FBEDE9"
PAGE="#F4F8FB"
SANS="/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
SANSB="/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
MONO="/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf"
MONOB="/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf"
S=3
W=360; H=700
def dp(v): return int(round(v*S))
def F(p, sp): return ImageFont.truetype(p, int(round(sp*S)))
def screen(bg=PAGE):
    img=Image.new("RGB",(dp(W),dp(H)),bg); return img, ImageDraw.Draw(img)
def text(d,x,y,s,f,fill):
    d.text((dp(x),dp(y)),s,font=f,fill=fill)
def tw(d,s,f): return d.textlength(s,font=f)/S
def wrap(d,s,f,maxw):
    out=[]; line=""
    for w in s.split(" "):
        t=(line+" "+w).strip()
        if tw(d,t,f)<=maxw: line=t
        else:
            if line: out.append(line)
            line=w
    if line: out.append(line)
    return out
def para(d,x,y,s,f,fill,maxw,gap=1.6):
    for l in wrap(d,s,f,maxw):
        text(d,x,y,l,f,fill); y+=f.size/S+gap
    return y
def chip(d,x,y,s,fg,bg,sp=10,mono=True,pad=8,h=19):
    f=F(MONO if mono else SANS,sp); w=tw(d,s,f)
    d.rounded_rectangle([dp(x),dp(y),dp(x+w+pad*2),dp(y+h)],radius=dp(h/2),fill=bg)
    text(d,x+pad,y+(h-sp*1.2)/2,s,f,fg)
    return w+pad*2
def header(d,active=None,sub=None):
    d.rectangle([0,0,dp(W),dp(56)],fill=NAVY)
    text(d,18,15,"Hunar",F(SANSB,17),WHITE)
    if sub: text(d,18,37,sub,F(SANS,10),ICE)
    labs=["Model","Library","Runs"]; gap=16
    f=F(SANS,11)
    total=sum(tw(d,l,f) for l in labs)+gap*(len(labs)-1)
    x=W-18-total
    for lab in labs:
        text(d,x,19,lab,f,WHITE if lab==active else "#9FB6C9")
        x+=tw(d,lab,f)+gap
def mark(d,y=None):
    y = H-15 if y is None else y
    text(d,18,y,"Illustrative render of the Round 2 build, not a device capture.",F(SANS,8),GRAY)
def card(d,x,y,w,h,fill=WHITE,radius=20,stroke=HAIR):
    d.rounded_rectangle([dp(x),dp(y),dp(x+w),dp(y+h)],radius=dp(radius),fill=fill,outline=stroke,width=1)
def big(d,x,y,value,label,vcolor=WHITE,lcolor=ICE,sp=30):
    text(d,x,y,value,F(MONOB,sp),vcolor)
    text(d,x,y+sp*0.98,label,F(SANS,10.5),lcolor)

def finish(img, path, footnote=True, pad=14):
    px = img.load(); w,h = img.size
    bg = img.getpixel((w-1,h-1))
    last = h-1
    while last > 0:
        hit = False
        for x in range(0, w, 2):
            if px[x,last] != bg:
                hit = True; break
        if hit: break
        last -= 1
    crop_h = min(h, last + dp(12))
    extra = dp(18) if footnote else 0
    out = img.crop((0,0,w,crop_h+extra))
    if footnote:
        dd = ImageDraw.Draw(out)
        dd.text((dp(18), crop_h+dp(5)),
                "Illustrative render of the Round 2 build, not a device capture.",
                font=F(SANS,8), fill=GRAY)
    out.save(path)
    return out.size
