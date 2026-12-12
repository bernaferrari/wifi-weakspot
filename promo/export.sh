#!/bin/bash
set -eo pipefail
cd "$(dirname "$0")"
mkdir -p build
if [ ! -f build/790.ttf ]; then uv run --with fonttools --with brotli python font.py; fi
uv run --with numpy python music.py
render(){
 node film.cjs "$1" | ffmpeg -loglevel error -y -f rawvideo -pix_fmt rgba -s "$2" -framerate 30 -i - -i build/score.wav -vf 'scale=out_color_matrix=bt709,format=yuv420p' -colorspace bt709 -color_trc bt709 -color_primaries bt709 -c:v libx264 -crf 16 -preset veryfast -c:a aac -b:a 256k -movflags +faststart "WiFi-Weakspot-$1.mp4"
}
node film.cjs cover
node film.cjs wide cover
render vertical 1080x1920 &
first=$!
render wide 1920x1080
wait "$first"
