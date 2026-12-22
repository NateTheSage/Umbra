#!/bin/sh
# Build Umbra's page, which .github/workflows/site.yml puts on GitHub Pages.
#   sh site/build.sh <out dir> [site url]
set -eu
out=${1:?usage: build.sh <out dir> [site url]}
url=${2:-https://natethesage.github.io/Umbra}
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$out"
for f in style.css pattern.svg lato-regular.woff2 lato-bold.woff2 lato-OFL.txt rubik-OFL.txt; do
  cp "$here/$f" "$out/$f"
done
cp "$here/../branding/umbra-mark.svg" "$out/mark.svg"
cp "$here/../branding/social-preview.png" "$out/"
# The wordmark's font is a cut of Rubik (see branding/README.md).
cp "$here/../app/src/main/res/font/stealth_medium.ttf" "$out/wordmark.ttf"
sed "s#@URL@#${url%/}#g" "$here/index.html" > "$out/index.html"
