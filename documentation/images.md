# Images and QR codes

An image hologram paints a picture or a QR code onto maps and hangs them in the air. Nothing is placed in the world:
no item frames, no map files in the world folder. Every player only gets packets.

`/display create <name> image`, or **New** in `/display` and the type **Image or QR code**. A new image shows a QR
code with the text `AsyncDisplay` until you choose something else.

## Where the picture comes from

| `image.source` | Shows |
|---|---|
| `FILE` | A PNG, JPG, GIF or BMP from `plugins/AsyncDisplay/images/`. The editor lists the files there |
| `URL` | A picture from an `http` or `https` link, downloaded once |
| `QR` | A QR code made from `image.qr` (a link or any text, up to 213 letters, umlauts count twice) |

Only the chosen source is used, the other two keys can stay filled.

```yaml
type: hologram
content: IMAGE
image:
  source: FILE
  file: logo.png
  url: ""
  qr: ""
  width: 2
  height: 2
  dither: true
style:
  billboard: FIXED
  view-distance: 64
```

## Size and look

| Key | Meaning |
|---|---|
| `image.width`, `image.height` | Size in blocks, 1 to `images.max-blocks` (8). Every block is one map of 128 x 128 pixels, so 2 x 2 is 256 x 256 |
| `image.dither` | `true` (default): smooth colour steps for photos. Pixel art and logos look sharper with `false`. QR codes never dither |
| `style.billboard` | `FIXED`: faces the direction of the object (turn it with the Rotate tool). Any other value (the editor calls it **To the player**): turns in quarter turns toward each player |
| `style.view-distance` | Seen from up to this many blocks |

The picture keeps its proportions and is centred; the rest of the maps stays see-through. Maps have a fixed set of
about 240 colours, so a photo looks a bit grainy up close.

## Why the block grid

Minecraft draws the content of a map only in an item frame. An item display with a map shows the map item, not the
picture. So an image hologram is a set of invisible glowing item frames, sent as packets. Item frames always sit in
the block grid and face north, south, east or west, so:

- The picture snaps to the block of its position. Moving it moves it block by block.
- Size is whole blocks, `style.scale` does not apply.
- **To the player** turns the picture in quarter turns, it can not follow every angle like a text hologram.
- Glowing frames light the picture fully, also at night.

## In the editor

The object page of an image has **Image** (**Shows** first: File, Link or QR. Pick one and press Save, then only the field for it
appears: the file list, the link or the QR text. Then width, height and, for File and Link, smooth colours; a **Shows: Image**
button changes the object into text, item or block) and **Facing
and range**. Put new files into `images/` and open the page again, the list is read each time.

## Reactions and clicks

Reactions trigger like on every other object: look, near, click, idle, with sounds, messages, commands and so on.
`GLOW` outlines the picture. Pop, bob, spin and other moving effects do not apply, the frames can not move smoothly.
Click reactions work on the picture itself.

## Performance

- Every picture is loaded, scaled and converted once, in the background, and kept in memory while it is in use.
- Each player gets the map pixels of a picture once per world. Walking away and back, moving the picture or turning
  it only sends the small frame packets again.
- One block is one entity per player, counted in the [entity budget](performance.md#entity-budget).

## Errors

A picture that can not be loaded stays empty, and players with the editor permission get a message, for example
when the file is not in `images/`, the download failed or the picture is larger than the limits below.

The picture is tried again by itself: after 30 seconds, then 1, 2, 4 and 8 minutes, from then on every 10 minutes
(`images.retry-seconds` and `images.retry-max-seconds`). As soon as it loads, players in range see it, without a
reload and without joining again. The message and the console warning appear once, not on every try.

A file in `images/` that is replaced by one with the same name shows after `/display reload`. Downloads run a few at a
time, a slow address does not hold back other pictures.

## Settings in `config.yml`

| Key | Default | Meaning |
|---|---|---|
| `images.folder` | `images` | Folder for picture files |
| `images.max-blocks` | `8` | Largest width and height in blocks |
| `images.max-source-pixels` | `4096` | Largest width or height of the source picture |
| `images.max-download-kb` | `4096` | Largest file or download |
| `images.download-timeout-seconds` | `10` | Time limit of a download |
| `images.retry-seconds` | `30` | First wait before a failed picture is tried again, doubled each time; `0` waits for the next save or reload |
| `images.retry-max-seconds` | `600` | Longest wait between two tries |
| `images.allow-urls` | `true` | `false` turns off pictures from links |
| `images.map-id-start` | `1000000000` | First map id used for the packets, far above the ids of real maps |

## Bedrock

Geyser turns the frames into Bedrock item frames. Bedrock has no invisible frames, so Bedrock players may see a frame
border around each map. Not confirmed yet: in an earlier version the frames stayed empty on Bedrock.
`bedrock.visible: false` hides an image from Bedrock players.
