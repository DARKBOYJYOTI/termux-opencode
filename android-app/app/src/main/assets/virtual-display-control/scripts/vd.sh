#!/bin/bash
# vd.sh — Virtual Display control CLI for OpenCode (runs in proot, talks to
# Android as shell uid 2000 through `android-shizuku`).
#
#   vd.sh create [WIDTH HEIGHT DPI]     omitted = device native size auto-detected
#   vd.sh close                          kill owner process, release display
#   vd.sh status
#   vd.sh launch-app <package>           open app's launcher activity on VD
#   vd.sh open <url> [package]           VIEW intent (deep links etc.) on VD
#   vd.sh wa <phone> [text...]           WhatsApp wa.me link, text URL-encoded
#   vd.sh tap <x> <y>                    coords are VD-resolution pixels
#   vd.sh swipe <x1> <y1> <x2> <y2> [ms]
#   vd.sh text <words...>                input text (ASCII reliable, see SKILL.md)
#   vd.sh key <KEYCODE|int>              e.g. KEYCODE_BACK, 66 (ENTER)
#   vd.sh shot [quality] [name] [viewW]  JPG downscaled to viewW wide (aspect kept)
#   vd.sh crop <fx1> <fy1> <fx2> <fy2> [q] [name] [maxW]
#                                        dynamic crop = fractions 0..1 of the frame
#   vd.sh build                          build vd.dex if missing (vd_build.sh)
#
# Golden rule: ALWAYS `shot` first, find the element, THEN tap measured coords.
set -u

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
DEX_LOCAL="/sdcard/OpenCode/vd.dex"
[ -f "$DEX_LOCAL" ] || DEX_LOCAL="$SCRIPT_DIR/../vd.dex"
DEX_REMOTE="/data/local/tmp/vd.dex"
SHOT_DIR="/sdcard/Pictures/OpenCode"
DEF_QUALITY=75
DEF_VIEW_WIDTH=720
# Fallbacks only if native detection fails — normally auto-detected via wm size/density.
FALLBACK_W=1080
FALLBACK_H=2400
FALLBACK_DPI=440

shizuku() { android-shizuku "$1" 2>/dev/null; }
err() { echo "ERROR: $*" >&2; exit 1; }
is_int() { case "${1:-}" in ''|*[!0-9]*) return 1 ;; *) return 0 ;; esac; }

vd_id() {
  shizuku "dumpsys display" | python3 -c "
import sys, re
t = sys.stdin.read()
m = re.search(r\"DisplayViewport\{type=VIRTUAL,[^}]*displayId=(\d+)[^}]*opencode_vd\", t)
print(m.group(1) if m else '')
"
}

require_id() {
  ID="$(vd_id)"
  [ -n "$ID" ] || err "no virtual display running — run: vd.sh create"
}

TRACK_FILE="/data/local/tmp/vd_apps.txt"

track_app() {
  # Register a package BEFORE launching it, so `close` knows exactly which
  # apps were started on the VD and can force-stop them before the display
  # is removed (otherwise their tasks migrate to the primary display and
  # pop up on the phone). Dedup via grep -qx.
  local pkg="$1"
  case "$pkg" in ''|*[!A-Za-z0-9._]*) return 0 ;; esac
  shizuku "touch $TRACK_FILE; grep -qx $pkg $TRACK_FILE 2>/dev/null || echo $pkg >> $TRACK_FILE"
}

tracked_apps() {
  shizuku "cat $TRACK_FILE 2>/dev/null"
}

untrack_app() {
  # Remove a package from the tracked list (used by handoff: the user now
  # owns that app on the primary screen; vd_close must NOT force-stop it).
  local pkg="$1"
  case "$pkg" in ''|*[!A-Za-z0-9._]*) return 0 ;; esac
  shizuku "if [ -f $TRACK_FILE ]; then grep -vx $pkg $TRACK_FILE > /data/local/tmp/vd_apps.tmp 2>/dev/null; mv /data/local/tmp/vd_apps.tmp $TRACK_FILE; fi; true"
}

stack_lookup() {
  # stack_lookup [package] [displayId] — prints "<rootTaskId> <displayId> <pkg>"
  # for the first matching task in `am stack list`, or nothing.
  shizuku "am stack list" | python3 -c "
import sys, re
pkg_want, disp_want = sys.argv[1], sys.argv[2]
root = disp = None
for line in sys.stdin:
    mh = re.search(r'RootTask id=(\d+).*displayId=(\d+)', line)
    if mh:
        root, disp = mh.group(1), mh.group(2)
        continue
    mt = re.search(r'taskId=\d+: ([^/\s]+)/', line)
    if mt and root:
        if pkg_want and mt.group(1) != pkg_want:
            continue
        if disp_want and disp != disp_want:
            continue
        print(root, disp, mt.group(1))
        break
" "${1:-}" "${2:-}"
}

cmd_handoff() {
  # handoff [package] — move an app's task from the VD to the primary
  # display (0) so the USER can act on it (secure window, OTP/PIN, payment,
  # captcha, or just "give it to me"). Generic: works for any app.
  # The app is untracked so vd_close will not force-stop it afterwards.
  local pkg="${1:-}"
  if [ -n "$pkg" ]; then
    case "$pkg" in *[!A-Za-z0-9._]*) err "bad package name: $pkg" ;; esac
  fi
  require_id
  local found root disp found_pkg
  if [ -z "$pkg" ]; then
    found="$(stack_lookup "" "$ID")"
    [ -n "$found" ] || err "no app task found on VD display $ID"
    read -r root disp pkg <<<"$found"
  else
    found="$(stack_lookup "$pkg" "")"
    [ -n "$found" ] || err "$pkg task not found (not running?)"
    read -r root disp found_pkg <<<"$found"
    if [ "$disp" != "$ID" ]; then
      echo "$pkg is on display $disp (not VD $ID) — already with the user; untracking"
      untrack_app "$pkg"
      return 0
    fi
  fi
  echo "handoff: $pkg rootTask=$root VD($ID) -> primary(0) (user screen)..."
  shizuku "am display move-stack $root 0"
  sleep 2
  [ -n "$(stack_lookup "$pkg" "0")" ] || err "move verify failed: $pkg not on display 0 after move-stack"
  untrack_app "$pkg"
  echo "HANDED_OFF $pkg -> primary display 0 (untracked; vd_close will not stop it)"
}

cmd_reclaim() {
  # reclaim <package> — move the user's app back from primary to our VD,
  # re-track it, and continue automation there.
  local pkg="${1:-}"
  [ -n "$pkg" ] || err "usage: vd.sh reclaim <package>"
  case "$pkg" in *[!A-Za-z0-9._]*) err "bad package name: $pkg" ;; esac
  require_id
  local found root disp found_pkg
  found="$(stack_lookup "$pkg" "")"
  [ -n "$found" ] || err "$pkg task not found (not running?)"
  read -r root disp found_pkg <<<"$found"
  if [ "$disp" = "$ID" ]; then
    track_app "$pkg"
    echo "already on VD $ID — tracked again"
    return 0
  fi
  echo "reclaim: $pkg rootTask=$root display $disp -> VD($ID)..."
  shizuku "am display move-stack $root $ID"
  sleep 2
  [ -n "$(stack_lookup "$pkg" "$ID")" ] || err "move verify failed: $pkg not on VD $ID after reclaim"
  track_app "$pkg"
  echo "RECLAIMED $pkg -> VD $ID (tracked again)"
}

native_dims() {
  # Prints "<w> <h> <dpi>" of the primary display, detected at runtime — no hardcoded size.
  shizuku "wm size; wm density" | python3 -c "
import sys, re
t = sys.stdin.read()
m = re.search(r'(?:Physical|Override) size: (\d+)x(\d+)', t)
d = re.search(r'(?:Physical|Override) density: (\d+)', t)
if m and d:
    print(m.group(1), m.group(2), d.group(1))
else:
    print(0, 0, 0)
"
}

cmd_create() {
  local w="${1:-}" h="${2:-}" dpi="${3:-}"
  if [ -z "$w" ] || [ -z "$h" ] || [ -z "$dpi" ]; then
    local nw nh ndpi
    read -r nw nh ndpi <<<"$(native_dims)"
    w="${w:-$nw}"; h="${h:-$nh}"; dpi="${dpi:-$ndpi}"
  fi
  w="${w:-$FALLBACK_W}"; h="${h:-$FALLBACK_H}"; dpi="${dpi:-$FALLBACK_DPI}"
  # A detected 0 (parse failure) falls back too.
  [ "$w" != "0" ] || w="$FALLBACK_W"
  [ "$h" != "0" ] || h="$FALLBACK_H"
  [ "$dpi" != "0" ] || dpi="$FALLBACK_DPI"
  is_int "$w" || err "width must be a number (got: $w)"
  is_int "$h" || err "height must be a number (got: $h)"
  is_int "$dpi" || err "dpi must be a number (got: $dpi)"
  local existing
  existing="$(vd_id)"
  if [ -n "$existing" ]; then
    echo "virtual display already running: ID=$existing (close it first: vd.sh close)"
    return 0
  fi
  [ -f "$DEX_LOCAL" ] || err "dex not found at $DEX_LOCAL — run scripts/vd_build.sh first"
  local out
  out="$(shizuku "cp $DEX_LOCAL $DEX_REMOTE && chmod 644 $DEX_REMOTE; rm -f /data/local/tmp/vd.log; setsid app_process -Djava.class.path=$DEX_REMOTE / Vd $w $h $dpi >/data/local/tmp/vd.log 2>&1 & echo started; sleep 4; cat /data/local/tmp/vd.log")"
  echo "$out"
  local newid
  newid="$(printf '%s' "$out" | grep -o 'VD_ID=[0-9]*' | tail -n 1 | cut -d= -f2)"
  [ -n "$newid" ] || err "create failed — check output above, then: vd.sh status"
  sleep 1
  [ "$(vd_id)" = "$newid" ] || err "display id mismatch after create"
  echo "CREATED id=$newid size=${w}x${h} dpi=$dpi"
}

cmd_close() {
  # FIRST force-stop every app we launched on this VD (tracked at launch
  # time). If we just kill the display owner, Android migrates the VD task
  # to the primary display and the app pops up on the phone.
  local apps
  apps="$(tracked_apps)"
  if [ -n "$apps" ]; then
    local stops="" p
    for p in $apps; do
      case "$p" in *[!A-Za-z0-9._]*) continue ;; esac
      stops="$stops am force-stop $p;"
    done
    if [ -n "$stops" ]; then
      echo "stopping tracked VD apps: $(printf '%s' "$apps" | tr '\n' ' ')"
      shizuku "$stops sleep 1; echo stopped"
    fi
    shizuku "rm -f $TRACK_FILE"
  fi
  local pid
  pid="$(shizuku "ps -A | grep app_process" | awk 'NR==1{print $2}')"
  if [ -n "$pid" ]; then
    # ART ignores SIGTERM in app_process — TERM first, then KILL -9.
    shizuku "kill $pid 2>/dev/null; sleep 2; kill -9 $pid 2>/dev/null; echo done"
  fi
  sleep 1
  local left
  left="$(vd_id)"
  if [ -z "$left" ]; then
    echo "CLOSED: no virtual display (only primary display 0 remains)"
  else
    err "virtual display still present: ID=$left"
  fi
}

cmd_apps() {
  echo "VD_ID=$(vd_id)"
  echo "tracked apps (force-stopped on close):"
  tracked_apps
}

cmd_status() {
  local id
  id="$(vd_id)"
  echo "VD_ID=${id:-none}"
  shizuku "ps -A | grep app_process; echo ---LOG---; tail -n 5 /data/local/tmp/vd.log 2>/dev/null"
}

cmd_launch_app() {
  local pkg="${1:-}"
  [ -n "$pkg" ] || err "usage: vd.sh launch-app <package>"
  case "$pkg" in *[!A-Za-z0-9._]*) err "bad package name: $pkg" ;; esac
  require_id
  local comp
  comp="$(shizuku "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $pkg | tail -n 1" | tr -d ' \r')"
  case "$comp" in */*) ;; *) err "could not resolve launcher for $pkg (got: $comp)" ;; esac
  track_app "$pkg"
  shizuku "am start --display $ID -n $comp"
  echo "launched $comp on display $ID"
}

cmd_open() {
  local url="${1:-}" pkg="${2:-}"
  [ -n "$url" ] || err "usage: vd.sh open <url> [package]"
  require_id
  local qurl pkgopt=""
  qurl="$(python3 -c 'import shlex,sys; print(shlex.quote(sys.argv[1]))' "$url")"
  if [ -n "$pkg" ]; then
    case "$pkg" in *[!A-Za-z0-9._]*) err "bad package name: $pkg" ;; esac
    pkgopt=" $pkg"
  fi
  [ -n "$pkg" ] && track_app "$pkg"
  shizuku "am start --display $ID -a android.intent.action.VIEW -d $qurl$pkgopt"
  echo "opened $url on display $ID"
}

cmd_wa() {
  [ -n "${1:-}" ] || err "usage: vd.sh wa <phone> [text...]"
  local phone="$1"
  shift
  local text="$*"
  phone="$(printf '%s' "$phone" | tr -cd '0-9')"
  [ -n "$phone" ] || err "phone must contain digits"
  local url
  url="$(TEXT="$text" python3 -c 'import os,sys,urllib.parse; p=sys.argv[1]; t=os.environ.get("TEXT",""); u="https://wa.me/"+p; print(u+("?text="+urllib.parse.quote(t) if t else ""))' "$phone")"
  cmd_open "$url" com.whatsapp
}

dismiss_vd_ime_snippet() {
  # Android untrusted virtual displays default to DISPLAY_IME_POLICY_FALLBACK_DISPLAY,
  # which pops up the soft keyboard on the primary screen (display 0) whenever an
  # EditText on the VD gets focused. Strictly check BOTH that the current IME client
  # belongs to our VD (never display 0!) AND that IME is shown/requested, then send
  # KEYCODE_BACK (4) to the VD to dismiss only the VD's fallback keyboard.
  local id="$1"
  printf 'sleep 0.25; _im="$(dumpsys input_method 2>/dev/null)"; printf "%%s" "$_im" | grep -q "mCurClient=.*displayId=%s}" && printf "%%s" "$_im" | grep -qE "mInputShown=true|mShowRequested=true" && input -d %s keyevent 4 || true' "$id" "$id"
}

cmd_tap() {
  is_int "${1:-}" || err "usage: vd.sh tap <x> <y>"
  is_int "${2:-}" || err "usage: vd.sh tap <x> <y>"
  require_id
  shizuku "input -d $ID tap $1 $2; $(dismiss_vd_ime_snippet "$ID")"
  echo "tap $1 $2 (display $ID)"
}

cmd_swipe() {
  local ms="${5:-300}"
  is_int "${1:-}" || err "usage: vd.sh swipe <x1> <y1> <x2> <y2> [ms]"
  is_int "${2:-}" || err "usage: vd.sh swipe <x1> <y1> <x2> <y2> [ms]"
  is_int "${3:-}" || err "usage: vd.sh swipe <x1> <y1> <x2> <y2> [ms]"
  is_int "${4:-}" || err "usage: vd.sh swipe <x1> <y1> <x2> <y2> [ms]"
  is_int "$ms" || err "duration ms must be a number"
  require_id
  shizuku "input -d $ID swipe $1 $2 $3 $4 $ms"
  echo "swipe $1 $2 -> $3 $4 (${ms}ms, display $ID)"
}

cmd_text() {
  local text="$*"
  [ -n "$text" ] || err "usage: vd.sh text <words...>"
  require_id
  local q
  q="$(python3 -c 'import shlex,sys; print(shlex.quote(sys.argv[1]))' "$text")"
  shizuku "input -d $ID text $q; $(dismiss_vd_ime_snippet "$ID")"
  echo "text sent to display $ID"
}

cmd_key() {
  local key="${1:-}"
  case "$key" in ''|*[!A-Za-z0-9_]*) err "usage: vd.sh key <KEYCODE_NAME|number>" ;; esac
  require_id
  shizuku "input -d $ID keyevent $key"
  echo "keyevent $key (display $ID)"
}

check_fraction() {
  awk -v v="$1" 'BEGIN{exit !(v>=0 && v<=1)}' || err "crop fraction out of range 0..1: $1"
}

cmd_shot() {
  # shot [quality] [name] [view_width] — full frame, downscaled to view_width
  # keeping the display aspect ratio (height follows automatically).
  local q="${1:-$DEF_QUALITY}" name="${2:-vd_$(date +%Y%m%d_%H%M%S)}" vw="${3:-$DEF_VIEW_WIDTH}"
  is_int "$q" || err "quality must be 1-100"
  if [ "$q" -lt 1 ] || [ "$q" -gt 100 ]; then err "quality must be 1-100"; fi
  is_int "$vw" || err "view width must be a number"
  case "$name" in ''|*[!A-Za-z0-9_-]*) err "bad screenshot name: $name" ;; esac
  require_id
  shizuku "screencap -d $ID -p /data/local/tmp/vdshot.png; mkdir -p $SHOT_DIR; cp /data/local/tmp/vdshot.png $SHOT_DIR/$name.png; ls -l $SHOT_DIR/$name.png"
  [ -f "$SHOT_DIR/$name.png" ] || err "screenshot png missing"
  if python3 "$SCRIPT_DIR/shot_jpg.py" "$SHOT_DIR/$name.png" "$SHOT_DIR/$name.jpg" "$q" --width "$vw"; then
    echo "JPG=$SHOT_DIR/$name.jpg (quality $q, view_width $vw)"
    echo "Tap conversion: native = view_coord / scale (origin is 0,0 for full-frame shots)."
  else
    echo "WARN: JPG conversion failed (python3-PIL missing?) — PNG=$SHOT_DIR/$name.png"
  fi
}

cmd_crop() {
  # crop <fx1> <fy1> <fx2> <fy2> [quality] [name] [max_width]
  # Dynamic capture: the AI picks the region (fractions 0..1 of the native
  # frame, seen in the last full screenshot) and gets only that region back
  # at high resolution — cheap on tokens, exact for coordinates.
  # Tap conversion: native_x = origin_x + view_x / scale (see metadata line).
  local fx1="${1:-}" fy1="${2:-}" fx2="${3:-}" fy2="${4:-}"
  [ -n "$fx1" ] && [ -n "$fy1" ] && [ -n "$fx2" ] && [ -n "$fy2" ] || err "usage: vd.sh crop <fx1> <fy1> <fx2> <fy2> [quality] [name] [max_width]  (fractions 0..1)"
  check_fraction "$fx1"; check_fraction "$fy1"; check_fraction "$fx2"; check_fraction "$fy2"
  awk -v a="$fx1" -v b="$fx2" 'BEGIN{exit !(a<b)}' || err "fx1 must be < fx2"
  awk -v a="$fy1" -v b="$fy2" 'BEGIN{exit !(a<b)}' || err "fy1 must be < fy2"
  local q="${5:-80}" name="${6:-vdcrop_$(date +%Y%m%d_%H%M%S)}" mw="${7:-720}"
  is_int "$q" || err "quality must be 1-100"
  if [ "$q" -lt 1 ] || [ "$q" -gt 100 ]; then err "quality must be 1-100"; fi
  is_int "$mw" || err "max width must be a number"
  case "$name" in ''|*[!A-Za-z0-9_-]*) err "bad screenshot name: $name" ;; esac
  require_id
  shizuku "screencap -d $ID -p /data/local/tmp/vdshot.png; mkdir -p $SHOT_DIR; cp /data/local/tmp/vdshot.png $SHOT_DIR/$name.png"
  [ -f "$SHOT_DIR/$name.png" ] || err "screenshot png missing"
  if python3 "$SCRIPT_DIR/shot_jpg.py" "$SHOT_DIR/$name.png" "$SHOT_DIR/$name.jpg" "$q" --width "$mw" --crop "$fx1,$fy1,$fx2,$fy2"; then
    echo "CROP_JPG=$SHOT_DIR/$name.jpg — tap conversion: native = origin + view_coord/scale (see metadata)"
  else
    echo "WARN: JPG conversion failed (python3-PIL missing?) — PNG=$SHOT_DIR/$name.png"
  fi
}

cmd_build() {
  bash "$SCRIPT_DIR/vd_build.sh" "$@"
}

usage() {
  cat <<'EOF'
vd.sh — virtual display control (see SKILL.md for full guide)
  vd.sh create [WIDTH HEIGHT DPI]   omitted = native size auto-detected (no hardcoding)
  vd.sh close                       force-stop tracked VD apps, then release display
  vd.sh apps                        list apps launched on the VD (tracked for close)
  vd.sh handoff [package]           move VD app task to primary for the USER (secure/OTP/etc.)
  vd.sh reclaim <package>           move it back from primary to the VD (re-tracks it)
  vd.sh status                      show VD id / owner pid / log tail
  vd.sh launch-app <package>        open app launcher activity on VD
  vd.sh open <url> [package]        VIEW intent / deep link on VD
  vd.sh wa <phone> [text...]        WhatsApp chat, prefilled text (unicode-safe)
  vd.sh tap <x> <y>                 tap in VD pixels (screenshot first!)
  vd.sh swipe <x1> <y1> <x2> <y2> [ms]
  vd.sh text <words...>             type ASCII text on VD
  vd.sh key <KEYCODE|number>        e.g. KEYCODE_BACK, 66
  vd.sh shot [quality] [name] [viewW]  JPG full frame downscaled to viewW wide, aspect preserved
  vd.sh crop                          dynamic crop: crop <fx1> <fy1> <fx2> <fy2> [q] [name] [maxW]
  vd.sh build [--force]             (re)build vd.dex
EOF
}

case "${1:-}" in
  create)      shift; cmd_create "$@" ;;
  close)       cmd_close ;;
  apps)        cmd_apps ;;
  handoff)     shift; cmd_handoff "$@" ;;
  reclaim)     shift; cmd_reclaim "$@" ;;
  status)      cmd_status ;;
  launch-app)  shift; cmd_launch_app "$@" ;;
  open)        shift; cmd_open "$@" ;;
  wa)          shift; cmd_wa "$@" ;;
  tap)         shift; cmd_tap "$@" ;;
  swipe)       shift; cmd_swipe "$@" ;;
  text)        shift; cmd_text "$@" ;;
  key)         shift; cmd_key "$@" ;;
  shot)        shift; cmd_shot "$@" ;;
  crop)        shift; cmd_crop "$@" ;;
  build)       shift; cmd_build "$@" ;;
  *)           usage; exit 1 ;;
esac
