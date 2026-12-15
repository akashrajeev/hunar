import os, subprocess, base64
HERE = os.path.dirname(os.path.abspath(__file__)); HTML = os.path.join(HERE,'html')
os.makedirs(HTML, exist_ok=True)
thumb = 'data:image/png;base64,' + base64.b64encode(open(os.path.join(HERE,'shot-thumb.png'),'rb').read()).decode()

CSS = """
*{box-sizing:border-box;margin:0;padding:0}
html,body{width:412px;height:915px;overflow:hidden}
body{font-family:'DejaVu Sans',sans-serif;color:#1E293B;background:#fff;-webkit-font-smoothing:antialiased}
.screen{width:412px;height:915px;position:relative;background:#fff;display:flex;flex-direction:column}
.sysbar{height:28px;display:flex;align-items:center;justify-content:space-between;padding:0 14px;font:10px 'DejaVu Sans Mono',monospace;color:#64748B;flex:none}
.label{font-size:9px;letter-spacing:1.3px;text-transform:uppercase;color:#64748B;font-weight:700}
.mono{font-family:'DejaVu Sans Mono',monospace}
.navy{color:#0B2C4A}.orange{color:#E06620}.odark{color:#B44E14}.gray{color:#64748B}.green{color:#2E7D5B}.red{color:#B23A2E}
.hair{height:1px;background:#DCE4EC}
.thread{flex:1;overflow:hidden;padding:0 14px;display:flex;flex-direction:column;justify-content:flex-end}
.row{display:flex;align-items:center}
.grow{flex:1}
.trace{border-left:2px solid #DCE4EC;padding:2px 0 2px 10px;margin:8px 0}
.trow{display:flex;align-items:baseline;padding:3px 0;font:10.5px 'DejaVu Sans Mono',monospace;border-bottom:1px solid #F1F5F9}
.trow:last-child{border-bottom:0}
.step{width:26px;flex:none;color:#9AA9B8}.tstamp{width:56px;flex:none;color:#9AA9B8}
.act{color:#0B2C4A;font-weight:700}
.sel{color:#64748B}
.res{margin-left:auto;white-space:nowrap;padding-left:8px}
.ok{color:#2E7D5B}.stop{color:#B23A2E}
.user{align-self:flex-end;background:#FDF3E7;border-radius:6px;padding:8px 11px;max-width:78%;font-size:13px;margin:10px 0 10px auto}
.paused{border-left:3px solid #E06620;background:#FDF3E7;padding:9px 11px;margin:6px 0}
.guard{border:1px solid #C3D0DC;border-radius:6px;padding:11px 12px;margin:8px 0;background:#fff}
.btn{height:44px;display:flex;align-items:center;justify-content:center;font-size:11.5px;letter-spacing:1px;text-transform:uppercase;font-weight:700;border-radius:5px}
.primary{background:#0B2C4A;color:#fff}.ghost{background:#fff;color:#0B2C4A;border:1px solid #C3D0DC}
.code{background:#F4F8FB;border:1px solid #DCE4EC;border-radius:4px;font:10px/15px 'DejaVu Sans Mono',monospace;padding:7px 0}
.code .ln{color:#9AA9B8;display:inline-block;width:22px;text-align:right;padding-right:7px}
.code .k{color:#0B2C4A}.code .s{color:#2E7D5B}.code .plus{color:#2E7D5B}
.field{height:40px;border:1px solid #C3D0DC;border-radius:4px;display:flex;align-items:center;padding:0 10px;font:12px 'DejaVu Sans Mono',monospace;color:#1E293B}
.bar{flex:none;border-top:1px solid #DCE4EC;padding:8px 10px;display:flex;align-items:center;gap:8px;background:#fff}
.icon{width:38px;height:38px;border:1px solid #C3D0DC;border-radius:19px;display:flex;align-items:center;justify-content:center;font:15px 'DejaVu Sans Mono',monospace;color:#0B2C4A;flex:none}
.send{width:38px;height:38px;border-radius:19px;background:#0B2C4A;color:#fff;display:flex;align-items:center;justify-content:center;font:15px 'DejaVu Sans Mono',monospace;flex:none}
.sheet{border-top:1px solid #DCE4EC;padding:6px 0;background:#F7F9FB}
.sheet .item{padding:9px 16px;font:12px 'DejaVu Sans Mono',monospace;color:#0B2C4A}
"""

def page(body):
    return f"<!doctype html><html><head><meta charset='utf-8'><style>{CSS}</style></head><body><div class='screen'>{body}</div></body></html>"

def sysbar(t="16:41"):
    return f"<div class='sysbar'><span>{t}</span><span>5G&nbsp;&nbsp;86%</span></div>"

def header(right="LIBRARY&nbsp;&nbsp;&nbsp;RUNS"):
    return (f"<div class='row' style='padding:11px 14px;border-bottom:1px solid #DCE4EC'>"
            f"<div class='grow navy' style='font-size:15px;font-weight:700;letter-spacing:.6px'>Hunar</div>"
            f"<div class='mono gray' style='font-size:9.5px;letter-spacing:.6px'>{right}</div></div>")

def trace(rows, meta=None):
    out = ["<div class='trace'>"]
    for step, act, sel, res, cls in rows:
        out.append(f"<div class='trow'><span class='step'>{step}</span><span class='act'>{act}</span>"
                   f"<span class='sel' style='margin-left:6px'>{sel}</span>"
                   f"<span class='res {cls}'>{res}</span></div>")
    out.append("</div>")
    if meta:
        out.append(f"<div class='mono gray' style='font-size:9.5px;margin:-4px 0 8px 12px'>{meta}</div>")
    return "".join(out)

def guard_card(title_meta="rule - g1 - 0 MB LLM", lines=None):
    lines = lines or [
        ("1","guards:","k"),("2","  - id: &lt;new&gt;","k"),("3","    attached_to: s4","k"),
        ("4","    phase: pre","k"),("5","    when: { condition: ime_covers_target }","k"),
        ("6","    do: [ hide_keyboard, retry_step ]","k"),
        ("7","    verify: { condition: node_visible_above_ime }","k"),
    ]
    code = "".join(f"<div><span class='ln'>{n}</span><span class='{c}'>{t}</span></div>" for n,t,c in lines)
    return (f"<div class='guard'><div class='row'><div class='grow label' style='color:#E06620'>Staged guard - v1 to v2</div>"
            f"<div class='mono gray' style='font-size:9px'>{title_meta}</div></div>"
            f"<div style='font-size:12px;margin:6px 0 8px'>failed once: soft keyboard covered edit_note_text; hiding it before typing</div>"
            f"<div class='code'>{code}</div>"
            f"<div style='height:9px'></div><div class='btn primary'>Approve guard</div>"
            f"<div style='height:6px'></div><div class='btn ghost'>Cancel</div></div>")

def bar(with_sheet=False, sheet_open=False):
    sheet = ""
    if with_sheet:
        sheet = ("<div class='sheet'>"
                 "<div class='item'>Camera photo</div><div class='hair'></div>"
                 "<div class='item'>Screenshot</div><div class='hair'></div>"
                 "<div class='item gray'>Attach a file</div></div>")
    return (sheet + "<div class='bar'><div class='icon'>+</div>"
            "<div class='field grow' style='border:0;padding-left:4px;color:#64748B'>Message Hunar</div>"
            "<div class='icon'>&#9835;</div><div class='send'>&#8593;</div></div>")

HIST = ("<div class='user'>save this message as a note</div>"
        + trace([("s1","launch_app","com.google.android.keep","ok 640ms","ok"),
                 ("s2","tap","id=new_note_button","ok 190ms","ok"),
                 ("s3","type","id=editable_title","ok 230ms","ok")],
                "0 MB LLM - done in 3.8s")
        + "<div class='mono gray' style='font-size:9px;margin:-4px 0 10px 12px'>run 2 - v2 - guard g1 fired</div>")

F_HIST = ("<div class='trow' style='border-top:1px solid #F1F5F9'><span class='tstamp'>16:40:31</span>"
          "<span class='gray' style='width:30px;flex:none'>you</span>"
          "<span class='mono' style='font-size:10.5px'>save this message as a note</span>"
          "<span class='res ok'>ok 3.8s</span></div>"
          "<div class='trow'><span class='tstamp'>16:40:32</span><span class='gray' style='width:30px;flex:none'>run2</span>"
          "<span class='mono' style='font-size:10.5px;color:#64748B'>v2 - guard g1 fired - 0 MB LLM</span>"
          "<span class='res ok'>done</span></div>")

# ---------------- E: trace thread with bubbles ----------------
E = sysbar() + header() + "<div class='thread'>" + HIST + \
    "<div class='user'>log my packed order to Keep</div>" + \
    trace([("s1","launch_app","com.google.android.keep","ok 620ms","ok"),
           ("s2","tap","id=new_note_button","ok 180ms","ok"),
           ("s3","type","id=editable_title","ok 240ms","ok"),
           ("s4","type","id=edit_note_text","stop","stop")],
          "screen read: 214 nodes -> 6 rows, 148 chars, 14 ms") + \
    "<div class='paused'><div class='label' style='color:#B44E14'>Paused - guide it once</div>" \
    "<div style='font-size:13px;font-weight:700;color:#0B2C4A;margin-top:4px'>soft keyboard covers the note field</div>" \
    "<div class='mono gray' style='font-size:9.5px;margin-top:4px'>field y=1480-1620, IME top y=1420 - not tapping through it</div></div>" + \
    "<div style='margin-top:8px'><div class='label'>Your fix</div>" \
    "<div class='field' style='margin-top:5px'>hide the keyboard, then type</div>" \
    "<div style='display:flex;gap:8px;margin-top:7px'>" \
    "<div class='btn ghost' style='flex:1'>Speak</div><div class='btn primary' style='flex:1.6'>Compile guard</div></div></div>" + \
    "</div>" + bar()

# ---------------- F: terminal column ----------------
rows = [("16:41:02","you","log my packed order to Keep","navy"),
        ("16:41:03","s1","launch_app com.google.android.keep","gray","ok 620ms"),
        ("16:41:04","s2","tap id=new_note_button","gray","ok 180ms"),
        ("16:41:04","s3","type id=editable_title \"Order 4471 packed\"","gray","ok 240ms"),
        ("16:41:05","s4","type id=edit_note_text","gray","stop")]
trows = "".join(
    (f"<div class='trow'><span class='tstamp'>{t[0][-5:]}</span>"
     f"<span class='{ 'navy' if t[1]=='you' else 'gray'}' style='width:30px;flex:none'>{t[1]}</span>"
     f"<span class='mono' style='font-size:10.5px;color:#1E293B'>{t[2]}</span>"
     f"<span class='res ok'>{t[4] if len(t)>4 else ''}</span></div>")
    for t in rows)
F = sysbar() + header("THREAD&nbsp;&nbsp;&nbsp;RUNS&nbsp;&nbsp;&nbsp;LIBRARY") + "<div class='thread' style='padding:0 12px'>" + \
    "<div class='mono gray' style='font-size:9px;letter-spacing:1.2px;padding:8px 0 4px'>RUN 3 &nbsp; log_update_to_keep &nbsp; v1 &nbsp; 0 guards</div>" + \
    f"<div>{F_HIST}{trows}</div>" + \
    "<div class='mono gray' style='font-size:9.5px;padding:6px 0 2px'>214 nodes -> 6 rows, 148 chars, 14 ms</div>" + \
    "<div class='paused' style='margin:8px -12px;padding:9px 14px'><span class='mono' style='font-size:10px;color:#B44E14'>!</span>" \
    "<span style='font-size:13px;font-weight:700;color:#0B2C4A;margin-left:6px'>Paused - soft keyboard covers the note field</span>" \
    "<div class='mono gray' style='font-size:9.5px;margin-top:3px'>field y=1480-1620, IME top y=1420. Not tapping through it.</div></div>" + \
    "<div class='mono' style='font-size:11px;color:#0B2C4A;padding:6px 0'>fix &gt; <span style='color:#1E293B'>hide the keyboard, then type</span><span style='color:#E06620'>_</span></div>" + \
    "<div class='row' style='gap:8px;padding:4px 0 10px'><div class='btn ghost' style='flex:1'>Speak</div><div class='btn primary' style='flex:1.6'>Compile guard</div></div>" + \
    "</div>" + \
    "<div class='bar'><div class='icon' style='border:0;width:auto;font-size:12px'>fix&nbsp;&gt;</div>" \
    "<div class='field grow' style='border:0;color:#64748B'>or type a message</div><div class='icon'>+</div><div class='send'>&#8593;</div></div>"

# ---------------- G: inspector table + image turn ----------------
G = sysbar() + header("THREAD&nbsp;&nbsp;&nbsp;RUNS&nbsp;&nbsp;&nbsp;LIBRARY") + "<div class='thread'>" + HIST + \
    "<div class='user'>log my packed order to Keep</div>" + \
    "<div style='border:1px solid #DCE4EC;border-radius:6px;margin:6px 0 8px;overflow:hidden'>" + \
    "<div class='row' style='background:#EEF5FA;padding:6px 9px'><div class='label' style='width:26px'>#</div>" \
    "<div class='label' style='width:74px'>Action</div><div class='label grow'>Target</div><div class='label' style='width:56px;text-align:right'>Result</div></div>" + \
    "".join(f"<div class='row' style='padding:5px 9px;border-top:1px solid #F1F5F9;font:10.5px DejaVu Sans Mono,monospace'>"
            f"<span class='step'>{a}</span><span class='act' style='width:74px'>{b}</span>"
            f"<span class='sel grow'>{c}</span><span class='res {e}' style='width:56px;text-align:right'>{d}</span></div>"
            for a,b,c,d,e in [("s1","launch_app","com.google.android.keep","ok","ok"),
                              ("s2","tap","id=new_note_button","ok","ok"),
                              ("s3","type","id=editable_title","ok","ok"),
                              ("s4","type","id=edit_note_text","stop","stop")]) + "</div>" + \
    "<div class='paused'><div class='row'><div class='grow label' style='color:#B44E14'>Paused</div>" \
    "<div class='mono gray' style='font-size:9px'>IME_OCCLUSION</div></div>" \
    "<div style='font-size:13px;font-weight:700;color:#0B2C4A;margin-top:3px'>soft keyboard covers the note field</div></div>" + \
    guard_card() + "</div>" + bar()

# ---------------- H: after approval + image turn + attach sheet ----------------
H = sysbar("16:44") + header("THREAD&nbsp;&nbsp;&nbsp;RUNS&nbsp;&nbsp;&nbsp;LIBRARY") + "<div class='thread'>" + HIST + \
    "<div class='row' style='padding:7px 0;border-bottom:1px solid #F1F5F9'>" \
    "<span class='mono green' style='font-size:10.5px'>committed</span>" \
    "<span class='mono gray' style='font-size:10px;margin-left:8px'>v2 &nbsp; sha256 3b7d9e12c4aa</span>" \
    "<span class='mono gray' style='font-size:9.5px;margin-left:auto'>ledger</span></div>" + \
    "<div class='user'>run it again</div>" + \
    trace([("s1","launch_app","com.google.android.keep","ok 610ms","ok"),
           ("g1","guard","ime_covers_target -> hide_keyboard","fired","ok"),
           ("s2","tap","id=new_note_button","ok 170ms","ok"),
           ("s4","type","id=edit_note_text","ok 250ms","ok")],
          "0 MB LLM - 0 tokens - done in 4.2s - screen read 214 -> 6 rows") + \
    f"<div class='user' style='background:#fff;border:1px solid #DCE4EC;padding:7px'>" \
    f"<img src='{thumb}' style='width:150px;border-radius:3px;display:block'>" \
    f"<div class='mono gray' style='font-size:9.5px;margin-top:5px'>screenshot - 412x915</div></div>" + \
    "<div class='trace'><div class='trow'><span class='step'>-</span><span class='act gray'>vision</span>" \
    "<span class='sel' style='margin-left:6px'>no vision model in this build</span>" \
    "<span class='res stop'>slot</span></div></div>" + \
    "<div class='mono gray' style='font-size:9.5px;margin:-2px 0 8px 12px'>the 4B is text only, so I can show this image in the thread but not read it. Screen text still works.</div>" + \
    "</div>" + bar(with_sheet=True)

for name, body in {'E-trace-thread':E, 'F-terminal-column':F, 'G-inspector':G, 'H-after-approval':H}.items():
    open(os.path.join(HTML,name+'.html'),'w').write(page(body))
    out = os.path.join(HERE,name+'.png')
    subprocess.run(['google-chrome','--headless=new','--disable-gpu','--no-sandbox','--hide-scrollbars',
                    '--force-device-scale-factor=2','--window-size=412,915','--screenshot='+out,
                    'file://'+os.path.join(HTML,name+'.html')], check=True, capture_output=True)
    print(name, os.path.getsize(out))
