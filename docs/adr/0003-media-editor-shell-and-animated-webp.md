# Video and GIF editors share one shell; animated WebP is muxed in Kotlin

Round 15 adds a video editor in the style of Google Photos and moves the GIF editor onto the same
frame: canvas on top (left in the two-column split layout), a row of tabs, and the tools for the
selected tab below (right). The video editor has 【视频】 (thumbnail timeline with 剪辑 handles,
play, mute) and 【裁剪】 (ratio presets and rotate 90°). The GIF editor has 【动图】 (frame timeline
with 剪辑, play, speed), 【裁剪】 and 【滤镜】. Both always save a new copy; the original is never
overwritten. Video export (`utils/media/VideoExporter.kt`) uses platform codecs only: the decoder
renders into a GL texture, the crop is drawn into the H.264 encoder's input surface at the
cropped size (same resolution), frames outside the 剪辑 range are dropped, audio samples in the
range are copied unless muted, and the source rotation plus the 90° steps are written as MP4
orientation metadata.

Round 16 brings both editors closer to the Google Photos video editor. The shell now stacks, top
to bottom: canvas, a playback bar (▷, position, seek, length — on every tab, times relative to
the 剪辑 range), the selected tab's tools, a thin divider, the tab pills, and 取消 / 保存副本.
There is no grey sheet behind the tools. 保存副本 stays disabled until `MediaEditState.isEdited`.
Tabs are 【视频】/【动图】, 【裁剪】, 【调整】 and 【滤镜】. 【裁剪】 reuses the image editor's crop row:
the 0° angle ruler (拉直, ±45°), then 比例 (the image editor's ratio sheet), 旋转 90°, 自由 and
重置; the crop starts as the largest one with no empty corner. 【调整】 is 对比度 / 饱和度 / 色温
(no 锐化: it is not a colour matrix) and 【滤镜】 the image editor's filters; both fold into one
4x5 colour matrix (`MediaColorGrade`), previewed as a layer paint on the player's TextureView (an
image-view colour filter for GIFs) and applied in the exporter's fragment shader. 拉直 makes the
exporter sample a turned quad of the coded frame (`MediaEditGeometry.sampleQuad`); quarter turns
stay MP4 orientation metadata.

Round 17 follows the Google Photos portrait screenshots. On 【视频】/【动图】 the playback bar is
hidden: the 剪辑 timeline spans the column and is the progress bar, "00:00 / 00:05" is centred
under it, and a round ▷ / ❚❚ sits in the middle of the canvas (`MediaEditorPlaybar` drives the
bar, the round button and the label from the same state). The other tabs keep the bar. One row of
icons follows the time: 静音 (video) or 上一帧 / 下一帧 (GIF, replacing the frame slider), the 1X
speed button and 导出帧. Speed cycles 0.5X → 1X → 1.5X → 2X → 4X; `VideoExporter` divides frame
times by it, keeps at most 60 frames a second and drops audio at any speed other than 1X (no
time-stretching), the GIF exporter divides frame delays. 导出帧 saves the frame under the playhead
as decoded — no crop, colour or 拉直 — as a new JPEG (`FrameExporter`); the editor stays open.
The video editor now opens paused on the first frame. 【裁剪】's 比例 / 旋转 / 自由 are bare line
icons (no circle, no label), 自由 tinted blue while on.

The image toolbox's format conversion keeps animation: GIF → WebP writes an animated WebP and an
animated WebP → GIF writes an animated GIF. Android can only encode still WebP
(`Bitmap.compress`), so each frame is compressed as a still lossy WebP (quality 80) and the
frame bitstreams are muxed into a RIFF `VP8X` + `ANIM` + `ANMF` container by
`utils/media/AnimatedWebp.kt`. Decoding parses the `ANMF` chunks, decodes each frame as a
standalone still WebP with `BitmapFactory`, and composites frames with the container's blend and
dispose flags.

## Considered Options

- **libwebp through the NDK.** Rejected: a native library and its build for every ABI for one
  conversion; the container format is small and documented.
- **`AnimatedImageDrawable` for decoding.** Rejected: it plays frames but exposes no per-frame
  durations or bitmaps for re-encoding.
- **Separate editors with their own layouts.** Rejected: the GIF editor already drifted from the
  image editor's split layout once; one shell keeps the two-column rule (tools column ≥ 200dp) in
  one place.
- **media3-transformer for video export.** Rejected for now: media3 is vendored as AARs in
  `app/libs` for the AOSP build (`generateBp`), so transformer and effect would add more vendored
  binaries; trim, mute, crop and rotate need only a decoder → GL → encoder path.
- **FFmpeg for video export.** Rejected: large native dependency and licensing.

## Consequences

- Animated WebP output is always lossy; transparency survives through the `ALPH` chunk.
- Frame count is capped (512, as for GIF decoding) to bound memory.
- Saving a copy means no MediaStore write permission prompt for files owned by other apps.
- A 拉直 export re-samples the frame (bilinear), so it is slightly softer than a pure crop.
- The video 【裁剪】 page shows a still at the playhead; playing returns to 【视频】.
