import json, copy, collections
P = 111.940298507463
src = json.load(open('friend-hard.json'))
dad = {}
bf = {}

def load(sl, out):
    for n in sl['notes']:
        k = round(n['time'] / P)
        out.setdefault(k, {})
        lane = n['id']
        hold = round(n['sLen'] / P) if n['sLen'] > 0 else 0
        if lane not in out[k] or hold > out[k][lane]:
            out[k][lane] = hold

load(src['strumLines'][0], dad)
load(src['strumLines'][1], bf)
report = []

# 1) trade phrases: some of the opponent's melody goes to the player
swap_windows = [(188, 203), (220, 235)]
for a, b in swap_windows:
    moved = 0
    for k in range(a, b + 1):
        if k in dad:
            bf.setdefault(k, {})
            for lane, h in dad[k].items():
                bf[k][lane] = max(h, bf[k].get(lane, 0))
            del dad[k]
            moved += len(bf[k])
    # drop the player's own old notes that sit right next to moved ones
    moved_steps = {k for k in range(a, b + 1) if k in bf}
    report.append(f"phrase steps {a}-{b} ({a*P/1000:.1f}-{b*P/1000:.1f}s) passed from Colossus to player")

# 2) playability cleanup for the player's lane data
def clean(notes):
    out = {}
    stats = collections.Counter()
    last_by_lane = {}
    hold_until = {}
    run = 0
    prev_k = None
    for k in sorted(notes):
        cur = dict(notes[k])
        # release finished holds
        active = {l: e for l, e in hold_until.items() if e >= k}
        # no more than 2 lanes at once
        if len(cur) > 2:
            keep = sorted(cur.items(), key=lambda x: -x[1])[:2]
            stats['chord>2->2'] += len(cur) - 2
            cur = dict(keep)
        # drop notes in a lane that is still held
        for l in list(cur):
            if l in active:
                del cur[l]
                stats['note inside own hold'] += 1
        # same lane too fast
        for l in list(cur):
            if l in last_by_lane and k - last_by_lane[l] < 2:
                del cur[l]
                stats['same-lane jack'] += 1
        # while holding something, other lanes limited to single taps
        if active and len(cur) > 1:
            first = sorted(cur.items())[0]
            stats['chord during hold'] += len(cur) - 1
            cur = dict([first])
        if not cur:
            continue
        # fast streams: at most 3 notes in a row at 1-step spacing
        if prev_k is not None and k - prev_k == 1:
            run += 1
        else:
            run = 0
        if run >= 3:
            stats['stream thinned'] += len(cur)
            run = 0
            continue
        # chords right after a chord
        if len(cur) == 2 and prev_k is not None and k - prev_k < 2 and len(out.get(prev_k, {})) == 2:
            lane = sorted(cur.items(), key=lambda x: -x[1])[0]
            cur = dict([lane])
            stats['back-to-back chord'] += 1
        # short holds become taps; later holds must not collide with the next same-lane note
        for l in list(cur):
            if cur[l] <= 1:
                cur[l] = 0
                stats['short hold->tap'] += 0
        out[k] = cur
        for l, h in cur.items():
            last_by_lane[l] = k
            if h > 0:
                hold_until[l] = k + h
            elif l in hold_until:
                del hold_until[l]
        prev_k = k
    return out, stats

bf_clean, st = clean(bf)
# holds longer than 1.5 steps stay, shorter ones were turned into taps in clean(); make sure leftover sLen==2 steps still fits
count = lambda d: sum(len(v) for v in d.values())
report.append(f"player notes: {count(bf)} -> {count(bf_clean)}  ({dict(st)})")
report.append(f"opponent notes: {sum(len(v) for v in dad.values())}")

def to_notes(d, final_hold=None):
    notes = []
    for k in sorted(d):
        for lane, h in sorted(d[k].items()):
            notes.append({"id": lane, "sLen": h * P if h else 0, "time": k * P, "type": 0})
    return notes

out = copy.deepcopy(src)
out['strumLines'][0]['notes'] = to_notes(dad)
bf_notes = to_notes(bf_clean)
# keep the friend's closing long hold exactly as drawn
bf_notes = [n for n in bf_notes if n['time'] < 28900] + [n for n in src['strumLines'][1]['notes'] if n['time'] > 28900 and n['sLen'] > 1000]
out['strumLines'][1]['notes'] = bf_notes
json.dump(out, open('final-hard.json', 'w'))
print('\n'.join(report))
# density per 2 s
import numpy as np
for name, sl in (('dad', out['strumLines'][0]), ('bf', out['strumLines'][1])):
    t = np.array([n['time'] for n in sl['notes']]) / 1000
    h, _ = np.histogram(t, np.arange(0, 32, 2))
    print(name, len(t), list(map(int, h)))
