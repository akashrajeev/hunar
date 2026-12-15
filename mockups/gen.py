import os, subprocess
HERE = os.path.dirname(os.path.abspath(__file__))
HTML = os.path.join(HERE, 'html')

CSS = """
* { box-sizing: border-box; margin:0; padding:0; }
html,body { width:412px; height:915px; overflow:hidden; }
body { font-family: 'DejaVu Sans', sans-serif; color:#1E293B; background:#fff; -webkit-font-smoothing:antialiased; }
.screen { width:412px; height:915px; position:relative; background:#fff; }
.sysbar { height:28px; display:flex; align-items:center; justify-content:space-between; padding:0 14px; font:10px 'DejaVu Sans Mono', monospace; color:#64748B; }
.label { font-size:9.5px; letter-spacing:1.3px; text-transform:uppercase; color:#64748B; font-weight:700; }
.mono { font-family:'DejaVu Sans Mono', monospace; }
.hair { height:1px; background:#DCE4EC; }
.hair-d { height:1px; background:#C3D0DC; }
.row { display:flex; align-items:center; }
.grow { flex:1; }
.navy { color:#0B2C4A; } .orange { color:#E06620; } .odark { color:#B44E14; } .gray { color:#64748B; } .green { color:#2E7D5B; } .red{ color:#B23A2E; }
.pill { position:absolute; right:12px; bottom:26px; height:48px; padding:0 18px 0 14px; border-radius:24px; background:#0B2C4A; color:#fff;
        display:flex; align-items:center; gap:8px; font:11.5px 'DejaVu Sans Mono', monospace; }
.dot { width:7px; height:7px; border-radius:50%; background:#E06620; }
.banner { position:absolute; top:28px; left:0; right:0; height:34px; background:#0B2C4A; color:#fff; display:flex; align-items:center;
          padding:0 16px; font:11px 'DejaVu Sans Mono', monospace; }
.btn { height:56px; display:flex; align-items:center; justify-content:center; font-size:12.5px; letter-spacing:1.1px; text-transform:uppercase; font-weight:700; }
.btn.primary { background:#0B2C4A; color:#fff; border-radius:6px; }
.btn.ghost { background:#fff; color:#0B2C4A; border:1px solid #C3D0DC; border-radius:6px; }
.chip { font:10px 'DejaVu Sans Mono', monospace; background:#FDF3E7; color:#B44E14; padding:3px 7px; border-radius:3px; }
.field { height:44px; border:1px solid #C3D0DC; border-radius:3px; display:flex; align-items:center; padding:0 10px;
         font:12.5px 'DejaVu Sans Mono', monospace; color:#1E293B; }
.code { background:#F4F8FB; border:1px solid #DCE4EC; border-radius:4px; font:10.5px/16px 'DejaVu Sans Mono', monospace; padding:8px 0; }
.code .ln { color:#9AA9B8; display:inline-block; width:26px; text-align:right; padding-right:8px; }
.code .k { color:#0B2C4A; } .code .s { color:#2E7D5B; } .code .n { color:#B44E14; } .code .c { color:#8A99A8; } .code .slot { color:#E06620; }
"""

def page(title, body):
    return f"""<!doctype html><html><head><meta charset="utf-8"><title>{title}</title>
<style>{CSS}</style></head><body><div class="screen">{body}</div></body></html>"""

def sysbar(right="16:41"):
    return f'<div class="sysbar"><span>{right}</span><span>5G&nbsp;&nbsp;86%</span></div>'

def pill(text="Hunar - idle"):
    return f'<div class="pill"><span class="dot"></span>{text}</div>'

A = sysbar() + f"""
<div style="padding:14px 16px 10px">
  <div class="row"><div class="grow navy" style="font-size:19px;letter-spacing:3.4px;font-weight:700">HUNAR</div>
    <div class="mono gray" style="font-size:10.5px">v0.1.0 debug</div></div>
  <div class="mono gray" style="font-size:10.5px;margin-top:4px">on-device - zero root - android 12+</div>
</div>
<div class="hair"></div>
<div style="display:flex;background:#FDF3E7">
  <div style="flex:1;padding:8px 12px"><div class="label">Accessibility</div><div class="mono green" style="font-size:11px">on</div></div>
  <div style="background:#C3D0DC;width:1px"></div>
  <div style="flex:1;padding:8px 12px"><div class="label">Model</div><div class="mono odark" style="font-size:11px">loaded</div></div>
  <div style="background:#C3D0DC;width:1px"></div>
  <div style="flex:1;padding:8px 12px"><div class="label">Runs</div><div class="mono" style="font-size:11px">7 / 6 ok</div></div>
</div>
<div class="hair"></div>
<div style="display:flex">
  <div style="flex:1;text-align:center;padding-top:13px"><div class="label navy" style="font-weight:700">Skills</div><div style="height:2px;background:#E06620;margin-top:9px"></div></div>
  <div style="flex:1;text-align:center;padding-top:13px"><div class="label">Runs</div><div style="height:2px;background:#fff;margin-top:9px"></div></div>
  <div style="flex:1;text-align:center;padding-top:13px"><div class="label">Engine</div><div style="height:2px;background:#fff;margin-top:9px"></div></div>
</div>
<div class="hair"></div>
<div class="row" style="padding:14px 16px 8px"><div class="grow label">Skill library</div><div class="mono gray" style="font-size:10px">1 skill</div></div>
<div style="padding:12px 16px">
  <div class="row"><div class="grow mono navy" style="font-size:13.5px">log_update_to_keep</div><div class="mono" style="font-size:11.5px">v2</div></div>
  <div class="row" style="margin-top:5px"><div class="grow mono gray" style="font-size:11px">com.google.android.keep</div><div class="chip">1 guard</div></div>
  <div class="mono gray" style="font-size:10.5px;margin-top:6px">last run&nbsp; 12 Dec 16:41:07&nbsp; ok&nbsp; guard g1&nbsp; 4210 ms</div>
</div>
<div class="hair"></div>
<div class="row" style="padding:14px 16px 8px"><div class="grow label">Run</div><div class="mono gray" style="font-size:10px">one job, all steps</div></div>
<div style="padding:0 16px 10px"><div class="mono gray" style="font-size:10px">title&nbsp; -&gt;&nbsp; {{{{title}}}}</div><div class="field" style="margin-top:5px">Order 4471 packed</div></div>
<div style="padding:0 16px 12px"><div class="mono gray" style="font-size:10px">body&nbsp; -&gt;&nbsp; {{{{body}}}}</div><div class="field" style="margin-top:5px">Packed 14:05, courier pickup 16:30</div></div>
<div style="padding:0 16px"><div class="btn primary">Run skill</div><div style="height:8px"></div><div class="btn ghost">Run 20 repeats</div></div>
<div style="margin:14px 16px 0;background:#EEF5FA;padding:12px">
  <div class="row"><div class="grow label">State</div><div class="mono green" style="font-size:11px">done</div></div>
  <div style="font-size:12.5px;margin-top:4px">Fast path v2 - guard g1 fired - 0 MB LLM - 4.2s</div>
  <div class="hair-d" style="margin:8px 0 6px"></div>
  <div class="mono gray" style="font-size:10px;line-height:15px">guard g1 fired: v2: failed once - keyboard covered<br>s3 type id=editable_title<br>s4 type id=edit_note_text<br>done in 4210 ms</div>
</div>
{pill()}
"""

B = sysbar() + f"""
<div style="padding:12px 16px;display:flex;align-items:baseline">
  <div class="navy" style="font-size:13px;letter-spacing:2.6px;font-weight:700">HUNAR</div>
  <div class="mono gray" style="font-size:10px;margin-left:10px">on-device agent</div>
  <div class="grow"></div><div class="mono gray" style="font-size:10px">7 runs</div>
</div>
<div class="hair"></div>
<div style="display:flex;padding:14px 0;background:#fff">
  <div style="flex:1;padding:0 14px"><div class="label">Runs</div><div class="mono navy" style="font-size:24px">7</div></div>
  <div style="background:#C3D0DC;width:1px"></div>
  <div style="flex:1;padding:0 14px"><div class="label">Passed</div><div class="mono odark" style="font-size:24px">6</div></div>
  <div style="background:#C3D0DC;width:1px"></div>
  <div style="flex:1;padding:0 14px"><div class="label">Repeats</div><div class="mono" style="font-size:24px">0</div></div>
  <div style="background:#C3D0DC;width:1px"></div>
  <div style="flex:1;padding:0 14px"><div class="label">Guards</div><div class="mono" style="font-size:24px">1</div></div>
</div>
<div class="hair"></div>
<div style="display:flex;padding:9px 16px;background:#EEF5FA">
  <div class="label" style="flex:1">Skill</div><div class="label" style="width:38px">Ver</div><div class="label" style="width:56px">Guards</div><div class="label" style="width:96px;text-align:right">Last</div>
</div>
<div class="hair"></div>
<div style="display:flex;padding:11px 16px;align-items:center">
  <div style="flex:1"><div class="mono navy" style="font-size:12px">log_update_to_keep</div><div class="mono gray" style="font-size:10px;margin-top:2px">com.google.android.keep</div></div>
  <div class="mono" style="width:38px;font-size:11px">v2</div><div class="mono odark" style="width:56px;font-size:11px">1</div>
  <div class="mono gray" style="width:96px;font-size:10px;text-align:right">16:41 ok 4.2s</div>
</div>
<div class="hair"></div>
<div style="display:flex;padding:11px 16px;align-items:center">
  <div style="flex:1"><div class="mono gray" style="font-size:12px">+ import a skill file</div><div class="mono gray" style="font-size:10px;margin-top:2px">plain yaml, readable, editable</div></div>
  <div class="mono gray" style="width:190px;font-size:10px;text-align:right">-</div>
</div>
<div class="hair"></div>
<div class="row" style="padding:14px 16px 6px"><div class="grow label">Guard ledger</div><div class="mono gray" style="font-size:10px">sha-256, append only</div></div>
<div style="padding:0 16px">
  <div class="mono" style="font-size:10px;line-height:16px">
    <span class="gray">12 Dec 16:38:02</span> <span class="navy">seed</span> v1 <span class="gray">sha256 8f21c4a9e0d3</span><br>
    <span class="gray">12 Dec 16:40:55</span> <span class="navy">guard</span> v2 <span class="gray">sha256 3b7d9e12c4aa</span><br>
    <span class="gray" style="padding-left:112px">why: keyboard covered the note field</span>
  </div>
</div>
<div class="hair" style="margin-top:12px"></div>
<div style="padding:14px 16px">
  <div class="mono gray" style="font-size:10px;margin-bottom:6px">title -&gt; {{{{title}}}}</div><div class="field">Order 4471 packed</div>
  <div class="mono gray" style="font-size:10px;margin:10px 0 6px">body -&gt; {{{{body}}}}</div><div class="field">Packed 14:05, courier pickup 16:30</div>
  <div style="height:12px"></div>
  <div class="btn primary">Run this skill</div>
  <div style="height:8px"></div>
  <div class="btn ghost">Run 20 repeats</div>
</div>
{pill()}
"""

C = sysbar() + f"""
<div class="banner">v2 - guard g1 fired - 0 MB LLM - 4.2s</div>
<div style="padding:44px 16px 0">
  <div class="row"><div class="label">Job</div><div class="grow"></div><div class="mono gray" style="font-size:10px">1 of 1</div></div>
  <div class="mono navy" style="font-size:19px;margin-top:8px;letter-spacing:-0.2px">log_update_to_keep</div>
  <div class="mono gray" style="font-size:11px;margin-top:4px">com.google.android.keep &nbsp; v2 &nbsp; 1 guard</div>
</div>
<div style="padding:16px 16px 0">
  <div class="code">
    <div><span class="ln">11</span><span class="k">guards:</span></div>
    <div><span class="ln">12</span>&nbsp;&nbsp;<span class="k">- id:</span> g1</div>
    <div><span class="ln">13</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class="k">attached_to:</span> s4</div>
    <div><span class="ln">14</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class="k">when:</span> {{ condition: <span class="s">ime_covers_target</span> }}</div>
    <div><span class="ln">15</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class="k">why:</span> <span class="s">"v2: failed once - keyboard covered note body"</span></div>
    <div><span class="ln">16</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class="k">do:</span> [ hide_keyboard, retry_step ]</div>
    <div><span class="ln">17</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class="k">verify:</span> {{ condition: <span class="s">node_visible_above_ime</span> }}</div>
  </div>
</div>
<div style="padding:16px 16px 0"><div class="btn primary" style="height:64px;font-size:13.5px">Run</div></div>
<div style="padding:10px 16px 0"><div class="btn ghost">Run 20 repeats</div></div>
<div style="padding:18px 16px 0">
  <div class="row"><div class="grow label">Last runs</div><div class="mono gray" style="font-size:10px">fast path only</div></div>
  <div class="hair" style="margin:6px 0"></div>
  <div class="mono" style="font-size:10.5px;line-height:18px">
    <span class="gray">16:41:07</span> <span class="green">ok</span> g1 4210 ms<br>
    <span class="gray">16:40:31</span> <span class="green">ok</span> g1 3980 ms<br>
    <span class="gray">16:38:44</span> <span class="red">stop</span> - 920 ms <span class="gray">IME_OCCLUSION</span><br>
    <span class="gray">16:38:02</span> <span class="red">stop</span> - 880 ms <span class="gray">TARGET_NOT_FOUND</span>
  </div>
</div>
<div style="position:absolute;left:0;right:0;bottom:0;border-top:1px solid #DCE4EC;padding:12px 16px;display:flex;align-items:center;background:#fff">
  <div class="mono gray grow" style="font-size:10px">on device - no account - no cloud</div><div class="mono gray" style="font-size:10px">0 MB LLM</div>
</div>
{pill()}
"""

D = sysbar("16:39") + """
<div style="position:absolute;left:0;right:0;top:28px;bottom:0;background:#F7F8FA">
  <div style="padding:14px 16px;background:#fff;border-bottom:1px solid #E7EBEF">
    <div class="mono" style="font-size:13px;color:#3C4043">Take a note...</div>
  </div>
  <div style="padding:16px"><div class="mono" style="font-size:14px;color:#202124">Order 4471 packed</div>
    <div class="mono" style="font-size:13px;color:#5F6368;margin-top:10px">Packed 14:05, courier pickup</div></div>
  <div style="position:absolute;left:0;right:0;bottom:0;height:290px;background:#EEF0F3;border-top:1px solid #DADCE0">
    <div style="padding:10px 14px" class="mono gray">q&nbsp; w&nbsp; e&nbsp; r&nbsp; t&nbsp; y&nbsp; u&nbsp; i&nbsp; o&nbsp; p</div>
    <div style="padding:0 14px" class="mono gray">&nbsp;a&nbsp; s&nbsp; d&nbsp; f&nbsp; g&nbsp; h&nbsp; j&nbsp; k&nbsp; l</div>
  </div>
</div>
<div style="position:absolute;left:12px;right:12px;bottom:16px;background:#fff;border:1px solid #C3D0DC;border-radius:6px;padding:14px 16px">
  <div class="row"><div class="grow label" style="color:#E06620">Staged guard - v1 to v2</div><div class="mono gray" style="font-size:10px">rule - g1 - 0 MB LLM</div></div>
  <div style="font-size:13px;margin-top:8px">failed once: soft keyboard covered edit_note_text; hiding it before typing</div>
  <div class="code" style="margin-top:10px;height:136px;overflow:hidden">
    <div><span class="ln">1</span><span class="k">guards:</span></div>
    <div><span class="ln">2</span>&nbsp;&nbsp;<span class="k">- id:</span> &lt;new&gt;</div>
    <div><span class="ln">3</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class="k">attached_to:</span> s4</div>
    <div><span class="ln">4</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class="k">phase:</span> pre</div>
    <div><span class="ln">5</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class="k">when:</span> {{ condition: <span class="s">ime_covers_target</span> }}</div>
    <div><span class="ln">6</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class="k">do:</span> [ hide_keyboard, retry_step ]</div>
    <div><span class="ln">7</span>&nbsp;&nbsp;&nbsp;&nbsp;<span class="k">verify:</span> {{ condition: <span class="s">node_visible_above_ime</span> }}</div>
  </div>
  <div style="height:12px"></div>
  <div class="btn primary">Approve guard</div>
  <div style="height:8px"></div>
  <div class="btn ghost">Cancel</div>
</div>
"""

files = {'A-instrument-panel': A, 'B-ops-console': B, 'C-single-job': C, 'D-approval-overlay': D}
for name, body in files.items():
    html = page(name, body)
    open(os.path.join(HTML, name + '.html'), 'w').write(html)
    out = os.path.join(HERE, name + '.png')
    subprocess.run(['google-chrome','--headless=new','--disable-gpu','--no-sandbox','--hide-scrollbars',
                    '--force-device-scale-factor=2','--window-size=412,915',
                    '--screenshot=' + out, 'file://' + os.path.join(HTML, name + '.html')],
                   check=True, capture_output=True)
    print(name, os.path.getsize(out))
