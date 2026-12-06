#!/bin/sh
# App Store In-App Event images for "Spirit: 23 Years Since Landing" (event 6843753054).
# Usage: crops.sh <dir with the NASA originals>   writes the crops next to this file.
# Originals (public domain, https://images-assets.nasa.gov/image/<id>/<id>~orig.jpg):
#   PIA07997  "A Moment Frozen in Time", sunset at Gusev crater, sol 489   NASA/JPL/Texas A&M/Cornell
#   PIA16440  "Spirit Mars Rover in McMurdo Panorama"                      NASA/JPL-Caltech/Cornell Univ./Arizona State Univ.
#   PIA03231  "Special-Effects Spirit on Flank of Husband Hill" (synthetic: rover model in Spirit's own panorama)
#             NASA/JPL-Solar System Visualization Team
# Apple's spec (GET /v1/appAssetLibraryRefData): EVENT_CARD_ASSET 16:9, 1920x1080 to 3840x2160;
# EVENT_DETAILS_PAGE_ASSET 9:16, 1080x1920 to 2160x3840; JPG or PNG, no alpha.
set -e
SRC="$1"; OUT="$(cd "$(dirname "$0")" && pwd)"
crop() { magick "$SRC/$1.jpg" -crop "$2" +repage -resize "$3!" -strip -quality 92 "$OUT/$4"; }

crop PIA07997 2480x1395+3+519     2480x1395 sunset-card-2480x1395.jpg
crop PIA07997 1076x1913+882+1     1080x1920 sunset-details-1080x1920.jpg
crop PIA16440 4352x2448+2900+0    3840x2160 mcmurdo-card-3840x2160.jpg
crop PIA16440 1377x2448+5120+0    1377x2448 mcmurdo-details-1377x2448.jpg
crop PIA03231 7008x3942+5500+2100 3840x2160 husband-card-3840x2160.jpg
crop PIA03231 2970x5280+8425+1327 2160x3840 husband-details-2160x3840.jpg
