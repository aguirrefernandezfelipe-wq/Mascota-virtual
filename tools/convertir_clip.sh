#!/bin/bash
# Convierte un video con fondo verde liso a animación .webp transparente.
# Uso: ./convertir_clip.sh entrada.mp4 idle1.webp
# Requiere ffmpeg. Deja el resultado en app/src/main/assets/pet/
IN="$1"; OUT="$2"
ffmpeg -y -i "$IN" -vf "fps=15,chromakey=0x00FF00:0.15:0.08,scale=360:-1" \
  -c:v libwebp_anim -lossless 0 -q:v 75 -loop 0 -an \
  "$(dirname "$0")/../app/src/main/assets/pet/$OUT"
