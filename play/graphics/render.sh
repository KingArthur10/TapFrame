#!/bin/sh
# Renders the Play Store graphics from their SVG sources (needs rsvg-convert and ImageMagick).
set -e
cd "$(dirname "$0")"
rsvg-convert -w 512 -h 512 icon.svg -o icon-512.png
magick icon-512.png PNG32:icon-512.png        # Play asks for a 32-bit PNG
rsvg-convert -w 1024 -h 500 feature-graphic.svg -o feature-graphic.png
magick feature-graphic.png -alpha off PNG24:feature-graphic.png   # no transparency allowed
