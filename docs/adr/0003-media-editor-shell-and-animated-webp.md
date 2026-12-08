# Video and GIF editors share one shell; animated WebP is muxed in Kotlin

Round 15 adds a video editor in the style of Google Photos and moves the GIF editor onto the same
frame: canvas on top (left in the two-column split layout), a row of tabs, and the tools for the
selected tab below (right). The video editor has 【视频】 (thumbnail timeline with 剪辑 handles,
play, mute) and 【裁剪】 (ratio presets and rotate 90°). The GIF editor has 【动图】 (frame timeline
with 剪辑, play, speed), 【裁剪】 and 【滤镜】. Both always save a new copy; the original is never
overwritten. Video export uses `androidx.media3:media3-transformer` (MP4, same resolution;
`ClippingConfiguration` for 剪辑, `setRemoveAudio` for mute, crop and rotation as video effects).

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
- **FFmpeg for video export.** Rejected: large native dependency and licensing; media3 is already
  in the app for playback.

## Consequences

- Animated WebP output is always lossy; transparency survives through the `ALPH` chunk.
- Frame count is capped (512, as for GIF decoding) to bound memory.
- Saving a copy means no MediaStore write permission prompt for files owned by other apps.
