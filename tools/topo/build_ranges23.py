"""Terrain 23 real-range templates (ranges23/): bigger crops fitted to each range's high ground,
real linear heights at about 75 m cells, no blur, no relief damping and no rim fade (the game eases the rim
into a blurred skirt of the range's own surroundings).

usage: python3 build_ranges23.py outDir previewDir
Same .bct format and index columns as TopoTemplateBuilder. Order follows ranges19/index.txt,
so the template rotation keeps the same index for every range.
"""
import sys, os, json, math, gzip, struct
import numpy as np
from scipy import ndimage
from concurrent.futures import ThreadPoolExecutor
sys.path.insert(0, os.path.dirname(__file__))
import dem

MAX_LENGTH_KM = 42.0      # 7,000 blocks at 1/6
MAX_WIDTH_KM = 26.0
MARGIN_KM = 3.0           # low ground kept around the high ground
TARGET_CELLS = 560        # cells along the long axis, at most
MIN_CELL_M = 72.0
RIM_START = 1.0  # no fade baked in: the game blends the rim into a blurred skirt (terrain 23)
KEY_MARGIN_KM = 6.0      # room kept around the outermost key summit
GROW = 1.35              # at least this much bigger than the terrain 19 crop           # rim fade starts at this share of the half-size (superellipse)
ZOOM = 12

specs = json.load(open(os.path.join(os.path.dirname(__file__), 'specs.json')))


def despike(e, cell):
    """Removes single-cell DEM spikes and pits (voids filled badly) without touching real relief."""
    med = ndimage.median_filter(e, size=5)
    bad = np.abs(e - med) > max(250.0, 6 * cell)
    out = e.copy(); out[bad] = med[bad]
    return out, int(bad.sum())


def frame_coords(s, along, across, axis):
    ux, uy = math.cos(math.radians(axis)), math.sin(math.radians(axis))
    east = along * ux - across * uy; north = along * uy + across * ux
    return east, north


def fit(s):
    """Centre (east, north offsets in m), axis (deg), length and width (m) of the new crop: the
    listed axis, centred on the range's key summits with room around them, at least a third
    bigger than the terrain 19 crop and at most MAX_LENGTH_KM by MAX_WIDTH_KM."""
    from keypeaks import KEY
    axis = s['axis']
    ux, uy = math.cos(math.radians(axis)), math.sin(math.radians(axis))
    pts = []
    # The highest point of the listed area always counts as a key summit.
    cell = 150.0
    e = dem.crop_grid(s['lat'], s['lon'], axis, s['L'] * 1000, s['W'] * 1000, cell, 11)
    e, _ = despike(e, cell)
    j, i = np.unravel_index(np.argmax(e), e.shape)
    pts.append(((i + .5 - e.shape[1] / 2) * cell, (j + .5 - e.shape[0] / 2) * cell))
    for lat, lon in KEY[s['id']]:
        n = (lat - s['lat']) * 111320.0; e = (lon - s['lon']) * 111320.0 * math.cos(math.radians(s['lat']))
        pts.append((e * ux + n * uy, -e * uy + n * ux))
    a = [p[0] for p in pts]; c = [p[1] for p in pts]
    ca, cc = (min(a) + max(a)) / 2, (min(c) + max(c)) / 2
    if len(pts) <= 2 and max(a) - min(a) < 4000 and max(c) - min(c) < 4000:
        ca, cc = ca / 2, cc / 2  # one summit: keep the listed centre in view too
    max_l = (50.0 if s['id'] == 'wrangell_st_elias' else MAX_LENGTH_KM) * 1000
    length = min(max(max(a) - min(a) + 2 * KEY_MARGIN_KM * 1000, s['w'] * s['cell'] * GROW), max_l)
    width = min(max(max(c) - min(c) + 2 * KEY_MARGIN_KM * 1000, s['h'] * s['cell'] * GROW), MAX_WIDTH_KM * 1000, length * .75)
    east = ca * ux - cc * uy; north = ca * uy + cc * ux
    return east, north, axis, length, width


def build(s):
    east, north, axis, length, width = fit(s)
    lat = s['lat'] + north / 111320.0
    lon = s['lon'] + east / (111320.0 * math.cos(math.radians(s['lat'])))
    cell = max(MIN_CELL_M, length / TARGET_CELLS)
    w = int(round(length / cell)); h = int(round(width / cell))
    # 3x3 supersampling: the cell average, so nothing aliases.
    sub = dem.crop_grid(lat, lon, axis, w * cell, h * cell, cell / 3, ZOOM)
    sub = sub[:h * 3, :w * 3]
    e = sub.reshape(h, 3, w, 3).mean(axis=(1, 3))
    e, spikes = despike(e, cell)
    flat = np.sort(e.ravel())
    base, top = flat[int(len(flat) * .04)], flat[-1]
    r = np.clip((e - base) / (top - base), 0, 1)
    jj, ii = np.mgrid[0:h, 0:w]
    nu = np.abs(ii - (w - 1) / 2) / ((w - 1) / 2); nv = np.abs(jj - (h - 1) / 2) / ((h - 1) / 2)
    d = (nu ** 4 + nv ** 4) ** .25
    if RIM_START < 1:
        t = np.clip((d - RIM_START) / (1 - RIM_START), 0, 1)
        r = r * (1 - t * t * (3 - 2 * t))
    r = r / r.max()
    return dict(id=s['id'], name=s['name'], w=w, h=h, cell=cell, relief=float(top - base), base=float(base), axis=axis,
                lat=lat, lon=lon, length=w * cell, width=h * cell, r=r.astype(np.float32), spikes=spikes)


def write(path, t):
    with gzip.open(path, 'wb', compresslevel=9) as f:
        # Version 2: heights in quarter metres above the template base, each row stored as signed
        # differences from the previous sample. Compresses several times better than raw heights.
        f.write(struct.pack('>ihHHff', 0x42435452, 2, t['w'], t['h'], t['cell'], t['relief']))
        q = np.round(np.clip(t['r'], 0, 1) * t['relief'] * 4).astype(np.int64)
        d = np.diff(q, axis=1, prepend=0)
        assert np.abs(d).max() < 32768
        f.write(d.astype('>i2').tobytes())


def main():
    out, preview = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True); os.makedirs(preview, exist_ok=True)
    with ThreadPoolExecutor(6) as pool:
        built = list(pool.map(build, specs))
    index = ['# id width height cellMeters reliefMeters baseMeters axisDeg name']
    meta = []
    for t in built:
        write(os.path.join(out, t['id'] + '.bct'), t)
        index.append(f"{t['id']} {t['w']} {t['h']} {t['cell']:.1f} {t['relief']:.0f} {t['base']:.0f} {t['axis']:.1f} {t['name']}")
        meta.append({k: v for k, v in t.items() if k != 'r'})
        print(f"TEMPLATE {t['id']:18s} {t['w']}x{t['h']} cell={t['cell']:.0f}m {t['length']/1000:.1f}x{t['width']/1000:.1f}km "
              f"= {t['length']/6:.0f}x{t['width']/6:.0f} blocks relief={t['relief']:.0f}m spikes={t['spikes']}", flush=True)
    open(os.path.join(out, 'index.txt'), 'w').write('\n'.join(index) + '\n')
    json.dump(meta, open(os.path.join(preview, 'crops.json'), 'w'), indent=1)


if __name__ == '__main__':
    main()
