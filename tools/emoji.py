#!/usr/bin/env python3
"""Makes assets/emoji.txt from unicode-emoji-json (MIT): a line per group, '#name' then its emoji. Usage: emoji.py <data-by-group.json>"""
import json, sys
g = json.load(open(sys.argv[1])); g = g if isinstance(g, list) else [dict(name=k, emojis=v) for k, v in g.items()]
with open('assets/emoji.txt', 'w') as f:
    for x in g: f.write('#' + x['name'] + '\n' + ' '.join(e['emoji'] for e in x['emojis']) + '\n')
print([(x['name'], len(x['emojis'])) for x in g])
