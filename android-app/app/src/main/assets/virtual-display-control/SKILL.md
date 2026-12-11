---
name: Virtual Display Control
description: Create and control an Android virtual display via Shizuku without touching the primary screen. Use when asked to open/close a virtual display, launch apps or deep links (e.g. WhatsApp wa.me chats) on a secondary display, tap/swipe/type/keys on it, or take a JPG screenshot of it. Includes CLI scripts and an MCP server.
---

# Virtual Display Control (Android + Shizuku)

Run apps on a **virtual display** (a fake second screen) and control it
remotely, while the phone's real primary screen stays untouched. Everything
runs from the OpenCode/proot side through `android-shizuku` (Android shell,
uid 2000). No root, no `monkey`, no primary-screen tapping.

**This works for every app, not only WhatsApp.** Nothing in this skill,
the scripts, or the MCP server is WhatsApp-specific, and nothing is
hardcoded: the display id, the screen size, package names, and every tap
coordinate are discovered at runtime (launch → screenshot → read the UI →
act → screenshot again). WhatsApp deep links below are just one example of
the generic `open`/`launch-app` flow. If a screen looks different from what
you expected, trust the screenshot, not your assumptions.

## Hard rules (always)

1. **Never use `monkey`** to launch apps — use `am start` (with `--display`)
   or `cmd package resolve-activity` + `am start -n` (see `launch-app`).
2. **Screenshots only under `/sdcard/Pictures/OpenCode/`** (PNG from device,
   then JPG medium quality beside it). Temp UI dumps go to
   `/data/local/tmp/ui.xml`.
3. **Screenshot before you tap.** Tap coordinates are pixels of *your virtual
   display size*. Never reuse coordinates from another size or from the
   primary screen.
4. **Do the work on the VD, not the primary — ever.** If the user says
   "primary na" (not primary), everything — launch, tap, swipe, type,
   screenshot — targets the VD only. There is **no primary fallback**: if no
   VD is running, create one or stop and tell the user; never send input to
   the primary display.
5. **Confirm before sending messages to people.** Show recipient + exact text,
   screenshot-verify the filled box, tap Send, then screenshot-verify the
   bubble. Sending is external and hard to undo.
6. `uiautomator dump` returns **primary-display** windows only (verified) —
   do NOT use it to find elements on the VD. Use a VD screenshot instead.
7. **Secure windows:** if the screenshot comes back black while the VD and
   app are actually running, it is most likely a `FLAG_SECURE` secure window.
   STOP, do not tap blindly, tell the user it is a secure-flag window, and
   hand the app over with `vd.sh handoff` / MCP `vd_handoff` (see "Secure
   windows" below). Never try to bypass or remove the secure flag.

## How it works

- Android 12 (API 31) has **no** `cmd display create-virtual-display`
  (that arrived in later versions), so a tiny Java helper (`scripts/Vd.java`,
  compiled to `vd.dex`) runs on-device via `app_process` as shell:
  `IDisplayManager.createVirtualDisplay(config, callback, null, "com.android.shell")`
  → returns the displayId. It attaches an `ImageReader` surface (frames are
  drained so rendering never blocks), prints `VD_ID=<id>`, then stays alive
  in `Looper.loop()`. Killing that process releases the display.
- Flags: tries `PUBLIC | OWN_CONTENT_ONLY | TRUSTED | SUPPORTS_TOUCH`;
  shell lacks `ADD_TRUSTED_DISPLAY`, so it falls back to
  `PUBLIC | OWN_CONTENT_ONLY | SUPPORTS_TOUCH` (expected — normal UI control
  still works; secure windows/IME-on-VD may be limited, which is why typing
  uses `input text` injection or deep-link text).
- Launch: `am start --display <id> ...`
- Control: `input -d <id> tap/swipe/text/keyevent ...`
- Screenshot: `screencap -d <id> -p ...`
- **Tracked apps:** launch commands register the package in
  `/data/local/tmp/vd_apps.txt` *before* starting it (deduped).
- Close: **first** `am force-stop` every tracked app, then `kill`/`kill -9`
  the owner `app_process` (ART ignores SIGTERM), then verify
  `dumpsys display` shows only display 0. Force-stopping first matters:
  removing a display migrates its tasks to the primary display, and the app
  would pop up on the phone.

## Size: native auto-detected, never hardcoded

**Do not hardcode pixel sizes** (no fixed 720x1280 / 1280x720 / 1080x2400 in
commands or coordinates). Sizes are discovered at runtime and the device's
aspect ratio is always preserved:

- **VD size (default):** `vd.sh create` with no args detects the primary
  display's native size + density (`wm size` / `wm density`) and creates the
  VD at exactly that (app layouts behave as on the phone — small downscaled
  displays caused layout/launch issues). On *this* device that happens to be
  1080x2400 @440 — an example, not a constant. Explicit `create W H DPI`
  overrides anything omitted field-by-field.
- **View size (what the AI sees):** screenshots are downscaled to a target
  **width** only (default 720); height follows from the aspect ratio, never
  stretched. Token cost follows dimensions, not JPEG quality — so keep
  quality fairly high (default 75) for readability at the small size.
- **Coordinates:** always convert with the metadata returned alongside every
  screenshot (native size, scale, crop origin — see Dynamic capture).

## Quick start (CLI — `scripts/vd.sh`)

Scripts live in this skill's `scripts/` directory (global path:
`~/.config/opencode/skills/virtual-display-control/scripts/vd.sh`).
`vd.dex` must exist once (`scripts/vd_build.sh`, usually already built at
`/sdcard/OpenCode/vd.dex` — the build script exits fast if so).

```sh
VD=~/.config/opencode/skills/virtual-display-control/scripts/vd.sh

$VD create                 # native size auto-detected -> prints CREATED id=N
$VD status                 # VD_ID, owner pid, log tail
$VD launch-app com.whatsapp
$VD shot 75 test1          # full frame, view 720 wide (aspect kept) -> Pictures/OpenCode/test1.jpg
# read the jpg + its metadata (native/scale), find the element, convert, then tap:
$VD tap <native_x> <native_y>
$VD crop 0 0.88 1 1        # dynamic crop: only the bottom region, full-res
$VD swipe 360 900 360 300 300
$VD text hello
$VD key KEYCODE_BACK
$VD close                  # always close when the task is done
```

### WhatsApp / deep links (unicode-safe)

For Bengali/other non-ASCII text, do **not** rely on `input text` + IME.
Use a `wa.me` link with URL-encoded text — it pre-fills the message box:

```sh
$VD wa 916294336909 মালয় কি হাগতে যাবে?   # phone digits w/ country code, then text
$VD shot 65 wa1                            # verify recipient + filled box
$VD tap 660 1150                           # tap Send (measured from screenshot!)
$VD shot 65 wa2                            # verify bubble + ticks
```

General deep links: `$VD open <url> [package]`.

## Finding tap coordinates (the reliable method)

1. `$VD shot` (or MCP `vd_screenshot`) and **read the JPG**.
2. The image you see may be scaled for display. Convert: if the screenshot
   is `W x H` real pixels but shown to you at `w x h`, then
   `real_x = shown_x * W / w` (same for y).
3. Aim for the **centre** of the target element.
4. Tap, then screenshot again to confirm the result.

Pixel-perfect trick (e.g. a solid-colour button): measure the colour blob
with PIL in proot and use its bbox centre — see `scripts/shot_jpg.py` style:

```python
from PIL import Image
im = Image.open("shot.png").convert("RGB")
pts = [(x, y) for y in range(im.height - 350, im.height)
       for x in range(im.width - 300, im.width)
       if (lambda r, g, b: g > 120 and g > r + 35 and g > b + 20)(*im.getpixel((x, y)))]
xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
print("center", (min(xs)+max(xs))//2, (min(ys)+max(ys))//2)
```

## Dynamic capture — crop it yourself (saves tokens)

Don't keep re-viewing the whole frame. The agent decides the region itself:

1. Take **one** downscaled full shot (`vd.sh shot` / MCP `vd_screenshot`) to
   learn the layout.
2. For the region you must act on precisely (input bar, popup, small icon,
   keyboard area), request a **crop**: `vd.sh crop <fx1> <fy1> <fx2> <fy2>`
   or MCP `vd_screenshot` with `crop=[fx1,fy1,fx2,fy2]`. Fractions are
   0..1 of the native frame — resolution-independent, nothing hardcoded.
   Pick the region from the last full screenshot or from hierarchy bounds.
3. The crop comes back at (near) native resolution, q80 default, with
   metadata: `native=… crop=ox,oy,… out=… scale=… origin=ox,oy`.
4. Convert a tap seen at `(vx, vy)` in the returned image:
   `native_x = origin_x + vx/scale`, `native_y = origin_y + vy/scale`.
   (Same inverse-transform idea as scrcpy's `--crop`.)
5. Between screenshots, prefer cheap text state (status / hierarchy /
   dumpsys). Working screenshots are temp files — delete them when the task
   is done; keep only an explicitly named proof shot.

Fresh-launch pattern when a stale task/draft may interfere:
`android-shizuku 'am force-stop <pkg>'` first, then launch on the VD.

## Screenshots: JPG medium pipeline

`screencap` only writes PNG. Pipeline: device PNG →
`/sdcard/Pictures/OpenCode/<name>.png` → `scripts/shot_jpg.py` crops (if
asked) and downscales to the target view width **preserving aspect ratio**,
then writes `<name>.jpg` (quality default **75** — tokens follow dimensions,
not quality, so keep quality high for readability). `vd.sh shot
[quality] [name] [view_width]` and `vd.sh crop …` do all of this and print
the native/crop/scale/origin metadata. MCP `vd_screenshot` does the same and
returns the JPG image content to the model. Delete working shots when done;
keep only named proof shots.

## MCP server (`mcp/virtual_display_mcp.py`)

Zero-dependency Python (stdlib JSON-RPC over stdio, classic/legacy MCP).
Tools: `vd_create`, `vd_close`, `vd_status`, `vd_launch_app`, `vd_open_url`,
`vd_wa_message`, `vd_tap`, `vd_swipe`, `vd_text`, `vd_key`, `vd_screenshot`.
Registered globally in `~/.config/opencode/opencode.json`:

```jsonc
{
  "mcp": {
    "servers": {
      "virtual-display": {
        "type": "local",
        "command": ["python3", "/root/.config/opencode/skills/virtual-display-control/mcp/virtual_display_mcp.py"],
        "protocol": "legacy",
        "codemode": false
      }
    }
  }
}
```

`protocol: "legacy"` skips OpenCode's 2026 probe (faster startup for classic
servers); `codemode: false` exposes tools directly. Config changes reload
live (or run `/reload`); check with `opencode mcp list` / `/mcps`.

## Generic control loop (every app, nothing hardcoded)

For any app the loop is always the same — only the measurements change:

1. `launch-app <package>` (or `open <url> [package]` for deep links).
2. `shot` → read the screenshot and understand what is on screen.
3. Act with measured coordinates: `tap` / `swipe` / `text` / `key`.
4. `shot` again to verify the result. Repeat from step 2.
5. `wa <phone> [text]` is just `open` with a wa.me URL — one example, not
   a special mode. Banking, settings, browser, games: same loop.

Never assume: the display id (it changes per run — scripts/MCP discover it),
the resolution (use the size you created, or `status`), where buttons are
(measure from the latest screenshot), or that an app works like another app.

## Secure windows (FLAG_SECURE) — stop and tell the user

Some windows carry `FLAG_SECURE` (banking/payment screens, password/PIN
entry, some DRM/video). On a virtual display — especially an untrusted one —
such content is blanked: the screenshot comes back (near) black even though
the app is running fine. Both `vd.sh shot` / `shot_jpg.py` and the MCP
`vd_screenshot` tool now warn when a frame is (near) black.

When that happens:

1. **Stop.** Do not tap/type blind. Without a picture you cannot know what
   you are pressing, and guessing on a banking/PIN screen is dangerous.
2. **Tell the user clearly**, e.g.: *"Ei window-ta secure flag (FLAG_SECURE)
   — screenshot kalo asche, tai ami dekhte parchi na ar control-o korte
   parchi na. Tumi primary screen-e eta dekhe nao, othoba bolo onno screen
   theke continue korbo ki na."* (Say it in the user's language/style.)
3. **Hand the app to the user** (generic, any app — not app-specific):
   tell them in chat first, then `vd.sh handoff [package]` / MCP
   `vd_handoff` moves the task to the primary display and untracks it (so
   `vd_close` won't force-stop it). The user completes the secure/personal
   screen on their own screen.
4. **Reclaim when done:** when the user says finished, `vd.sh reclaim
   <package>` / MCP `vd_reclaim` moves the task back to the VD, re-tracks
   it, and automation continues there. Use the same handoff/reclaim pair
   for OTP, PIN/password, payment, captcha — any screen the user must
   handle personally, or when the user simply asks for the app.
5. **Never** try to bypass, strip, or work around the secure flag (no
   flag-hook tweaks, no repeated blind taps hoping to land somewhere safe).

Note: a black frame can also mean the display is paused (device slept) —
check `status` first (see Troubleshooting). If status shows the VD resumed
yet frames stay black on that screen, treat it as secure.

## Troubleshooting

| Symptom | Cause | Fix |
| --- | --- | --- |
| Screenshot is **black** | VD paused (device slept) — task `visible=false`, not a crash. **Or** a `FLAG_SECURE` secure window (banking/PIN/DRM) | First `vd.sh status`: if VD is running/resumed but frames stay black on that screen, treat it as secure — STOP and tell the user (see "Secure windows"). If paused: relaunch the intent on the display (`vd.sh open <url-without-text> <pkg>` / `launch-app`), or `input -d <id> keyevent 224` (WAKEUP), then re-screenshot. |
| `uiautomator dump` shows launcher/home | It only dumps the primary display | Use VD screenshots for element finding (hard rule 6). |
| Tap does nothing | Wrong coordinates for this VD size, element moved, or VD paused | Re-screenshot, re-measure centre, tap with `-d <id>`, re-screenshot. |
| `SecurityException: Requires ADD_TRUSTED_DISPLAY` in log | Expected for shell | Ignore — fallback PUBLIC flags are used automatically. |
| `kill` (SIGTERM) doesn't stop owner | ART ignores SIGTERM in `app_process` | `kill -9 <pid>` (scripts do TERM then KILL). |
| Bengali text garbled via `input text` | IME/keyboard path on untrusted VD | Use `vd.sh wa <phone> <text>` / `vd_wa_message` (URL-encoded deep link). |
| `cmd display create-virtual-display` = Unknown command | API 31 doesn't have it | That's why `Vd.java` exists — don't waste time on it pre-API-34. |
| Two VDs / "already running" | Previous run not closed | `vd.sh close`, verify with `vd.sh status` / `dumpsys display`. |

## One-shot recipe (copy/adapt)

```sh
VD=~/.config/opencode/skills/virtual-display-control/scripts/vd.sh
$VD create                      # native size auto-detected
$VD wa 91XXXXXXXXXX "hello"     # open chat with pre-filled text
$VD shot 65 s1                  # verify recipient + text
$VD tap <send-centre-x> <send-centre-y>   # from s1.jpg measurement
$VD shot 65 s2                  # verify sent bubble/ticks
$VD close
```

Close the virtual display when the task is done unless the user wants it kept
for follow-ups — and say so in your report (display id, size, recipient,
exact text sent, time, tick state from the final screenshot).
