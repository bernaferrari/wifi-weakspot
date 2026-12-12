# WiFi Weakspot promo

Both MP4s run for 20 seconds at 30 fps with stereo audio. Use the vertical cut for short-form feeds and the wide cut for landscape players. The matching JPEGs are standalone thumbnails.

## Rebuild

From this folder, with Node.js 22 or newer, uv and FFmpeg with libx264 installed, run

```sh
npm ci
npm run render
```

This regenerates both covers and both videos. The score and static font instances are under ignored `build/`. Delete the two TTFs there to refresh them after changing font settings.

## Edit

- `film.cjs` draws the titles, signal meter, waves, device, touch effects and covers. Times are in seconds. The opening runs to 4s, Rooms to 8s, coverage to 12s, channels to 17s and the end card to 20s.
- `screens/` contains four English emulator captures with example data from `store-listing/en-US/raw/phone/`. Preserve the 1080 × 2340 dimensions and check the touch locations if you swap them. The icon comes from `store-listing/en-US/graphics/`.
- `music.py` synthesizes the original 120 BPM score and transition sounds. The exported mix contains no samples or voice-over.
- `font.py` prepares Google Sans Flex from the repository's store listing. See `../store-listing/fonts/OFL.txt`.

After the first render, run `node film.cjs proof` or `node film.cjs wide proof` to review eight moments in a contact sheet under `build/`.
