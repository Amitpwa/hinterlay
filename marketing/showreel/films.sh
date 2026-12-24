#!/usr/bin/env bash
# Renders both films: each in four chunks of about 29 s at once (the page has no state, so any chunk can start anywhere),
# then joins the chunks without re-encoding and lays the whole soundtrack over the joined picture
# (muxing the sound once avoids AAC gaps at the joins).
#   bash films.sh            -> out/showreel-1920x1080.mp4 and out/showreel-1080x1920.mp4
#   bash films.sh l 2        -> re-render only chunk 2 (58-87 s) of the landscape film, then join again
cd "$(dirname "$0")" || exit 1
node render.mjs audio > out/audio.log 2>&1 || { echo "soundtrack failed"; exit 1; }
if [ -n "$1" ]; then jobs="$1:$2"; else jobs="l:0 l:1 l:2 l:3 p:0 p:1 p:2 p:3"; fi
pids=()
for j in $jobs; do
  B=(0 29 58 87 116.25) # chunk edges in seconds (the film is 116.25 s, frames 0-6974)
  o=${j%%:*}; c=${j##*:}; a=${B[$c]}; b=${B[$((c + 1))]}
  node render.mjs film "$o" "$a" "$b" "${o}_c$c" > "out/film_${o}_c$c.log" 2>&1 &
  pids+=($!)
done
fail=0
for p in "${pids[@]}"; do wait "$p" || fail=1; done
[ $fail = 0 ] || { echo "a chunk failed: see out/film_*.log"; exit 1; }
for o in l p; do
  if [ "$o" = l ]; then name=showreel-1920x1080; else name=showreel-1080x1920; fi
  # MP4 chunks joined by stream copy lose a frame at every join (B-frame timing offsets); MPEG-TS joins them cleanly
  parts=""
  for c in 0 1 2 3; do
    ffmpeg -y -loglevel error -i "out/${o}_c$c.mp4" -map 0:v -c copy -bsf:v h264_mp4toannexb -f mpegts "out/${o}_c$c.ts" || exit 1
    parts="$parts${parts:+|}out/${o}_c$c.ts"
  done
  ffmpeg -y -loglevel error -i "concat:$parts" -i out/showreel.wav -map 0:v -map 1:a \
    -c:v copy -c:a aac -b:a 320k -movflags +faststart "out/$name.mp4" || { echo "join failed ($o)"; exit 1; }
  echo "wrote out/$name.mp4"
done
