#!/usr/bin/env python3
"""Virtual Display MCP server for OpenCode (classic MCP over stdio).

No third-party dependencies: plain JSON-RPC 2.0, one JSON message per line
on stdin/stdout. All device work goes through `android-shizuku`
(shell uid 2000) plus a tiny on-device helper (Vd.dex, see ../scripts/).

Tools:
  vd_create      create the virtual display (default 720x1280 portrait)
  vd_close       close it (kill owner process)
  vd_status      display id / owner pid / log tail
  vd_launch_app  open an app's launcher activity on the VD
  vd_open_url    VIEW intent / deep link on the VD
  vd_wa_message  WhatsApp wa.me link with URL-encoded (unicode-safe) text
  vd_tap         tap VD pixels — screenshot first, then tap measured coords
  vd_swipe       swipe
  vd_text        type ASCII text
  vd_key         keyevent
  vd_screenshot  JPG (medium q65) screenshot, returned as MCP image too

Register in opencode.json under mcp.servers with "protocol": "legacy"
(see SKILL.md). Logs go to stderr; stdout is protocol-only.
"""
import base64
import json
import re
import shlex
import subprocess
import sys
import time
import urllib.parse

SERVER_NAME = "virtual-display"
SERVER_VERSION = "1.0.0"
VD_NAME = "opencode_vd"
DEX_LOCAL = "/sdcard/OpenCode/vd.dex"
DEX_REMOTE = "/data/local/tmp/vd.dex"
SHOT_DIR = "/sdcard/Pictures/OpenCode"
TRACK_FILE = "/data/local/tmp/vd_apps.txt"  # packages launched on the VD (one per line)
DEFAULT_QUALITY = 75
DEFAULT_VIEW_WIDTH = 720
# Fallbacks only if native-size detection fails — never hardcode a display size.
FALLBACK_W, FALLBACK_H, FALLBACK_DPI = 1080, 2400, 440

INSTRUCTIONS = (
    "Control an Android virtual display via Shizuku. HARD RULE: control "
    "ONLY your own virtual display — every launch/tap/swipe/type/key must "
    "target the VD (tools enforce this); never touch the primary screen, "
    "and if no VD exists, create one or stop — there is no primary "
    "fallback. Workflow: vd_status -> vd_create (omit size args = device "
    "native size auto-detected, aspect ratio preserved; nothing is "
    "hardcoded) -> vd_launch_app/vd_open_url/vd_wa_message -> "
    "vd_screenshot (always look before tapping) -> "
    "vd_tap/vd_swipe/vd_text/vd_key using coordinates measured from the "
    "latest screenshot -> vd_close when done (it first force-stops the "
    "apps tracked at launch time, so nothing pops up on the primary "
    "screen). If a screen is secure/blocked or the user must act "
    "personally (OTP/PIN/payment/captcha), tell the user first, then "
    "vd_handoff that app to their primary screen, wait for them to finish, "
    "then vd_reclaim it back to the VD. Never use monkey. "
    "Screenshots live in " + SHOT_DIR + " and are working files: delete "
    "them when the task is done (keep only an explicitly named proof shot). "
    "Confirm recipient and exact text with the user before sending any "
    "message to a person. "
    "Works for EVERY app, not only WhatsApp: launch any package, then "
    "discover each screen from vd_screenshot. Never assume the display id, "
    "the resolution, or tap coordinates — measure everything at runtime. "
    "TOKEN SAVING: screenshots are downscaled preserving aspect ratio "
    "(view_width, default 720). For detail, pass vd_screenshot a crop "
    "[fx1,fy1,fx2,fy2] (fractions 0..1 of the frame) — decide the region "
    "yourself from the last full screenshot or hierarchy bounds, get only "
    "that region back at high resolution, and convert taps with "
    "native = origin + view_coord/scale (metadata is returned with every "
    "screenshot). Prefer text/hierarchy state between screenshots. "
    "If a screenshot comes back black while the VD/app is running, it is "
    "likely a FLAG_SECURE secure window: STOP, tell the user it is a "
    "secure-flag window, and ask how to proceed. Never tap blindly and "
    "never try to bypass the secure flag."
)


def log(*args):
    print(f"[{SERVER_NAME}]", *args, file=sys.stderr, flush=True)


def sh(cmd, timeout=70):
    """Run one shell command on-device as shell via the Shizuku bridge."""
    r = subprocess.run(
        ["android-shizuku", cmd], capture_output=True, text=True, timeout=timeout
    )
    return ((r.stdout or "") + (r.stderr or "")).strip()


def vd_id():
    out = sh("dumpsys display")
    m = re.search(
        r"DisplayViewport\{type=VIRTUAL,[^}]*displayId=(\d+)[^}]*" + VD_NAME, out
    )
    return m.group(1) if m else None


def need_id():
    i = vd_id()
    if not i:
        raise RuntimeError("No virtual display running. Call vd_create first.")
    return i


def track_app(pkg):
    """Register a package BEFORE launching it, so vd_close can force-stop
    exactly the apps started on the VD before removing the display —
    otherwise their tasks migrate to the primary display and pop up."""
    if pkg and re.fullmatch(r"[A-Za-z0-9_.]+", pkg):
        sh(f"touch {TRACK_FILE}; grep -qx {pkg} {TRACK_FILE} 2>/dev/null || echo {pkg} >> {TRACK_FILE}")


def tracked_apps():
    out = sh(f"cat {TRACK_FILE} 2>/dev/null")
    return [
        line.strip()
        for line in out.splitlines()
        if re.fullmatch(r"[A-Za-z0-9_.]+", line.strip() or " ")
    ]


def untrack_app(pkg):
    """Remove pkg from the tracked list (handoff: user owns it now)."""
    if pkg and re.fullmatch(r"[A-Za-z0-9_.]+", pkg):
        sh(
            f"if [ -f {TRACK_FILE} ]; then grep -vx {pkg} {TRACK_FILE} "
            f"> /data/local/tmp/vd_apps.tmp 2>/dev/null; "
            f"mv /data/local/tmp/vd_apps.tmp {TRACK_FILE}; fi; true"
        )


def stack_entries():
    """Parse `am stack list` into [(rootTaskId, displayId, package), ...]."""
    out = sh("am stack list")
    entries = []
    root = disp = None
    for line in out.splitlines():
        mh = re.search(r"RootTask id=(\d+).*displayId=(\d+)", line)
        if mh:
            root, disp = mh.group(1), int(mh.group(2))
            continue
        mt = re.search(r"taskId=\d+: ([^/\s]+)/", line)
        if mt and root is not None:
            entries.append((root, disp, mt.group(1)))
    return entries


def find_root(pkg=None, display_id=None):
    for root, disp, p in stack_entries():
        if pkg and p != pkg:
            continue
        if display_id is not None and disp != display_id:
            continue
        return root, disp, p
    return None


def owner_pid():
    out = sh("ps -A | grep app_process")
    for line in out.splitlines():
        parts = line.split()
        if len(parts) >= 2 and parts[0] == "shell":
            return parts[1]
    return None


def as_int(args, name, default=None, required=False):
    v = args.get(name, default)
    if v is None:
        if required:
            raise ValueError(f"missing required argument: {name}")
        return None
    return int(v)


# ---------------------------------------------------------------- tools


def tool_status(args):
    i = vd_id()
    lines = [f"VD_ID={i or 'none'}"]
    lines.append(sh("ps -A | grep app_process") or "(no app_process owner)")
    tail = sh("tail -n 5 /data/local/tmp/vd.log 2>/dev/null")
    if tail:
        lines.append("--- log tail ---")
        lines.append(tail)
    return "\n".join(lines)


def native_dims():
    """Detect primary display size/density at runtime — no hardcoded size."""
    out = sh("wm size; wm density")
    m = re.search(r"(?:Physical|Override) size: (\d+)x(\d+)", out)
    d = re.search(r"(?:Physical|Override) density: (\d+)", out)
    if m and d:
        return int(m.group(1)), int(m.group(2)), int(d.group(1))
    return FALLBACK_W, FALLBACK_H, FALLBACK_DPI


def tool_create(args):
    w = as_int(args, "width")
    h = as_int(args, "height")
    dpi = as_int(args, "dpi")
    if w is None or h is None or dpi is None:
        nw, nh, nd = native_dims()
        w = w if w is not None else nw
        h = h if h is not None else nh
        dpi = dpi if dpi is not None else nd
    existing = vd_id()
    if existing:
        raise RuntimeError(
            f"virtual display already running (ID={existing}); vd_close it first"
        )
    import os

    dex_src = DEX_LOCAL if os.path.exists(DEX_LOCAL) else os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "vd.dex")
    if not os.path.exists(dex_src):
        raise RuntimeError(
            f"{DEX_LOCAL} missing — run scripts/vd_build.sh once to build vd.dex"
        )
    out = sh(
        f"cp {dex_src} {DEX_REMOTE} && chmod 644 {DEX_REMOTE}; "
        f"rm -f /data/local/tmp/vd.log; "
        f"setsid app_process -Djava.class.path={DEX_REMOTE} / Vd {w} {h} {dpi} "
        f">/data/local/tmp/vd.log 2>&1 & echo started; sleep 4; cat /data/local/tmp/vd.log"
    )
    m = re.search(r"VD_ID=(\d+)", out)
    if not m:
        raise RuntimeError(f"create failed:\n{out}")
    time.sleep(1)
    if vd_id() != m.group(1):
        raise RuntimeError(f"display id mismatch after create:\n{out}")
    return f"CREATED id={m.group(1)} size={w}x{h} dpi={dpi}\n{out}"


def tool_close(args):
    # Force-stop tracked VD apps FIRST: removing the display otherwise
    # migrates their tasks to the primary display (app pops up on phone).
    apps = tracked_apps()
    if apps:
        stops = "; ".join(f"am force-stop {pkg}" for pkg in apps)
        sh(f"{stops}; sleep 1; rm -f {TRACK_FILE}; echo stopped")
    p = owner_pid()
    if p:
        sh(f"kill {p} 2>/dev/null; sleep 2; kill -9 {p} 2>/dev/null; echo done")
    time.sleep(1)
    left = vd_id()
    if left:
        raise RuntimeError(f"virtual display still present: ID={left}")
    return "CLOSED: no virtual display (only primary display 0 remains)"


def tool_launch_app(args):
    pkg = str(args.get("package", "")).strip()
    if not re.fullmatch(r"[A-Za-z0-9_.]+", pkg or ""):
        raise ValueError(f"bad package name: {pkg!r}")
    i = need_id()
    out = sh(
        "cmd package resolve-activity --brief "
        "-a android.intent.action.MAIN -c android.intent.category.LAUNCHER "
        f"{pkg} | tail -n 1"
    )
    comp = out.splitlines()[-1].strip() if out else ""
    if "/" not in comp:
        raise RuntimeError(f"could not resolve launcher for {pkg} (got: {comp!r})")
    track_app(pkg)
    sh(f"am start --display {i} -n {comp}")
    return f"launched {comp} on display {i}"


def tool_open_url(args):
    url = str(args.get("url", "")).strip()
    if not url:
        raise ValueError("missing required argument: url")
    pkg = str(args.get("package", "") or "").strip()
    if pkg and not re.fullmatch(r"[A-Za-z0-9_.]+", pkg):
        raise ValueError(f"bad package name: {pkg!r}")
    i = need_id()
    if pkg:
        track_app(pkg)
    cmd = f"am start --display {i} -a android.intent.action.VIEW -d {shlex.quote(url)}"
    if pkg:
        cmd += f" {pkg}"
    out = sh(cmd)
    return f"opened {url} on display {i}\n{out}".strip()


def tool_wa_message(args):
    phone = re.sub(r"\D", "", str(args.get("phone", "")))
    if not phone:
        raise ValueError("phone must contain digits (country code included)")
    text = str(args.get("text", "") or "")
    url = f"https://wa.me/{phone}"
    if text:
        url += "?text=" + urllib.parse.quote(text)
    return tool_open_url({"url": url, "package": "com.whatsapp"})


def _dismiss_vd_ime_snippet(display_id):
    """Dismiss fallback IME on primary display ONLY when owned by this virtual display."""
    return (
        f'sleep 0.25; _im="$(dumpsys input_method 2>/dev/null)"; '
        f'printf "%s" "$_im" | grep -q "mCurClient=.*displayId={display_id}}}" && '
        f'printf "%s" "$_im" | grep -qE "mInputShown=true|mShowRequested=true" && '
        f'input -d {display_id} keyevent 4 || true'
    )


def tool_tap(args):
    x = as_int(args, "x", required=True)
    y = as_int(args, "y", required=True)
    i = need_id()
    sh(f"input -d {i} tap {x} {y}; {_dismiss_vd_ime_snippet(i)}")
    return f"tap {x} {y} (display {i})"


def tool_swipe(args):
    x1 = as_int(args, "x1", required=True)
    y1 = as_int(args, "y1", required=True)
    x2 = as_int(args, "x2", required=True)
    y2 = as_int(args, "y2", required=True)
    ms = as_int(args, "duration_ms", 300)
    i = need_id()
    sh(f"input -d {i} swipe {x1} {y1} {x2} {y2} {ms}")
    return f"swipe {x1} {y1} -> {x2} {y2} ({ms}ms, display {i})"


def tool_text(args):
    text = str(args.get("text", ""))
    if not text:
        raise ValueError("missing required argument: text")
    i = need_id()
    sh(f"input -d {i} text {shlex.quote(text)}; {_dismiss_vd_ime_snippet(i)}")
    return f"text sent to display {i} ({len(text)} chars)"


def tool_key(args):
    key = str(args.get("key", "")).strip()
    if not re.fullmatch(r"[A-Za-z0-9_]+", key or ""):
        raise ValueError(f"bad key: {key!r} (use e.g. KEYCODE_BACK or 66)")
    i = need_id()
    sh(f"input -d {i} keyevent {key}")
    return f"keyevent {key} (display {i})"


def tool_screenshot(args):
    """Returns (text, image_b64_or_None, mime).

    Dynamic capture: pass crop=[fx1,fy1,fx2,fy2] (fractions 0..1) to get
    only that region of the native frame back, and view_width to downscale
    preserving aspect ratio. Tap conversion for a point (vx,vy) seen in the
    returned image: native = origin + (vx/scale, vy/scale).
    """
    q = as_int(args, "quality", DEFAULT_QUALITY)
    q = max(1, min(100, q))
    view_width = as_int(args, "view_width", DEFAULT_VIEW_WIDTH)
    crop = args.get("crop")
    if crop is not None:
        crop = [float(x) for x in crop]
        if len(crop) != 4 or not (0.0 <= crop[0] < crop[2] <= 1.0) or not (
            0.0 <= crop[1] < crop[3] <= 1.0
        ):
            raise ValueError(f"bad crop fractions: {crop!r} (need 0<=fx1<fx2<=1, 0<=fy1<fy2<=1)")
    name = str(args.get("name") or time.strftime("vd_%Y%m%d_%H%M%S"))
    if not re.fullmatch(r"[A-Za-z0-9_-]+", name):
        raise ValueError(f"bad screenshot name: {name!r}")
    i = need_id()
    sh(
        f"screencap -d {i} -p /data/local/tmp/vdshot.png; "
        f"mkdir -p {SHOT_DIR}; cp /data/local/tmp/vdshot.png {SHOT_DIR}/{name}.png"
    )
    png = f"{SHOT_DIR}/{name}.png"
    import os

    if not os.path.exists(png):
        raise RuntimeError("screenshot png missing on device")
    jpg = f"{SHOT_DIR}/{name}.jpg"
    try:
        from PIL import Image, ImageStat

        im = Image.open(png).convert("RGB")
        nw, nh = im.size
        ox = oy = 0
        if crop:
            ox = int(crop[0] * nw)
            oy = int(crop[1] * nh)
            x2 = int(crop[2] * nw)
            y2 = int(crop[3] * nh)
            im = im.crop((ox, oy, x2, y2))
        cw, ch = im.size
        scale = 1.0
        if view_width and cw > view_width:
            scale = view_width / cw
            im = im.resize((view_width, max(1, round(ch * scale))), Image.LANCZOS)
        im.save(jpg, "JPEG", quality=q, optimize=True)
        with open(jpg, "rb") as f:
            b64 = base64.b64encode(f.read()).decode()
        text = (
            f"JPG={jpg}; PNG={png}; native={nw}x{nh} "
            f"crop={ox},{oy},{ox + cw},{oy + ch} ({cw}x{ch}) "
            f"out={im.width}x{im.height} scale={scale:.4f} origin={ox},{oy} q={q}. "
            "Tap conversion: native = origin + view_coord/scale."
        )
        lo, hi = im.convert("L").getextrema()
        mean = ImageStat.Stat(im.convert("L")).mean[0]
        if hi < 8 or mean < 1.0:
            text += (
                " WARNING: frame is (near) black — possible FLAG_SECURE "
                "secure window (or paused display). Tell the user it looks "
                "like a secure-flag window; do not tap blindly. Use "
                "vd_status to rule out a paused display."
            )
        return text, b64, "image/jpeg"
    except Exception as e:  # PIL missing etc. — fallback to raw PNG
        with open(png, "rb") as f:
            b64 = base64.b64encode(f.read()).decode()
        return f"PNG={png} (JPG conversion failed: {e}; returning raw PNG)", b64, "image/png"


def tool_handoff(args):
    """Move an app task VD -> primary display 0 for the USER (generic).

    Use for secure windows, OTP/PIN/password, payment, captcha — anything
    the user must do personally — or whenever the user asks for the app on
    their screen. The app is untracked so vd_close will not force-stop it.
    TELL THE USER FIRST (chat), then call this.
    """
    i = int(need_id())
    pkg = str(args.get("package", "") or "").strip() or None
    if pkg and not re.fullmatch(r"[A-Za-z0-9_.]+", pkg):
        raise ValueError(f"bad package name: {pkg!r}")
    found = find_root(pkg=pkg, display_id=i if pkg is None else None)
    # Auto mode: first task on the VD. Explicit pkg: must currently be on VD.
    if found is None and pkg is not None:
        found = find_root(pkg=pkg)
        if found and found[1] != i:
            untrack_app(pkg)
            return f"{pkg} already on display {found[1]} (not VD {i}) — untracked, with the user"
    if found is None:
        raise RuntimeError(f"no task found for {pkg or 'VD top app'} (not running on VD {i}?)")
    root, disp, pkg = found
    if disp != i:
        untrack_app(pkg)
        return f"{pkg} already on display {disp} (not VD {i}) — untracked, with the user"
    sh(f"am display move-stack {root} 0")
    time.sleep(2)
    if not find_root(pkg=pkg, display_id=0):
        raise RuntimeError(f"move verify failed: {pkg} not on display 0 after move-stack")
    untrack_app(pkg)
    return f"HANDED_OFF {pkg} rootTask={root} VD({i}) -> primary display 0 (untracked; vd_close will not stop it)"


def tool_reclaim(args):
    """Move an app task primary -> VD and re-track it (user finished the
    secure/personal step; continue automation on the VD)."""
    pkg = str(args.get("package", "") or "").strip()
    if not re.fullmatch(r"[A-Za-z0-9_.]+", pkg or ""):
        raise ValueError(f"bad/missing package: {pkg!r}")
    i = int(need_id())
    found = find_root(pkg=pkg)
    if not found:
        raise RuntimeError(f"{pkg} task not found (not running?)")
    root, disp, _ = found
    if disp == i:
        track_app(pkg)
        return f"{pkg} already on VD {i} — tracked again"
    sh(f"am display move-stack {root} {i}")
    time.sleep(2)
    if not find_root(pkg=pkg, display_id=i):
        raise RuntimeError(f"move verify failed: {pkg} not on VD {i} after reclaim")
    track_app(pkg)
    return f"RECLAIMED {pkg} rootTask={root} display {disp} -> VD {i} (tracked again)"


def tool_apps(args):
    apps = tracked_apps()
    listing = "\n".join(apps) if apps else "(none tracked)"
    return f"VD_ID={vd_id() or 'none'}\ntracked apps (force-stopped on vd_close):\n{listing}"


TOOLS = [
    {
        "name": "vd_create",
        "description": "Create the Shizuku virtual display and keep it alive. Omit width/height/dpi to auto-detect the device native size and density (recommended — nothing hardcoded, aspect ratio preserved). Fails if one is already running.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "width": {"type": "integer", "description": "optional WIDTH px (default: native)"},
                "height": {"type": "integer", "description": "optional HEIGHT px (default: native)"},
                "dpi": {"type": "integer", "description": "optional DPI (default: native)"},
            },
        },
        "handler": tool_create,
    },
    {
        "name": "vd_close",
        "description": "Close the virtual display (kills its owner app_process; SIGTERM then SIGKILL) and verify only the primary display remains.",
        "inputSchema": {"type": "object", "properties": {}},
        "handler": tool_close,
    },
    {
        "name": "vd_status",
        "description": "Show virtual display id (or none), owner process, and helper log tail.",
        "inputSchema": {"type": "object", "properties": {}},
        "handler": tool_status,
    },
    {
        "name": "vd_launch_app",
        "description": "Launch an app's MAIN/LAUNCHER activity on the virtual display (never monkey; resolves the component first).",
        "inputSchema": {
            "type": "object",
            "properties": {"package": {"type": "string", "description": "e.g. com.whatsapp"}},
            "required": ["package"],
        },
        "handler": tool_launch_app,
    },
    {
        "name": "vd_open_url",
        "description": "Open a URL/deep link with a VIEW intent on the virtual display, optionally restricted to a package.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "url": {"type": "string"},
                "package": {"type": "string", "description": "optional, e.g. com.whatsapp"},
            },
            "required": ["url"],
        },
        "handler": tool_open_url,
    },
    {
        "name": "vd_wa_message",
        "description": "Open a WhatsApp chat on the VD with text pre-filled (URL-encoded, unicode/Bengali-safe). This only fills the box — follow with vd_screenshot + vd_tap on Send to actually send.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "phone": {"type": "string", "description": "digits with country code, e.g. 916294336909"},
                "text": {"type": "string", "description": "optional pre-filled message"},
            },
            "required": ["phone"],
        },
        "handler": tool_wa_message,
    },
    {
        "name": "vd_tap",
        "description": "Tap VD pixel coordinates. ALWAYS vd_screenshot first and tap measured element centres from that screenshot.",
        "inputSchema": {
            "type": "object",
            "properties": {"x": {"type": "integer"}, "y": {"type": "integer"}},
            "required": ["x", "y"],
        },
        "handler": tool_tap,
    },
    {
        "name": "vd_swipe",
        "description": "Swipe on the VD between two VD-pixel points.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "x1": {"type": "integer"}, "y1": {"type": "integer"},
                "x2": {"type": "integer"}, "y2": {"type": "integer"},
                "duration_ms": {"type": "integer", "default": 300},
            },
            "required": ["x1", "y1", "x2", "y2"],
        },
        "handler": tool_swipe,
    },
    {
        "name": "vd_text",
        "description": "Type ASCII text on the VD. For non-ASCII (e.g. Bengali) prefer vd_wa_message / deep-link text params.",
        "inputSchema": {
            "type": "object",
            "properties": {"text": {"type": "string"}},
            "required": ["text"],
        },
        "handler": tool_text,
    },
    {
        "name": "vd_key",
        "description": "Send a keyevent to the VD, e.g. KEYCODE_BACK, KEYCODE_ENTER, or numeric 66.",
        "inputSchema": {
            "type": "object",
            "properties": {"key": {"type": "string"}},
            "required": ["key"],
        },
        "handler": tool_key,
    },
    {
        "name": "vd_handoff",
        "description": "Generic handoff to the USER: move an app's task from the VD to the primary display (0) so the user can act personally (secure FLAG_SECURE window, OTP/PIN/password, payment, captcha) or whenever asked. Tell the user in chat BEFORE calling. Package optional = current VD top app. The app is untracked so vd_close won't force-stop it. Works for any app, not app-specific.",
        "inputSchema": {
            "type": "object",
            "properties": {"package": {"type": "string", "description": "optional; default = top app on VD"}},
        },
        "handler": tool_handoff,
    },
    {
        "name": "vd_reclaim",
        "description": "Move an app task back from the primary display to our VD and re-track it, after the user finished the personal/secure step. Then screenshot and continue automation on the VD.",
        "inputSchema": {
            "type": "object",
            "properties": {"package": {"type": "string"}},
            "required": ["package"],
        },
        "handler": tool_reclaim,
    },
    {
        "name": "vd_apps",
        "description": "List packages launched on the VD. Launch tools register each package in this tracked list BEFORE starting it; vd_close force-stops exactly these apps before removing the display, so nothing migrates/pops up on the primary screen.",
        "inputSchema": {"type": "object", "properties": {}},
        "handler": tool_apps,
    },
    {
        "name": "vd_screenshot",
        "description": "Screenshot the VD as JPG under /sdcard/Pictures/OpenCode and return the image to the model. Downscaled to view_width (default 720) preserving aspect ratio. Dynamic crop: pass crop fractions [fx1,fy1,fx2,fy2] (0..1) to capture only that region at high resolution — decide the region yourself from the last full screenshot/bounds. Returned text includes native size, crop box, scale and origin for tap conversion (native = origin + view_coord/scale).",
        "inputSchema": {
            "type": "object",
            "properties": {
                "quality": {"type": "integer", "default": 75, "description": "JPEG quality 1-100"},
                "view_width": {"type": "integer", "default": 720, "description": "max output width px; height follows aspect ratio. 0 = keep full (crop) resolution"},
                "crop": {"type": "array", "items": {"type": "number"}, "minItems": 4, "maxItems": 4, "description": "[fx1,fy1,fx2,fy2] fractions 0..1 of the native frame"},
                "name": {"type": "string", "description": "optional base name (no extension)"},
            },
        },
        "handler": tool_screenshot,
    },
]
TOOL_MAP = {t["name"]: t for t in TOOLS}


def public_tools():
    return [
        {"name": t["name"], "description": t["description"], "inputSchema": t["inputSchema"]}
        for t in TOOLS
    ]


def call_tool(name, args):
    tool = TOOL_MAP.get(name)
    if not tool:
        raise ValueError(f"unknown tool: {name}")
    if name == "vd_screenshot":
        text, b64, mime = tool["handler"](args or {})
        content = [{"type": "text", "text": text}]
        if b64:
            content.append({"type": "image", "data": b64, "mimeType": mime})
        return {"content": content, "isError": False}
    text = tool["handler"](args or {})
    return {"content": [{"type": "text", "text": str(text)}], "isError": False}


def handle(req):
    method = req.get("method", "")
    rid = req.get("id")
    params = req.get("params") or {}

    def result(obj):
        return {"jsonrpc": "2.0", "id": rid, "result": obj}

    def error(code, message):
        return {"jsonrpc": "2.0", "id": rid, "error": {"code": code, "message": message}}

    if method == "initialize":
        proto = params.get("protocolVersion") or "2025-03-26"
        return result(
            {
                "protocolVersion": proto,
                "capabilities": {"tools": {"listChanged": False}},
                "serverInfo": {"name": SERVER_NAME, "version": SERVER_VERSION},
                "instructions": INSTRUCTIONS,
            }
        )
    if method.startswith("notifications/"):
        return None
    if method == "ping":
        return result({})
    if method == "tools/list":
        return result({"tools": public_tools()})
    if method == "tools/call":
        try:
            return result(call_tool(params.get("name", ""), params.get("arguments") or {}))
        except Exception as e:
            log("tool error:", e)
            if rid is None:
                return None
            return result(
                {"content": [{"type": "text", "text": f"ERROR: {e}"}], "isError": True}
            )
    if rid is None:
        return None
    return error(-32601, f"method not found: {method}")


def main():
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            req = json.loads(line)
        except Exception:
            continue
        resp = handle(req)
        if resp is not None:
            sys.stdout.write(json.dumps(resp, ensure_ascii=False) + "\n")
            sys.stdout.flush()


if __name__ == "__main__":
    main()
