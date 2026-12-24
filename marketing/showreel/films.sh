#!/usr/bin/env bash
# Renders the films in chunks of about 29 s (the page has no state, so any chunk can start anywhere), at most JOBS
# chunks at once, then joins the chunks without re-encoding and lays the whole soundtrack over the joined picture
# (muxing the sound once avoids AAC gaps at the joins). Each chunk is a browser plus an x264 encoder; eight at once ran
# this 24 GB machine out of memory (2026-12-24), so the default is four.
#   bash films.sh            -> out/showreel-1920x1080.mp4 and out/showreel-1080x1920.mp4
#   bash films.sh l          -> only the landscape film (p: only the portrait one)
#   bash films.sh l 2        -> re-render only chunk 2 (58-87 s) of the landscape film, then join it again
#   CHUNKS="3 4" bash films.sh -> re-render chunks 3 and 4 of both films (the soundtrack too), then join both
#   bash films.sh join l     -> join the landscape chunks already rendered, with the existing out/showreel.wav
#   JOBS=2 bash films.sh     -> at most two chunks at once
cd "$(dirname "$0")" || exit 1
B=(0 29 58 87 104.5 122.25) # chunk edges in seconds (the film is 122.25 s, frames 0-7334)
N=$((${#B[@]} - 1)) # chunks
JOBS=${JOBS:-4}
CHUNKS=${CHUNKS:-$(seq -s ' ' 0 $((N - 1)))}
if [ "$1" = join ]; then films="${2:-l p}"; todo=""
elif [ -n "$2" ]; then films="$1"; todo="$1:$2"
else films="${1:-l p}"; todo=""; for o in $films; do for c in $CHUNKS; do todo="$todo $o:$c"; done; done; fi
if [ -n "$todo" ]; then
  node render.mjs audio > out/audio.log 2>&1 || { echo "soundtrack failed"; exit 1; }
  for j in $todo; do
    while [ "$(jobs -rp | wc -l)" -ge "$JOBS" ]; do sleep 2; done
    o=${j%%:*}; c=${j##*:}; n="${o}_c$c"
    echo running > "out/film_$n.rc"
    ( node render.mjs film "$o" "${B[$c]}" "${B[$((c + 1))]}" "$n" > "out/film_$n.log" 2>&1; echo $? > "out/film_$n.rc" ) &
  done
  wait
  for j in $todo; do
    n="${j%%:*}_c${j##*:}"
    [ "$(cat "out/film_$n.rc")" = 0 ] || { echo "chunk $n failed: see out/film_$n.log"; exit 1; }
  done
fi
for o in $films; do
  if [ "$o" = l ]; then name=showreel-1920x1080; else name=showreel-1080x1920; fi
  # MP4 chunks joined by stream copy lose a frame at every join (B-frame timing offsets); MPEG-TS joins them cleanly
  parts=""
  for c in $(seq 0 $((N - 1))); do
    ffmpeg -y -loglevel error -i "out/${o}_c$c.mp4" -map 0:v -c copy -bsf:v h264_mp4toannexb -f mpegts "out/${o}_c$c.ts" || exit 1
    parts="$parts${parts:+|}out/${o}_c$c.ts"
  done
  ffmpeg -y -loglevel error -i "concat:$parts" -i out/showreel.wav -map 0:v -map 1:a \
    -c:v copy -c:a aac -b:a 320k -movflags +faststart "out/$name.mp4" || { echo "join failed ($o)"; exit 1; }
  echo "wrote out/$name.mp4"
done
