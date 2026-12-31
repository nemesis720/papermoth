#!/usr/bin/env python3
"""Makes assets/words.txt: one word per line, a frequency digit pair first (zipf x 10), '-' marks words that are known but never suggested.

Frequencies: wordfreq (data CC BY-SA 4.0). Spelling: SCOWL, from Ubuntu's scowl package.
Usage: words.py <naughty-words en.json>"""
import glob, json, re, sys
import wordfreq

def scowl(kinds):
    out = set()
    for f in glob.glob('/usr/share/dict/scowl/*'):
        name = f.rsplit('/', 1)[1]
        m = re.match(r'(english|american|british|british_z|canadian|australian)-(%s)\.(\d+)$' % kinds, name)
        if m and int(m[3]) <= 70:
            out |= {w.strip() for w in open(f, encoding='latin-1')}
    return out

ok = re.compile(r"[a-z]+('[a-z]+)?$")
lower = {w for w in scowl('words|contractions') if ok.match(w)}
names = {w.lower(): w for w in scowl('upper|proper-names') if re.match(r"[A-Z][a-z']+$", w)}
short = {w.lower(): w for w in scowl('abbreviations') if re.match(r'[A-Z]{2,5}$', w)}
quiet = {w for w in json.load(open(sys.argv[1])) if ok.match(w)}
# Missing apostrophes and everyday misspellings: leaving them out lets autocorrect fix them.
wrong = set('''dont cant wont im ive id youre youve youll youd theyre theyve theyll theyd weve wouldnt couldnt shouldnt didnt doesnt isnt
wasnt werent hasnt havent hadnt arent aint thats whats wheres heres theres hows whos lets hes shes itll itd mustnt neednt oclock yall
recieve recieved beleive definately definitly seperate seperately occured untill wich teh adn alot goverment tommorow tommorrow tomorow
becuase beacuse accomodate acheive embarass enviroment existance freind freinds grammer happend immediatly independant neccessary necesary
noticable occassion occurence peice posession prefered probaly publically realy reccomend recomend refered remeber rember succesful sucessful
suprise suprised truely wierd writting thier theif accross basicly begining buisness calender comming completly concious curiousity dissapoint
finaly foward garantee gaurd hygeine intresting knowlege libary lisence maintenence millenium mispell occuring persistant pronounciation
religous resturant rythm shedule speach tatoo tendancy tounge vaccum wether whereever yatch cuz becasue thats couldve shouldve wouldve'''.split())
wrong -= {'id', 'lets', 'hell', 'shell', 'cuz'}
extra = {'ok': 50, 'lol': 46, 'selfie': 40, 'gonna': 52, 'wanna': 48, 'gotta': 47, 'app': 48, 'apps': 46, 'wifi': 42, 'emoji': 40, 'hmm': 38, 'haha': 44, "y'all": 42, 'chatgpt': 40, 'github': 38, 'instagram': 46, 'bruh': 36, 'ur': 45, 'pls': 40, 'thx': 38, 'btw': 42, 'idk': 42, 'tbh': 42, 'ngl': 36, 'omg': 42, 'nah': 42, 'ya': 44, 'yep': 42, 'brb': 32, 'lmao': 40}
two = set('am an as at be by do go he hi if in is it me my no of oh ok on or so to tv uk up us vs we ye yo ah eh hm uh um ha ex id pc dj ad pm la'.split())
# Everyday names whose lowercase form is also a rare word, and brands with their own capitals.
cased = {w.lower(): w for w in '''English French Indian China Japan Christian Android GitHub ChatGPT YouTube WhatsApp Instagram Facebook Google
Reddit LinkedIn Spotify iPhone iPad iOS PayPal PlayStation Xbox Wikipedia TikTok Netflix Nvidia Python Linux Bangla Bengali Hindi Dhaka Kolkata Delhi Mumbai'''.split()}
rows = {}
for w in wordfreq.top_n_list('en', 160000):
    if not ok.match(w) or len(w) > 24 or w in wrong: continue
    z = wordfreq.zipf_frequency(w, 'en')
    known = w in lower or w in names or w in short or (w.endswith("'s") and w[:-2] in lower | names.keys() and z >= 3)
    if len(w) == 1 and w not in 'aio': continue
    if not known and (z < 3.35 or len(w) < 3 or "'" in w): continue
    if not known and len(w) < 4 and z < 4: continue
    if z < 1.6 or len(w) == 2 and w not in two or len(w) == 3 and z < (3.2 if w in lower else 3.6): continue
    show = w
    if w == 'i' or w.startswith("i'"): show = 'I' + w[1:]
    elif w not in lower: show = names.get(w) or short.get(w) or w
    if w.endswith("'s") and w[:-2] not in lower and w[:-2] in names: show = names[w[:-2]] + "'s"
    show = cased.get(w, show)
    rows[w] = (round(z * 10), show, w in quiet or bool(re.match('fuck|shit|cunt|nigg|bitch|motherf', w)))
for w, z in extra.items(): rows[w] = (max(z, rows.get(w, (0,))[0]), cased.get(w, w), False)
with open('assets/words.txt', 'w') as f:
    for w in sorted(rows): f.write('%02d%s%s\n' % (rows[w][0], '-' if rows[w][2] else '', rows[w][1]))
print(len(rows), 'words;', sum(1 for r in rows.values() if r[2]), 'never suggested')
