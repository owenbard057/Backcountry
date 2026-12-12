"""Topo maps of every real mountain range, showing which part of the real range each template takes.

usage: python3 topo_sheet.py outDir [cropFactorNew]
"""
import json, sys, os, math
import numpy as np
from concurrent.futures import ThreadPoolExecutor
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.colors import LightSource, LinearSegmentedColormap
from matplotlib.patches import Rectangle
sys.path.insert(0, os.path.dirname(__file__))
import dem

out = sys.argv[1]; os.makedirs(out, exist_ok=True)
new_crops = {c['id']: c for c in json.load(open(sys.argv[2]))} if len(sys.argv) > 2 else None
new_crop = None
specs = json.load(open(os.path.join(os.path.dirname(__file__), 'specs.json')))
VIEW = 1.45  # view = this many times the listed extent
CELL = 120.0

cmap = LinearSegmentedColormap.from_list('topo', [
    (0.0, '#4d7c3a'), (0.25, '#8fae5c'), (0.45, '#c9c08a'), (0.62, '#a88a64'),
    (0.78, '#8c8079'), (0.9, '#d8d4d0'), (1.0, '#ffffff')])


def panel(s):
    L = s['L'] * 1000 * VIEW; W = max(s['W'] * 1000 * VIEW, L * 0.62)
    z = 11
    e = dem.crop_grid(s['lat'], s['lon'], s['axis'], L, W, CELL, z)
    return s, e, L, W


def draw(ax, s, e, L, W):
    lo = np.percentile(e, 1); hi = e.max()
    ls = LightSource(azdeg=315, altdeg=40)
    norm = np.clip((e - lo) / (hi - lo), 0, 1)
    rgb = ls.shade(np.flipud(e), cmap=cmap, vert_exag=1.5, dx=CELL, dy=CELL, blend_mode='soft',
                   vmin=lo, vmax=hi)
    ext = [-L / 2000, L / 2000, -W / 2000, W / 2000]
    ax.imshow(rgb, extent=ext, origin='upper', interpolation='bilinear')
    step = 250 if hi - lo < 2500 else 500
    levels = np.arange(math.ceil(lo / step) * step, hi, step)
    xs = np.linspace(ext[0], ext[1], e.shape[1]); ys = np.linspace(ext[2], ext[3], e.shape[0])
    ax.contour(xs, ys, e, levels=levels, colors='k', linewidths=0.25, alpha=0.45)
    # Current template crop (terrain 19-22): w*cell by h*cell.
    cl, cw = s['w'] * s['cell'] / 1000, s['h'] * s['cell'] / 1000
    ax.add_patch(Rectangle((-cl / 2, -cw / 2), cl, cw, fill=False, ec='#d01818', lw=1.8))
    ax.add_patch(Rectangle((-s['L'] / 2, -s['W'] / 2), s['L'], s['W'], fill=False, ec='#1844d0', lw=1.0, ls='--'))
    if new_crops:
        c = new_crops[s['id']]
        # New crop corners in east/north metres, then into this panel's frame (spec axis).
        dn = (c['lat'] - s['lat']) * 111320.0; de = (c['lon'] - s['lon']) * 111320.0 * math.cos(math.radians(s['lat']))
        ux, uy = math.cos(math.radians(c['axis'])), math.sin(math.radians(c['axis']))
        sx, sy = math.cos(math.radians(s['axis'])), math.sin(math.radians(s['axis']))
        pts = []
        for a, b in [(-1, -1), (1, -1), (1, 1), (-1, 1), (-1, -1)]:
            al, ac = a * c['length'] / 2, b * c['width'] / 2
            e_ = de + al * ux - ac * uy; n_ = dn + al * uy + ac * ux
            pts.append(((e_ * sx + n_ * sy) / 1000, (-e_ * sy + n_ * sx) / 1000))
        ax.plot([p[0] for p in pts], [p[1] for p in pts], color='#f08c00', lw=2.0)
        ax.text(pts[2][0], pts[2][1], f" new: {c['length']/1000:.0f}x{c['width']/1000:.0f} km = {c['length']/6:,.0f}x{c['width']/6:,.0f} blocks",
                fontsize=6.5, color='#a05000', va='bottom', ha='right', bbox=dict(fc='white', ec='none', alpha=.7, pad=1))
    j, i = np.unravel_index(np.argmax(e), e.shape)
    ax.plot(xs[i], ys[j], marker='^', color='k', ms=6)
    blocks = (cl * 1000 / 6, cw * 1000 / 6)
    ax.set_title(f"{s['name']}\nin game now: {cl:.0f} x {cw:.0f} km real = {blocks[0]:,.0f} x {blocks[1]:,.0f} blocks, "
                 f"relief {s['relief']:.0f} m = {s['relief'] / 5:.0f} blocks", fontsize=7.5)
    ax.set_xlim(ext[0], ext[1]); ax.set_ylim(ext[2], ext[3])
    ax.tick_params(labelsize=6)
    ax.set_xlabel('km along range axis', fontsize=6)


with ThreadPoolExecutor(8) as pool:
    panels = list(pool.map(panel, specs))

per = 6
for sheet in range(0, len(panels), per):
    fig, axes = plt.subplots(3, 2, figsize=(13, 15.5), dpi=110)
    for ax, p in zip(axes.ravel(), panels[sheet:sheet + per]):
        draw(ax, *p)
    for ax in axes.ravel()[len(panels[sheet:sheet + per]):]:
        ax.axis('off')
    legend = ('Red box: the part of the real range used in game now (terrain 19 to 22).  '
              'Blue dashed: the full area listed for the range.')
    if new_crops:
        legend += '  Orange: the new crop (terrain 23).'
    fig.suptitle(f'Backcountry Wilds real mountain ranges, sheet {sheet // per + 1} of {math.ceil(len(panels) / per)}\n' + legend,
                 fontsize=9)
    fig.tight_layout(rect=(0, 0, 1, 0.965))
    fig.savefig(os.path.join(out, f'ranges-sheet-{sheet // per + 1}.png'))
    plt.close(fig)
    print('sheet', sheet // per + 1)
