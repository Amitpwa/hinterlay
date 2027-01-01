# Plan: Studio, a vector design board for cards, logos and image assets

Status: plan only (2027-01-01). Nothing built yet. Owner's request, in short: a Figma-like editor inside the
app where people draw cards and logos from primitives, name frames, and every frame becomes an image asset
they can drop into a video (new timeline section) or a photo, or export in high quality.

Working name in the app: **Studio** (short, fits the radial menu and a button). Each named frame is a
**Design**; in the video and photo editors they show up as **My designs**.

---

## 1. What others do, and what we take from it

| App | What works | What hurts on a phone | What we take |
|---|---|---|---|
| Figma (phone app) | The model: frames, layers, fills/strokes/effects, booleans as live groups | Phone app is view/comment only; Figma staff say editing isn't optimised for mobile. On iPad, users report accidental drags while panning and tap-drag conflicts | The data model, not the UI. Solve the gesture conflict from day one |
| Canva (mobile) | A bottom bar that changes with the selection ("quick actions"), long-press for more, Layers as a list you drag to reorder, shapes with corner radius | Shapes can't be booleaned; uploaded shapes only recolour; images go in "Frames", a separate concept | The contextual bottom bar and the simple layers sheet |
| Linearity Curve / Vectornator, Affinity Designer iPad, Vector Ink (Android) | Real vector tools on touch: shape builder, booleans, pen and node editing | Dense toolbars, many modes, steep learning; iDesign users note booleans leave too many nodes | Booleans and point editing, hidden behind the contextual bar until needed |
| CapCut / InShot | Everything returns straight into the video | No real design tools | The round trip: "Create asset" from the video, "Use in video" back |

Sources are at the end. No hands-on review compares these on the same tasks, so the table is from app
listings, help pages and user reports.

## 2. Principles (the "user loves it" part)

1. **Never a blank page.** Studio opens with a frame already sized for where it will be used (the video's
   ratio, or a card), plus a row of starters (quote card, price tag, logo badge, lower third, event invite,
   business card) built from the same primitives, so every part stays editable.
2. **One finger edits, two fingers move the view.** Tap selects. One-finger drag moves what's selected. Two
   fingers always pan and zoom the board, even over an object. That removes the Figma iPad complaint. Drag on
   empty space draws a selection box; a second tap on a selected object goes into it (group, then shape).
3. **The bottom bar is the only toolbar.** It shows what fits the selection (section 4), in the app's
   black-and-white design system: hairline pills, no purple, no hard shadows in the UI. The user's own design
   can have any colour, shadow or glow.
4. **Every change shows live, every change can be undone.** The same undo/redo as the photo editor, held
   steps after 500 ms of stillness, autosave, hold-to-compare.
5. **Precision without a mouse.** Smart guides with a soft haptic tick when something snaps (to frame edges,
   centres, other objects, equal spacing), a nudge pad (1 px, with a 10 px long-press), and an inspector sheet
   with X / Y / W / H / rotation fields.
6. **Sharp at any size.** Designs stay vectors until the moment they are used. A design placed in a 4K video
   is drawn at 4K, not stretched from a thumbnail.
7. **Plain words.** "Cut out" (Subtract), "Keep the overlap" (Intersect), "Join" (Union), "Cut the
   overlap" (Exclude), each with a small picture. Figma's names show as the second line, for people who know them.

## 3. What you can make with it

**Board and frames**
- A board with as many frames as you like. A frame has a name, a size preset (Square 1080, Portrait 4:5,
  Story 9:16, Landscape 16:9, Logo 1024, Lower third 1920x360, Sticker = transparent, Custom), a background
  (colour, gradient, image or none), and "Clip content".
- Each frame is one Design. Renaming the frame renames the asset.

**Primitives**
- Rectangle (corner radius for each corner, or one radius for all, plus smooth "squircle" corners),
  ellipse/circle (arc and ring), line/arrow (arrow-heads at either end), polygon (3-12 sides), star (points,
  inner radius).
- Text: any app font, size, weight, spacing, line height, alignment, text on a curve (we already draw
  `drawTextOnPath`), and "Turn into shapes" so text can be booleaned.
- Image: from the phone or from My stickers, placed in its own box or **inside a shape** (the shape becomes
  a mask: round photo, photo in a star, photo in text), with fit / fill / crop, and the existing subject
  cut-out ("Cut out the subject").
- Pen (phase 2): tap for a corner point, drag for a curve, tap the first point to close; point editing of
  any shape ("Edit points").

**Style, for each object**
- Fills, stacked: solid, linear gradient, radial gradient, image. Each fill has its own opacity.
- Stroke: width, inside / centre / outside, dashes, round or square ends.
- Opacity, blend mode (the 12 the video Blend panel already has).
- Effects, stacked:
  - drop shadow (soft, long, glow);
  - inner shadow;
  - blur;
  - background blur;
  - noise.
- **Glass**, one tap: background blur + 15% white fill + a 1 px light edge + a little noise. This is the
  glassmorphism look.
- Colour picker: wheel + hex + eyedropper (pick from any image on the board) + the design's own colours +
  colours read from the user's last photo (we already compute a palette in `SmartSuggest`).

**Arranging**
- Group, boolean groups (Join / Cut out / Keep the overlap / Cut the overlap), which stay live: the pieces
  can still be moved or restyled. **Flatten** turns one into a single shape.
- Align (left, centre, right, top, middle, bottom, to the frame) and distribute evenly.
- Bring forward / send back, lock, hide, duplicate (with a "repeat the last move" trick for rows of shapes),
  flip, rotate 90°.

**Layers sheet**
- A half-height bottom sheet, one row per layer with a live thumbnail, name, eye and lock.
- Drag a row to reorder, drag it onto a group row to put it inside, swipe a row to delete.
- Long-press a row to rename or select several. The sheet follows the selection on the board.

## 4. The contextual bottom bar

| Selected | Bar (left to right; the rest under "More") |
|---|---|
| Nothing | Add (shape, text, image, frame, starter) · Frames · Layers · Background |
| Frame | Name · Size · Background · Export · Use in video / photo |
| Shape | Fill · Stroke · Corners · Effects · Opacity · Arrange · More (edit points, flatten, duplicate, lock, delete) |
| Text | Edit · Font · Style · Fill · Effects · Arrange · More (turn into shapes) |
| Image | Replace · Crop · Cut out the subject · Adjust (the 12 looks) · Effects · Arrange |
| 2+ objects | Combine (the 4 booleans) · Group · Align · Distribute · Arrange |

Top bar: back, frame name, undo, redo, Export. Under it, the collapsible editor banner ad the photo and video
editors already use (`ads/EditorBanner.kt`).

## 5. Getting designs into videos and photos

- **From the video editor:** a new timeline lane, **Designs** (between "Stickers & pictures" and the video), and
  a **Design** tool. Tapping the lane icon opens a sheet of the user's designs (thumbnails by frame name) with
  "New design" first. "New design" opens Studio with a frame of the video's ratio; **Use in video** returns
  with it placed at the playhead. A design in the video works like a picture today: keyframes, in/out
  motion, behind or in front of the subject, perspective, blend.
- **From the photo editor:** the Picture sheet gets **My designs** next to Cut-out sticker / Whole picture /
  My stickers.
- **Live or copied?** Placing a design links to it and keeps a snapshot. If the design changes later, the video
  shows "Design changed · Update". Nothing changes behind the user's back, and drafts never break if the design
  is deleted (the snapshot stays).
- **Sharp:** video export draws the design from its vectors at the export's size for every frame it needs
  (cached per size), so 1080p and 4K stay crisp; the preview uses a 480-px cache.
- **Elsewhere:** the Create radial menu gets a **Design** spoke; Library gets a **Designs** chip next to the
  folders.

## 6. Export

- PNG (transparent), JPG, WebP at 1x / 2x / 3x / 4x or a custom width.
- Sticker: it goes straight into the WhatsApp pack (512 px, transparent).
- Phase 2: **SVG** and **PDF** (print cards). Both can be written from the same node tree. Background blur
  and noise can't be true vectors, so SVG marks those layers as pictures.
- Share sheet and "Save to gallery" (Pictures/Hinterlay/Designs).
- Export shows the same ad flow as the photo editor (interstitial when ready, at most one per 90 s) and adds
  the "Made with Hinterlay" mark with the same paid switch.

## 7. How it is built (fits the current code)

- **Model** `studio/StudioModel.kt`: `StudioDoc(frames)` → node tree. `Node` is one of Frame / Group /
  BooleanGroup(op) / Rect / Ellipse / Line / Polygon / Star / Path / Text / Image. Each node has a
  transform, fills, strokes, effects, opacity, blend, visible and locked. Saved as JSON in
  `filesDir/studio/<docId>.json` (tmp + rename, like video drafts); images are copied into
  `filesDir/studio/media/`.
- **One renderer** `studio/StudioRender.kt` draws the board, the thumbnails, exports and video frames (the same
  idea as `Compositor` and `VideoRenderer.finish`).
  - Shapes become `android.graphics.Path`. Booleans use `Path.op` (UNION, DIFFERENCE, INTERSECT, XOR; API 19+,
    so no library and no APK growth). Text becomes shapes through `Paint.getTextPath`.
  - Shadows: blurred copies of the shape's alpha.
  - Blur: `RenderEffect` on Android 12+. Android 10-11 falls back to the CPU blur already in
    `PhotoFx.blur` (internal, reusable).
  - Noise: the grain code in `PhotoFx`.
  - Each node's effects are cached as a bitmap and redrawn only when that node changes, so dragging stays at
    60 fps.
- **Editor** `ui/studio/StudioScreen.kt` (board, gestures, guides), `StudioBar.kt` (contextual bar),
  `LayersSheet.kt`, `ColorPicker.kt`, `StudioViewModel.kt` (selection, undo/redo, autosave).
- **Video:** `VideoText` gets `design: DesignRef(docId, frameId, version)`. The renderer asks
  `StudioRender` for the frame at the size it needs. It is a CPU path like photo clips, so `gpuPlan` sends
  those frames to the CPU.
- **Privacy:** Studio shows the user's pictures and typed words, so the board, the layer names and the text
  fields get `.privatePhoto()` (Clarity masks them), as the project rule says. Nothing leaves the phone. No
  privacy-policy change is needed.
- **Analytics** (counts only, never content): `studio_opened`, `design_created`, `design_used_in_video`,
  `design_used_in_photo`, `design_exported` (format), `boolean_used`, `starter_used`.

## 8. Phases

| Phase | Contents | Rough size |
|---|---|---|
| **1. Core (a release of its own)** | Board + named frames, rect/ellipse/line/polygon/star, text, image and image-in-shape, fills/gradients, stroke, corners, opacity, drop shadow, blur, glass, noise, layers sheet, group, 4 live booleans + flatten, align/snap/guides, undo/redo, autosave, PNG/JPG/WebP export, Designs lane in video, My designs in photo, 6 starters | The biggest feature since the video editor: several sessions. Built and emulator-checked piece by piece |
| **2. Pro** | Pen + point editing, text on curve in Studio, inner shadow, SVG + PDF export, linked-design update prompt, more starters, brand colours | A release after phase 1 |
| **3. Later, only if people use it** | Reusable components (change once, updates everywhere), import SVG, auto layout for cards, animated designs (keyframes inside the design) | Decide from the analytics |

Phase 1 acceptance, emulator-checked before release:
1. Make a card with a rounded rectangle, a photo inside a circle, a gradient, a glass panel and a shadow.
2. Make a logo by cutting a circle out of a star.
3. Rename the frame.
4. Drop the design into a video behind the subject, export 1080p, and check the edges stay sharp.
5. Put it into a photo.
6. Export a transparent PNG.
7. Undo everything step by step.
8. Dark and light mode.

## 9. Risks and limits (honest list)

- **Scope.** This is a second app inside the app. Phase 1 must stay phase 1, or it never ships.
- **Small screen.** Fine work needs zoom. Guides, the nudge pad and the inspector exist for this, but a
  phone will never feel like a desktop.
- **Pen on touch** is hard for most people. That's why it is phase 2, and shapes + booleans come first.
- **Background blur and many shadows cost time** on slow phones (Android 10-11 with no `RenderEffect`).
  The effect caching above is the plan; measure on the Moto G85 and an older device.
- **Booleans** can create many points on complex shapes (iDesign users report this). Live boolean groups
  keep the originals, so the user can always go back.
- Two-finger gestures **can't be tested on the emulator** (adb sends one finger): pinch zoom needs the phone.

## 10. Decisions for the owner

1. Name: **Studio** (this plan) or another?
2. Free for everyone, or keep SVG/PDF export for supporters (like the mark)? The plan assumes free; ads
   show in the editor and on export.
3. Linked designs with an "Update" prompt (this plan), or always a copy?

## Sources

- [Linearity Curve on the App Store](https://apps.apple.com/app/vectornator-vector-design-art/id1219074514)
- [Affinity Designer 2 for iPad](https://apps.apple.com/us/app/id1616833418)
- [Vector Ink on Google Play](https://play.google.com/store/apps/details?id=com.app.vectorink)
- [iDesign on the App Store](https://apps.apple.com/sg/app/idesign/id342790226)
- [Figma on the App Store](https://apps.apple.com/us/app/figma/id1152747299)
- [Figma forum: accidental drags while panning](https://forum.figma.com/suggest-a-feature-11/feature-request-prevent-simultaneous-tap-and-drag-on-touchscreens-39114)
- [Figma forum: select and drag with a single tap on iPad](https://forum.figma.com/suggest-a-feature-11/prevent-select-and-drag-with-a-single-tap-on-ipad-like-figjam-app-42995)
- [Figma help: FigJam on iPad](https://help.figma.com/hc/en-us/articles/4502073572247)
- [Canva help: layers and arranging](https://www.canva.com/help/finding-and-arranging-layers/)
- [Canva help: shapes](https://www.canva.com/help/add-edit-shapes/)
- [Canva help: quick actions toolbar](https://www.canva.com/en_gb/help/glow-up/)
- [Android Path.Op](https://developer.android.com/reference/android/graphics/Path.Op)
- [Compose AndroidPath](https://developer.android.com/reference/kotlin/androidx/compose/ui/graphics/AndroidPath)
