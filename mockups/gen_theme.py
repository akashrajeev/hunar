import os, subprocess
HERE=os.path.dirname(os.path.abspath(__file__)); HTML=os.path.join(HERE,'html')
os.makedirs(HTML,exist_ok=True)

def css(t):
    return f"""
*{{box-sizing:border-box;margin:0;padding:0}}
body{{font-family:'DejaVu Sans',sans-serif;background:{t['canvas']};color:{t['body']};-webkit-font-smoothing:antialiased}}
.wrap{{width:412px;padding:0 0 18px 0}}
.label{{font-size:9px;letter-spacing:1.3px;text-transform:uppercase;color:{t['muted']};font-weight:700}}
.mono{{font-family:'DejaVu Sans Mono',monospace}}
.hair{{height:1px;background:{t['hair']}}}
.row{{display:flex;align-items:center}}.grow{{flex:1}}
.navy{{color:{t['ink']}}}.orange{{color:{t['orange']}}}.gray{{color:{t['muted']}}}.green{{color:{t['green']}}}.red{{color:{t['red']}}}
.sysbar{{height:26px;display:flex;align-items:center;justify-content:space-between;padding:0 14px;font:10px 'DejaVu Sans Mono',monospace;color:{t['muted']}}}
.bubble{{background:{t['sand']};color:{t['body']};border-radius:6px;padding:8px 11px;max-width:78%;font-size:13px;margin:8px 0 8px auto}}
.trace{{border-left:2px solid {t['hair']};padding:2px 0 2px 10px;margin:6px 0}}
.trow{{display:flex;align-items:center;padding:6px 0;font:12px 'DejaVu Sans Mono',monospace;border-bottom:1px solid {t['hair_soft']}}}
.trow:last-child{{border-bottom:0}}
.trow.hot{{background:{t['sand']};margin:0 -6px;padding:7px 6px;border-left:2px solid {t['orange']}}}
.step{{width:30px;flex:none;color:{t['muted']}}}
.act{{font-weight:700;color:{t['ink']}}}
.sel{{color:{t['muted']};margin-left:6px}}
.res{{margin-left:auto;font-weight:700}}.ok{{color:{t['green']}}}.stop{{color:{t['red']}}}
.foot{{font:12.5px 'DejaVu Sans Mono',monospace;color:{t['ink']};background:{t['ice']};padding:7px 9px;margin:8px 0 0 0;border-radius:4px}}
.card{{background:{t['surface']};border:1px solid {t['hair']};border-radius:8px;padding:12px;margin:8px 0}}
.btn{{height:48px;display:flex;align-items:center;justify-content:center;font-size:12px;letter-spacing:1px;text-transform:uppercase;font-weight:700;border-radius:6px}}
.primary{{background:{t['btn']};color:{t['btn_text']}}}
.ghost{{background:transparent;color:{t['ink']};border:1px solid {t['hair']}}}
.code{{background:{t['code']};border:1px solid {t['hair']};border-radius:4px;font:10px/15px 'DejaVu Sans Mono',monospace;padding:7px 0;color:{t['body']}}}
.code .ln{{color:{t['muted']};display:inline-block;width:22px;text-align:right;padding-right:7px}}
.code .k{{color:{t['ink']}}}.code .s{{color:{t['green']}}}
.field{{height:44px;border:1px solid {t['hair']};border-radius:4px;display:flex;align-items:center;padding:0 10px;font:12.5px 'DejaVu Sans Mono',monospace;color:{t['body']};background:{t['surface']}}}
.bar{{border-top:1px solid {t['hair']};padding:8px 10px;display:flex;align-items:center;gap:8px;background:{t['canvas']}}}
.icon{{width:38px;height:38px;border:1px solid {t['hair']};border-radius:19px;display:flex;align-items:center;justify-content:center;font:13px 'DejaVu Sans Mono',monospace;color:{t['ink']}}}
.send{{width:38px;height:38px;border-radius:19px;background:{t['btn']};color:{t['btn_text']};display:flex;align-items:center;justify-content:center;font:14px 'DejaVu Sans Mono',monospace}}
.pill{{height:48px;border-radius:24px;background:{t['pill']};color:{t['pill_text']};display:inline-flex;align-items:center;gap:8px;padding:0 18px 0 14px;font:11.5px 'DejaVu Sans Mono',monospace;border:1px solid {t['pill_edge']}}}
.dot{{width:7px;height:7px;border-radius:50%;background:{t['orange']}}}
.strip{{position:relative;z-index:3;height:34px;background:{t['pill']};color:{t['pill_text']};display:flex;align-items:center;padding:0 14px;font:12px 'DejaVu Sans Mono',monospace}}
.scrim{{position:absolute;inset:0;background:{t['scrim']}}}
.frame{{position:relative;width:412px;overflow:hidden;border-bottom:1px solid {t['hair']}}}
.keep{{position:absolute;inset:0;background:{t['keepbg']}}}
.keeptxt{{position:absolute;left:14px;top:36px;font:12.5px 'DejaVu Sans Mono',monospace;color:{t['keepink']}}}
.keepkb{{position:absolute;left:0;right:0;bottom:0;height:120px;background:{t['keepkb']}}}
.flabel{{padding:8px 14px 6px;display:flex;align-items:center;gap:8px;position:absolute;top:0;left:0;right:0;z-index:4;background:inherit}}
"""

LIGHT = dict(canvas='#FFFFFF', surface='#FFFFFF', body='#1E293B', ink='#0B2C4A', muted='#64748B',
             hair='#DCE4EC', hair_soft='#F1F5F9', orange='#E06620', green='#2E7D5B', red='#B23A2E',
             sand='#FDF3E7', ice='#EEF5FA', code='#F4F8FB', btn='#0B2C4A', btn_text='#FFFFFF',
             pill='#0B2C4A', pill_text='#FFFFFF', pill_edge='#0B2C4A', scrim='rgba(11,44,74,0.18)',
             keepbg='#F7F8FA', keepink='#3C4043', keepkb='#EEF0F3')
DARK = dict(canvas='#0E1A24', surface='#162836', body='#E8EEF4', ink='#EEF5FA', muted='#93A4B4',
            hair='#24384A', hair_soft='#1B2C3A', orange='#F5823C', green='#4FBF92', red='#E87364',
            sand='#22303B', ice='#14212C', code='#101F2B', btn='#F5823C', btn_text='#12181E',
            pill='#16283A', pill_text='#EEF5FA', pill_edge='#2C4457', scrim='rgba(4,9,14,0.55)',
            keepbg='#121417', keepink='#D6D9DD', keepkb='#1B1E22')

def page(t, body):
    return f"<!doctype html><html><head><meta charset='utf-8'><style>{css(t)}</style></head><body>{body}</body></html>"

def trace_rows(t, hot_guard=False):
    if hot_guard:
        rows=[("s1","launch_app","com.google.android.keep","ok 610ms","ok",False),
              ("g1","guard","ime_covers_target","fired","ok",True),
              ("s2","tap","id=new_note_button","ok 170ms","ok",False),
              ("s3","type","id=editable_title","ok 240ms","ok",False),
              ("s4","type","id=edit_note_text","ok 250ms","ok",False)]
    else:
        rows=[("s1","launch_app","com.google.android.keep","ok 620ms","ok",False),
              ("s2","tap","id=new_note_button","ok 180ms","ok",False),
              ("s3","type","id=editable_title","ok 240ms","ok",False),
              ("s4","type","id=edit_note_text","stop","stop",False)]
    out=["<div class='trace'>"]
    for step,act,sel,res,cls,hot in rows:
        out.append(f"<div class='trow{' hot' if hot else ''}'><span class='step'>{step}</span>"
                   f"<span class='act'>{act}</span><span class='sel'>{sel}</span>"
                   f"<span class='res {cls}'>{res}</span></div>")
    out.append("</div>")
    return "".join(out)

def chat(t):
    body = f"""
<div class='wrap'>
  <div class='sysbar'><span>16:41</span><span>5G&nbsp;&nbsp;86%</span></div>
  <div class='row' style='padding:11px 14px'><div class='grow navy' style='font-size:16px;font-weight:700'>Hunar</div>
    <div class='mono gray' style='font-size:9.5px'>LIBRARY&nbsp;&nbsp;&nbsp;RUNS</div></div>
  <div class='hair'></div>
  <div style='padding:8px 14px 0'>
    <div class='bubble'>log my packed order to Keep</div>
    {trace_rows(t, False)}
    <div class='card' style='border-left:3px solid {t['orange']};background:{t['sand']};margin:8px 0'>
      <div class='label' style='color:{t['orange']}'>Paused - guide it once</div>
      <div style='font-size:15px;font-weight:700;color:{t['ink']};margin-top:3px'>soft keyboard covers the note field</div>
      <div class='mono gray' style='font-size:10.5px;margin-top:4px'>field y=1480-1620, IME top y=1420. Not tapping through it.</div>
    </div>
    <div class='bubble'>hide the keyboard, then type</div>
    <div class='card'>
      <div class='row'><div class='grow label' style='color:{t['orange']}'>Staged guard - v1 to v2</div>
        <div class='mono gray' style='font-size:9px'>rule - g1 - 0 MB LLM</div></div>
      <div style='font-size:12.5px;margin:6px 0 8px;color:{t['body']}'>failed once: keyboard covered edit_note_text; hiding it before typing</div>
      <div class='code'>
        <div><span class='ln'>1</span><span class='k'>guards:</span></div>
        <div><span class='ln'>2</span>&nbsp;&nbsp;<span class='k'>- id:</span> &lt;new&gt;</div>
        <div><span class='ln'>3</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class='k'>attached_to:</span> s4</div>
        <div><span class='ln'>4</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class='k'>when:</span> {{ condition: <span class='s'>ime_covers_target</span> }}</div>
        <div><span class='ln'>5</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class='k'>do:</span> [ hide_keyboard, retry_step ]</div>
        <div><span class='ln'>6</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class='k'>verify:</span> {{ condition: <span class='s'>node_visible_above_ime</span> }}</div>
      </div>
      <div style='height:9px'></div>
      <div class='btn primary'>Approve guard</div><div style='height:6px'></div><div class='btn ghost'>Cancel</div>
    </div>
    <div class='row' style='padding:4px 0 2px'><span class='mono green' style='font-size:10.5px'>committed v2</span>
      <span class='mono gray' style='font-size:9.5px;margin-left:8px'>sha256 3b7d9e12c4aa</span>
      <span class='mono gray' style='font-size:9.5px;margin-left:auto'>ledger</span></div>
    <div class='bubble'>run it again</div>
    {trace_rows(t, True)}
    <div class='foot'>0 MB LLM &nbsp; 0 tokens &nbsp; 4.2s &nbsp; 214 &rarr; 6 rows</div>
  </div>
  <div class='bar'><div class='icon'>+</div><div class='field grow' style='border:0;color:{t['muted']}'>Message Hunar</div>
    <div class='icon'>mic</div><div class='send'>&#8593;</div></div>
</div>"""
    return page(t, body)

def overlay(t):
    frames = []
    frames.append(f"""<div class='frame' style='height:292px'><div class='keep'><div class='keeptxt'>Take a note...</div></div>
      <div class='flabel'><span class='label'>Idle</span><span class='mono gray' style='font-size:9px'>48dp, draggable, edge snap</span></div>
      <div style='position:absolute;right:12px;bottom:26px'><div class='pill'><span class='dot'></span>Hunar - idle</div></div>
      <div class='mono gray' style='position:absolute;left:14px;bottom:16px;font-size:9.5px'>tap opens the thread - drag snaps to the nearer edge</div></div>""")
    frames.append(f"""<div class='frame' style='height:292px'><div class='keep'><div class='keeptxt'>Order 4471 packed</div></div>
      <div class='flabel'><span class='label'>Running</span><span class='mono gray' style='font-size:9px'>thin strip, not touchable</span></div>
      <div class='strip' style='margin-top:30px'>s2 tap id=new_note_button &nbsp;&middot;&nbsp; 2 of 4</div>
      <div class='keepkb'></div>
      <div class='mono gray' style='position:absolute;left:14px;bottom:16px;font-size:9.5px'>the pill has become the strip - one object, one position</div></div>""")
    frames.append(f"""<div class='frame' style='height:350px'><div class='keep'><div class='keeptxt'>Order 4471 packed</div></div><div class='keepkb'></div>
      <div class='flabel'><span class='label'>Paused</span><span class='mono gray' style='font-size:9px'>card docked to the free half, scrim behind</span></div>
      <div class='scrim' style='top:60px'></div>
      <div style='position:absolute;left:12px;right:12px;top:74px;background:{t['surface']};border:1px solid {t['hair']};border-radius:8px;padding:12px'>
        <div class='row'><div class='grow label' style='color:{t['orange']}'>Paused - guide it once</div><div class='mono gray' style='font-size:9px'>IME_OCCLUSION</div></div>
        <div style='font-size:14.5px;font-weight:700;color:{t['ink']};margin-top:4px'>soft keyboard covers the note field</div>
        <div class='mono gray' style='font-size:10px;margin-top:4px'>field y=1480-1620, IME top y=1420</div>
        <div style='height:9px'></div>
        <div class='btn primary'>Speak the fix</div>
        <div style='height:7px'></div>
        <div class='field'>or type it here</div>
      </div></div>""")
    frames.append(f"""<div class='frame' style='height:420px'><div class='keep'><div class='keeptxt'>Order 4471 packed</div></div>
      <div class='flabel'><span class='label'>Staged</span><span class='mono gray' style='font-size:9px'>same object, next state</span></div>
      <div class='scrim' style='top:60px'></div>
      <div style='position:absolute;left:12px;right:12px;top:74px;background:{t['surface']};border:1px solid {t['hair']};border-radius:8px;padding:12px'>
        <div class='row'><div class='grow label' style='color:{t['orange']}'>Staged guard - v1 to v2</div><div class='mono gray' style='font-size:9px'>0 MB LLM</div></div>
        <div style='font-size:12.5px;color:{t['body']};margin:5px 0 8px'>hiding the keyboard before typing into the note field</div>
        <div class='code'><div><span class='ln'>1</span><span class='k'>guards:</span></div>
          <div><span class='ln'>2</span>&nbsp;&nbsp;<span class='k'>- attached_to:</span> s4</div>
          <div><span class='ln'>3</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class='k'>when:</span> {{ condition: <span class='s'>ime_covers_target</span> }}</div>
          <div><span class='ln'>4</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class='k'>do:</span> [ hide_keyboard, retry_step ]</div></div>
        <div style='height:9px'></div>
        <div class='btn primary'>Approve guard</div><div style='height:6px'></div><div class='btn ghost'>Cancel</div>
      </div></div>""")
    head = (f"<div style='padding:14px 14px 6px'><div class='label'>Overlay - four states, one object</div>"
            f"<div class='mono gray' style='font-size:9.5px;margin-top:3px'>TYPE_ACCESSIBILITY_OVERLAY - never focusable except during text entry - 140 ms fade and 8dp rise between states</div></div>")
    return page(t, "<div class='wrap'>" + head + "".join(frames) + "</div>")

for name, t in [('I-overlay-light', LIGHT), ('J-overlay-dark', DARK)]:
    open(os.path.join(HTML,name+'.html'),'w').write(overlay(t))
for name, t in [('K-chat-dark', DARK), ('L-chat-light', LIGHT)]:
    open(os.path.join(HTML,name+'.html'),'w').write(chat(t))

for name, h in [('I-overlay-light',1470),('J-overlay-dark',1470),('K-chat-dark',915),('L-chat-light',915)]:
    out=os.path.join(HERE,name+'.png')
    subprocess.run(['google-chrome','--headless=new','--disable-gpu','--no-sandbox','--hide-scrollbars',
                    '--force-device-scale-factor=2','--window-size=412,%d'%h,'--screenshot='+out,
                    'file://'+os.path.join(HTML,name+'.html')],check=True,capture_output=True)
    print(name, os.path.getsize(out))
