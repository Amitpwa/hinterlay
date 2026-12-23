"""Pull review frames out of a finished film, named by their time so sheet.py can lay them out.
usage: python frames.py <film.mp4> <out dir> <prefix> [every n frames] [offset frame]
  python frames.py out/showreel-1920x1080.mp4 out/ff l 15 8   -> one frame per beat, half a beat after each beat
"""
import os
import sys
import cv2

src, outd, pre = sys.argv[1], sys.argv[2], sys.argv[3]
every = int(sys.argv[4]) if len(sys.argv) > 4 else 15
off = int(sys.argv[5]) if len(sys.argv) > 5 else 0
os.makedirs(outd, exist_ok=True)
cap = cv2.VideoCapture(src)
fps = cap.get(cv2.CAP_PROP_FPS)
n = kept = 0
while True:
    ok, img = cap.read()
    if not ok:
        break
    if n % every == off:
        cv2.imwrite(os.path.join(outd, f'{pre}_{n / fps:06.3f}.png'), img)
        kept += 1
    n += 1
print(f'{src}: {n} frames at {fps:g} fps ({n / fps:.3f} s), kept {kept}')
