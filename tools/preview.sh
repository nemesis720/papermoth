#!/usr/bin/env bash
# Draws docs/preview.png from the app's own code. Run ./build.sh first. Needs Pillow, Roboto and Noto Color Emoji.
set -euo pipefail
cd "$(dirname "$0")/.."
javac -nowarn -cp out/classes:out/tests -d out/tests tools/Preview.java
java -Djava.awt.headless=true -cp out/tests:out/classes io.github.nemesis720.hush.Preview
python3 - <<'P'
import glob
from PIL import Image, ImageDraw, ImageFont
F = ImageFont.truetype(glob.glob('/usr/share/fonts/**/NotoColorEmoji.ttf', recursive=True)[0], 109)
ims = {}
for p in sorted(glob.glob('out/shots/*.txt')):
    im = Image.open(p[:-3] + 'png').convert('RGBA')
    faces = 'emoji' in p
    clip = im.copy()
    for l in open(p, encoding='utf-8'):
        s, x, y, z = l.rstrip('\n').split('\t'); x, y, z = float(x), float(y), float(z)
        e = Image.new('RGBA', (136, 128)); ImageDraw.Draw(e).text((0, 0), s, font=F, embedded_color=True)
        k = z * 1.17; e = e.resize((round(k), round(k * 128 / 136)), Image.LANCZOS)
        clip.alpha_composite(e, (max(0, round(x - e.width / 2)), max(0, round(y - e.height / 2))))
    if faces:                                    # keep the bottom keys in front
        b = im.height - round((54 + 5) * 2.75); clip.paste(im.crop((0, b, im.width, im.height)), (0, b))
    ims[p.split('/')[-1][:-4]] = clip.convert('RGB')
order = ['storm-fix', 'evening-held', 'night-emoji', 'night-save', 'evening-symbols', 'plain-idle']
hs = [max(ims[n].height for n in order[i:i + 2]) for i in (0, 2, 4)]
sheet = Image.new('RGB', (2 * 1080 + 90, sum(hs) + 120), '#050807')
y = 30
for r in range(3):
    for c in range(2): sheet.paste(ims[order[r * 2 + c]], (30 + c * 1110, y))
    y += hs[r] + 30
sheet.save('docs/preview.png') if __import__('os').path.isdir('docs') else None
ims['storm-pin'].save('out/shots/pin-final.png')
P
