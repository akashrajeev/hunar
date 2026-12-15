import os, subprocess
HERE = os.path.dirname(os.path.abspath(__file__))
HTML = os.path.join(HERE, 'html')
os.makedirs(HTML, exist_ok=True)

BASE = """
*{box-sizing:border-box;margin:0;padding:0}
html,body{width:412px}
body{font-family:'DejaVu Sans',sans-serif;color:#1E293B;background:#fff;-webkit-font-smoothing:antialiased}
.screen{width:412px;position:relative;background:#fff;padding-bottom:14px}
.mono{font-family:'DejaVu Sans Mono',monospace}
.row{display:flex;align-items:center}.grow{flex:1}
.navy{color:#0B2C4A}.orange{color:#E06620}.gray{color:#64748B}.green{color:#2E7D5B}.red{color:#B23A2E}
.hdr{display:flex;align-items:center;padding:14px 18px 10px}
.hdr .name{font-size:17px;font-weight:700;color:#0B2C4A;letter-spacing:-.2px}
.hdr .links{font-size:12.5px;color:#64748B}
.hdr .links span{margin-left:16px}
.thread{padding:4px 18px 0}
.msg{font-size:15px;line-height:1.5;color:#1E293B}
.who{font-size:12.5px;font-weight:700;color:#0B2C4A;margin-bottom:3px}
.sum{display:inline-flex;align-items:center;gap:6px;margin-top:7px;font-size:12.5px;color:#64748B}
.sum b{color:#0B2C4A;font-weight:700}
.pill-in{height:52px;border-radius:26px;border:1px solid #E3E9EF;display:flex;align-items:center;padding:0 8px 0 18px;color:#8A97A6;font-size:14.5px}
.bar{display:flex;align-items:center;gap:10px;padding:10px 14px 6px}
.ic{width:44px;height:44px;border-radius:22px;background:#F3F6F9;display:flex;align-items:center;justify-content:center;color:#0B2C4A;font-size:17px}
.send{width:44px;height:44px;border-radius:22px;background:#0B2C4A;color:#fff;display:flex;align-items:center;justify-content:center;font-size:17px}
.btn{height:54px;border-radius:16px;display:flex;align-items:center;justify-content:center;font-size:15px;font-weight:700}
.primary{background:#0B2C4A;color:#fff}.soft{background:#F1F5F9;color:#0B2C4A}
.code{background:#F7FAFC;border-radius:14px;font:11.5px/18px 'DejaVu Sans Mono',monospace;padding:12px 14px;margin-top:10px;color:#1E293B}
.code .k{color:#0B2C4A;font-weight:700}
"""

HEAD = ("<div class='hdr'><div class='name grow'>Hunar</div>"
        "<div class='links'><span>Library</span><span>Runs</span></div></div>")

BAR = ("<div class='bar'><div class='ic'>+</div><div class='pill-in grow'>Message Hunar</div>"
       "<div class='ic'>mic</div><div class='send'>&#8593;</div></div>")

M_CSS = """
.bub{background:#FDF3E7;border-radius:18px;padding:11px 15px;font-size:15px;line-height:1.45;max-width:78%;margin-left:auto}
.turn{margin:18px 0}
.card{background:#fff;border-radius:20px;box-shadow:0 2px 10px rgba(11,44,74,.07),0 1px 2px rgba(11,44,74,.05);padding:16px 18px}
.steps{margin-top:12px}
.step{display:flex;align-items:baseline;padding:9px 0;font-size:14px;line-height:1.4}
.step .a{font-weight:700;color:#0B2C4A;width:110px;flex:none}
.step .t{color:#64748B;flex:1}
.step .r{font-size:13px;font-weight:700}
.dotm{width:7px;height:7px;border-radius:4px;background:#2E7D5B;margin-right:9px;flex:none}
.fail{background:#FBEDE9;border-radius:16px;padding:14px 16px;margin-top:10px}
.inp{height:52px;border-radius:16px;background:#fff;display:flex;align-items:center;padding:0 16px;color:#8A97A6;font-size:14.5px;margin-top:12px}
"""

M = HEAD + """
<div class='thread'>
  <div class='bub'>Log my packed order to Keep</div>
  <div class='turn'>
    <div class='who'>Hunar</div>
    <div class='msg'>Added it. The note is called &ldquo;Order 4471 packed&rdquo;.</div>
    <div class='sum'><b>4 steps</b> &middot; 1.4s &middot; screen read 214 &rarr; 6 rows <span style='font-size:11px'>&#8964;</span></div>
  </div>
  <div class='turn'>
    <div class='who'>Hunar</div>
    <div class='msg'>I stopped at the note field. The keyboard is covering it, so I did not tap through it.</div>
    <div class='steps'>
      <div class='step'><span class='dotm'></span><span class='a'>Opened Keep</span><span class='t'>com.google.android.keep</span><span class='r green'>ok</span></div>
      <div class='step'><span class='dotm'></span><span class='a'>Tapped</span><span class='t'>new_note_button</span><span class='r green'>ok</span></div>
      <div class='step'><span class='dotm'></span><span class='a'>Typed the title</span><span class='t'>editable_title</span><span class='r green'>ok</span></div>
      <div class='step'><span class='dotm' style='background:#B23A2E'></span><span class='a'>Typed the body</span><span class='t'>edit_note_text</span><span class='r red'>stopped</span></div>
    </div>
    <div class='fail'>
      <div style='font-size:15.5px;font-weight:700;color:#0B2C4A'>Soft keyboard covers the note field</div>
      <div style='font-size:13px;color:#64748B;margin-top:3px'>field y=1480&ndash;1620, keyboard top y=1420</div>
      <div class='inp'>Say what to do differently&hellip;</div>
      <div style='display:flex;gap:10px;margin-top:10px'>
        <div class='btn primary' style='flex:1'>Speak</div><div class='btn soft' style='flex:1'>Type</div>
      </div>
    </div>
    <div class='card' style='margin-top:14px'>
      <div style='font-size:13px;font-weight:700;color:#E06620'>Guard ready &middot; v1 &rarr; v2</div>
      <div style='font-size:14.5px;margin-top:5px;line-height:1.45'>Hide the keyboard before typing into the note field. This error will not come back.</div>
      <div class='code'>
        <div><span class='k'>when</span> keyboard covers edit_note_text</div>
        <div><span class='k'>do</span> &nbsp; hide_keyboard, then retry</div>
        <div><span class='k'>why</span> &nbsp;failed once at 16:41</div>
      </div>
      <div style='height:12px'></div>
      <div class='btn primary'>Approve guard</div>
      <div style='height:8px'></div>
      <div class='btn soft'>Not now</div>
    </div>
  </div>
</div>""" + BAR

N_CSS = """
.bub{background:#EEF5FA;border-radius:18px;padding:12px 16px;font-size:15px;line-height:1.45;max-width:80%;margin-left:auto}
.turn{margin:20px 0}
.obj{background:#fff;border-radius:16px;box-shadow:0 1px 3px rgba(11,44,74,.08),0 6px 16px rgba(11,44,74,.06);padding:14px 16px;margin-top:10px;display:flex;align-items:center;gap:12px}
.obj .g{width:34px;height:34px;border-radius:12px;background:#EEF5FA;display:flex;align-items:center;justify-content:center;font-size:13px;color:#0B2C4A;font-weight:700;flex:none}
.obj .n{font-size:15px;font-weight:700;color:#0B2C4A}
.obj .s{font-size:12.5px;color:#64748B;margin-top:2px}
.obj .r{font-size:13px;font-weight:700}
.who{font-size:13px;font-weight:700;color:#0B2C4A;margin-bottom:6px}
.fail{background:#FBEDE9;border-radius:18px;padding:16px;margin-top:12px}
.inp{height:52px;border-radius:16px;background:#fff;display:flex;align-items:center;padding:0 16px;color:#8A97A6;font-size:14.5px;margin-top:12px}
"""

N = HEAD + """
<div class='thread'>
  <div class='bub'>Log my packed order to Keep</div>
  <div class='turn'>
    <div class='who'>Hunar</div>
    <div class='msg'>Added it as a new note.</div>
    <div class='obj'><div class='g'>4</div><div class='grow'><div class='n'>4 steps</div><div class='s'>1.4s &middot; screen read 214 &rarr; 6 rows</div></div><div class='r gray'>&#8964;</div></div>
  </div>
  <div class='turn'>
    <div class='who'>Hunar</div>
    <div class='msg'>I stopped at the note field. The keyboard covers it.</div>
    <div class='obj'><div class='g'>1</div><div class='grow'><div class='n'>Opened Keep</div><div class='s'>com.google.android.keep</div></div><div class='r green'>ok</div></div>
    <div class='obj'><div class='g'>2</div><div class='grow'><div class='n'>Tapped Take a note</div><div class='s'>new_note_button</div></div><div class='r green'>ok</div></div>
    <div class='obj'><div class='g'>3</div><div class='grow'><div class='n'>Typed the title</div><div class='s'>editable_title</div></div><div class='r green'>ok</div></div>
    <div class='obj' style='background:#FBEDE9;box-shadow:0 2px 12px rgba(178,58,46,.12)'><div class='g' style='background:#fff;color:#B23A2E'>4</div><div class='grow'><div class='n'>Typed the body</div><div class='s'>keyboard covers edit_note_text</div></div><div class='r red'>stopped</div></div>
    <div class='fail'>
      <div style='font-size:15.5px;font-weight:700;color:#0B2C4A'>What should I do differently?</div>
      <div class='inp'>Say it, or type it</div>
      <div style='display:flex;gap:10px;margin-top:12px'><div class='btn primary' style='flex:1'>Speak</div><div class='btn soft' style='flex:1'>Type</div></div>
    </div>
    <div class='obj' style='align-items:flex-start;padding-top:16px'>
      <div class='g' style='background:#FDF3E7;color:#B44E14'>G</div>
      <div class='grow'>
        <div class='n'>Guard ready</div><div class='s'>Hide the keyboard before typing. v1 &rarr; v2</div>
        <div class='code'><div><span class='k'>when</span> keyboard covers edit_note_text</div><div><span class='k'>do</span> &nbsp; hide_keyboard, then retry</div></div>
        <div style='height:12px'></div><div class='btn primary'>Approve guard</div>
      </div>
    </div>
  </div>
</div>""" + BAR

O_CSS = """
.bub{background:#0B2C4A;color:#fff;border-radius:18px;padding:12px 16px;font-size:15px;line-height:1.45;max-width:80%;margin-left:auto}
.turn{margin:22px 0}
.who{font-size:13px;font-weight:700;color:#E06620;margin-bottom:5px}
.msg{font-size:16px;line-height:1.55;color:#1E293B}
.sum{margin-top:9px;font-size:13px;color:#64748B;display:flex;align-items:center;gap:8px}
.sum .bar2{height:3px;flex:1;background:#EEF2F6;border-radius:2px;overflow:hidden}
.sum .bar2 i{display:block;height:3px;width:100%;background:#0B2C4A;border-radius:2px}
.steps{margin-top:12px;border-radius:20px;background:#F7FAFC;padding:6px 16px}
.step{display:flex;align-items:center;padding:12px 0;font-size:14.5px}
.step+.step{border-top:1px solid #EAF0F5}
.step .t{color:#64748B;font-size:13.5px}
.tag{font-size:12.5px;font-weight:700;padding:4px 10px;border-radius:11px}
.ok{background:#EAF5F0;color:#2E7D5B}.bad{background:#FBEDE9;color:#B23A2E}
.fail{border-radius:20px;background:#FBEDE9;padding:18px;margin-top:12px}
.inp{height:52px;border-radius:16px;background:#fff;display:flex;align-items:center;padding:0 16px;color:#8A97A6;font-size:14.5px;margin-top:12px}
"""

O = HEAD + """
<div class='thread'>
  <div class='bub'>Log my packed order to Keep</div>
  <div class='turn'>
    <div class='who'>Hunar</div>
    <div class='msg'>Added it as a note called &ldquo;Order 4471 packed&rdquo;.</div>
    <div class='sum'><span>4 steps &middot; 1.4s &middot; 214 &rarr; 6 rows</span><span class='bar2'><i></i></span><span>&#8964;</span></div>
  </div>
  <div class='turn'>
    <div class='who'>Hunar</div>
    <div class='msg'>I stopped at the note field. The keyboard is covering it and I would rather stop than guess.</div>
    <div class='steps'>
      <div class='step'><span class='grow'>Opened Keep <span class='t'>&middot; com.google.android.keep</span></span><span class='tag ok'>ok</span></div>
      <div class='step'><span class='grow'>Tapped Take a note</span><span class='tag ok'>ok</span></div>
      <div class='step'><span class='grow'>Typed the title</span><span class='tag ok'>ok</span></div>
      <div class='step'><span class='grow'>Typed the body <span class='t'>&middot; covered by keyboard</span></span><span class='tag bad'>stopped</span></div>
    </div>
    <div class='fail'>
      <div style='font-size:16px;font-weight:700;color:#0B2C4A'>One fix and it stops happening</div>
      <div class='inp'>Say what to do differently&hellip;</div>
      <div style='display:flex;gap:10px;margin-top:12px'><div class='btn primary' style='flex:1'>Speak</div><div class='btn soft' style='flex:1'>Type</div></div>
    </div>
    <div style='margin-top:16px'>
      <div class='who'>Guard ready &middot; v1 &rarr; v2</div>
      <div class='msg' style='font-size:15px'>Hide the keyboard before typing into the note field.</div>
      <div class='code'><div><span class='k'>when</span> keyboard covers edit_note_text</div><div><span class='k'>do</span> &nbsp; hide_keyboard, then retry</div></div>
      <div style='height:12px'></div>
      <div class='btn primary'>Approve guard</div>
    </div>
  </div>
</div>""" + BAR

for name, extra, body in [('M-soft-ledger', M_CSS, M), ('N-tactile-rows', N_CSS, N), ('O-editorial', O_CSS, O)]:
    html = ("<!doctype html><html><head><meta charset='utf-8'><style>" + BASE + extra +
            "</style></head><body><div class='screen'>" + body + "</div></body></html>")
    open(os.path.join(HTML, name + '.html'), 'w').write(html)
    out = os.path.join(HERE, name + '.png')
    subprocess.run(['google-chrome', '--headless=new', '--disable-gpu', '--no-sandbox', '--hide-scrollbars',
                    '--force-device-scale-factor=2', '--window-size=412,1080', '--screenshot=' + out,
                    'file://' + os.path.join(HTML, name + '.html')], check=True, capture_output=True)
    print(name, os.path.getsize(out))
