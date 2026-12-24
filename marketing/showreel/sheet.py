"""Contact sheet of rendered stills for review: python sheet.py <dir> <out.png> [cols] [thumb_width] [filter]"""
import sys, glob, os
from PIL import Image, ImageDraw

d, outp = sys.argv[1], sys.argv[2]
cols = int(sys.argv[3]) if len(sys.argv) > 3 else 4
tw = int(sys.argv[4]) if len(sys.argv) > 4 else 480
flt = sys.argv[5] if len(sys.argv) > 5 else ''
tmin = float(sys.argv[6]) if len(sys.argv) > 6 else -1
tmax = float(sys.argv[7]) if len(sys.argv) > 7 else 1e9
def tof(f):
    try: return float(os.path.basename(f).split('_')[-1].replace('.png', ''))
    except ValueError: return -1
files = sorted((f for f in glob.glob(os.path.join(d, '*.png')) if flt in os.path.basename(f) and tmin <= tof(f) < tmax), key=tof)
ims = []
for f in files:
    im = Image.open(f).convert('RGB')
    w, h = im.size
    th = round(h * tw / w)
    im = im.resize((tw, th), Image.LANCZOS)
    dr = ImageDraw.Draw(im)
    label = os.path.basename(f).split('_')[-1].replace('.png', '')
    dr.rectangle([0, 0, 64, 18], fill=(255, 0, 255))
    dr.text((4, 3), label, fill=(255, 255, 255))
    ims.append(im)
if not ims:
    sys.exit('no images')
th = ims[0].size[1]
rows = (len(ims) + cols - 1) // cols
sheet = Image.new('RGB', (cols * (tw + 6), rows * (th + 6)), (90, 90, 90))
for i, im in enumerate(ims):
    sheet.paste(im, ((i % cols) * (tw + 6), (i // cols) * (th + 6)))
sheet.save(outp)
print(outp, sheet.size, len(ims))
