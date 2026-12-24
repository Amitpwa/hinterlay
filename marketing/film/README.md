# Landing-page fly-over film

A 14.5 s, 1440x1152, 60 fps 3D fly-over of `marketing/landing/index.html`, ending on a title card.

1. `npm i` (playwright-core only; it drives the system Edge on the real GPU: D3D11 via ANGLE).
2. `node capture.mjs` -> `capture/` (page without the lifting pieces, each piece on transparent, `layers.json` with positions + section anchors).
3. `node render.mjs check` (camera speed never dips, no zoom-in before the overhead),
   `node render.mjs stills` (0, 1.6, 2.5, 5, 6.5, 9.3, 11 s -> `frames/`),
   `node render.mjs film` -> `hinterlay-flyover.mp4` (16 motion-blur subframes per frame, silent).

Inputs filled from the app: brand Hinterlay, logo `landing/img/logo.svg`, closing line
"Your words, behind anything." + italic "Made right on your phone.", no track (add licensed audio on the platform:
hit at 9.97 s, whooshes at 8.66 and 9.80 s).
Timing is locked to the captured page: cruise speed is solved so the footer title crosses the frame centre at 8.0 s.
