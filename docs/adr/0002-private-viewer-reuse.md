# Private photos open in the normal viewer through an app-only FileProvider

Tapping a photo in 私密相册 (locked album) or 证件夹 (ID folder) used to open a small
bottom-sheet preview with no zoom, no swiping and no video playback. It now opens
`ViewActivity`, the same viewer the gallery uses. The private screen starts it with
`ACTION_VIEW` over content Uris from `PrivateMediaProvider`, a `FileProvider` subclass that
serves only `files/locked_vault/` and `files/id_licenses/`. It is not exported, never granted
to other apps, and refuses to open files while the privacy session is locked. An extra marks
the viewer as private. In that mode it hides share, edit, favourite, use as, info (location)
and the toolbox, and shows only the source's own actions: move out or delete permanently in the
locked album, replace or delete in the ID folder. Those actions go back to the private screen
as an activity result, and the screen runs them with its existing repository code.

## Considered Options

- **Keep a separate private viewer.** Rejected: it would duplicate zoom, swiping, video and
  motion-photo playback, and it would drift from the gallery viewer the user expects.
- **Add the private folders to the existing `.fileprovider`.** Rejected: that provider exists
  to grant share copies to other apps. Keeping private files on their own authority means no
  share path can ever produce a Uri for them.
- **`FLAG_SECURE` on the private viewer.** Not adopted (Q24): screenshots of the user's own ID
  photos stay possible, as in the rest of the app.

## Consequences

- The PIN session survives going from the list to the viewer and back. Leaving the app from the
  viewer relocks the session and closes the viewer, so coming back lands on the PIN prompt.
- Picture-in-picture is disabled for private videos.
- Vault files are stored as `<id>.dat`; the provider takes the MIME type and display name from
  the vault index so the viewer can tell photos from videos.
