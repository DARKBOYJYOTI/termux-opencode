#!/usr/bin/env python3
import sys

def main() -> int:
    args = sys.argv[1:]
    if len(args) < 2:
        print(__doc__, file=sys.stderr)
        return 2
    src, dst = args[0], args[1]
    quality = 75
    view_width = None
    crop = None
    rest = args[2:]
    i = 0
    while i < len(rest):
        tok = rest[i]
        if tok == "--width" and i + 1 < len(rest):
            view_width = int(rest[i + 1])
            i += 2
        elif tok == "--crop" and i + 1 < len(rest):
            crop = [float(x) for x in rest[i + 1].split(",")]
            if len(crop) != 4 or not (0.0 <= crop[0] < crop[2] <= 1.0) or not (0.0 <= crop[1] < crop[3] <= 1.0):
                print(f"bad --crop value: {rest[i + 1]}", file=sys.stderr)
                return 2
            i += 2
        elif tok.isdigit():
            quality = int(tok)
            i += 1
        else:
            print(f"unknown argument: {tok}", file=sys.stderr)
            return 2
    quality = max(1, min(100, quality))

    from PIL import Image, ImageStat

    im = Image.open(src).convert("RGB")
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
    im.save(dst, "JPEG", quality=quality, optimize=True)
    print(
        f"native={nw}x{nh} crop={ox},{oy},{ox + cw},{oy + ch} ({cw}x{ch}) "
        f"out={im.width}x{im.height} scale={scale:.4f} origin={ox},{oy} "
        f"q={quality} -> {dst}"
    )
    lo, hi = im.convert("L").getextrema()
    mean = ImageStat.Stat(im.convert("L")).mean[0]
    if hi < 8 or mean < 1.0:
        print(
            "WARNING: frame is (near) black — possible FLAG_SECURE secure "
            "window (or paused display). Tell the user it looks like a "
            "secure-flag window; do not tap blindly. Check `vd.sh status` "
            "to rule out a paused display."
        )
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
