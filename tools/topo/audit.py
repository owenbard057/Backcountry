"""Compares in-game range shapes with the real elevation data they come from.

usage: python3 audit.py auditDir outDir [label]
Reads RangeAudit .bin dumps; samples the real DEM on the same template grid; writes metrics.tsv
and side-by-side images.
"""
import sys, os, json, struct, math
import numpy as np
from scipy import ndimage
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.colors import LightSource
sys.path.insert(0, os.path.dirname(__file__))
import dem

H_M, V_M = 6.0, 5.0
specs = {s['id']: s for s in json.load(open(os.path.join(os.path.dirname(__file__), 'specs.json')))}
if os.environ.get('CROPS'):
    for c in json.load(open(os.environ['CROPS'])):
        specs[c['id']] = dict(specs[c['id']], lat=c['lat'], lon=c['lon'], axis=c['axis'])


def read(path):
    b = open(path, 'rb').read()
    magic, nu, nv = struct.unpack('>iii', b[:12])
    step, scale, cellm, peak = struct.unpack('>dddd', b[12:44])
    mirror, = struct.unpack('>i', b[44:48])
    cx, cz, cos, sin = struct.unpack('>dddd', b[48:80])
    tw, th = struct.unpack('>ii', b[80:88])
    margin, = struct.unpack('>d', b[88:96])
    n = nu * nv
    fin = np.frombuffer(b[96:96 + 4 * n], dtype='>f4').reshape(nv, nu).astype(np.float64)
    land = np.frombuffer(b[96 + 4 * n:96 + 8 * n], dtype='>f4').reshape(nv, nu).astype(np.float64)
    return dict(nu=nu, nv=nv, step=step, scale=scale, cellm=cellm, peak=peak, tw=tw, th=th, margin=margin, fin=fin, land=land)


def real_grid(s, d, z=12):
    hu, hv = (d['tw'] - 1) / 2, (d['th'] - 1) / 2
    u = -(hu + d['margin']) + np.arange(d['nu']) * d['step']
    v = -(hv + d['margin']) + np.arange(d['nv']) * d['step']
    U, V = np.meshgrid(u, v)
    along = U * d['cellm']; across = V * d['cellm']
    ux, uy = math.cos(math.radians(s['axis'])), math.sin(math.radians(s['axis']))
    east = along * ux - across * uy; north = along * uy + across * ux
    la = s['lat'] + north / 111320.0
    lo = s['lon'] + east / (111320.0 * math.cos(math.radians(s['lat'])))
    return dem.sample(la, lo, z), U, V, hu, hv


def metrics(h, inside, block_m):
    """h in metres on a grid of block_m metres. Returns dict of shape metrics over `inside`."""
    hi = h[inside]
    lo, top = np.percentile(hi, 4), hi.max()
    rel = top - lo
    sig = 900 / block_m  # ~900 m smoothing
    smooth = ndimage.gaussian_filter(h, sig)
    resid = (h - smooth)[inside]
    upper = inside & (h > lo + 0.5 * rel)
    gy, gx = np.gradient(h, block_m)
    slope = np.degrees(np.arctan(np.hypot(gx, gy)))
    lap = ndimage.gaussian_laplace(h, 300 / block_m)
    return dict(
        relief=rel,
        dissection=float(np.std(resid) / rel),
        upper_concave=float((lap[upper] > 0).mean()) if upper.any() else 0,
        upper_slope_med=float(np.median(slope[upper])) if upper.any() else 0,
        upper_steep45=float((slope[upper] > 45).mean()) if upper.any() else 0,
        high_share=float(upper.sum() / inside.sum()),
    )


def main():
    src, out = sys.argv[1], sys.argv[2]
    label = sys.argv[3] if len(sys.argv) > 3 else os.path.basename(src)
    os.makedirs(out, exist_ok=True)
    rows = []
    ids = sorted(f[:-4] for f in os.listdir(src) if f.endswith('.bin'))
    for id in ids:
        d = read(os.path.join(src, id + '.bin')); s = specs[id]
        real, U, V, hu, hv = real_grid(s, d)
        block_m = d['step'] * d['scale'] * H_M  # metres per sample, horizontal, in game
        inside = (np.abs(U) <= hu * .92) & (np.abs(V) <= hv * .92)
        # Game heights to metres at the real vertical scale; real sampled on the same grid (true metres).
        game = d['fin'] * V_M
        real_m = real
        # Real grid spacing in real metres is step*cellm; compare at real horizontal scale too.
        real_block_m = d['step'] * d['cellm']
        mg = metrics(game, inside, block_m * (d['cellm'] / (d['scale'] * H_M)))
        mr = metrics(real_m, inside, real_block_m)
        rows.append((id, mr, mg))
        # Picture.
        fig, axes = plt.subplots(1, 2, figsize=(14, 5.2), dpi=100)
        ls = LightSource(azdeg=315, altdeg=40)
        for ax, h, t in [(axes[0], real_m, 'Real elevation (same area, same scale)'), (axes[1], game, f'In game ({label})')]:
            rgb = ls.shade(np.flipud(h), cmap=plt.cm.gist_earth, vert_exag=1.2, dx=real_block_m, dy=real_block_m, blend_mode='soft')
            ax.imshow(rgb, extent=[U.min(), U.max(), V.min(), V.max()], origin='upper')
            ax.add_patch(plt.Rectangle((-hu, -hv), 2 * hu, 2 * hv, fill=False, ec='r', lw=1))
            ax.set_title(t, fontsize=9); ax.set_xticks([]); ax.set_yticks([])
        fig.suptitle(f"{s['name']}  dissection real {mr['dissection']:.3f} / game {mg['dissection']:.3f}   "
                     f"upper concave real {mr['upper_concave']:.2f} / game {mg['upper_concave']:.2f}   "
                     f"upper median slope real {mr['upper_slope_med']:.0f}° / game {mg['upper_slope_med']:.0f}°", fontsize=9)
        fig.tight_layout(); fig.savefig(os.path.join(out, id + '.png')); plt.close(fig)
        print(f"{id:18s} diss {mr['dissection']:.3f}/{mg['dissection']:.3f}  concave {mr['upper_concave']:.2f}/{mg['upper_concave']:.2f}"
              f"  slope {mr['upper_slope_med']:.0f}/{mg['upper_slope_med']:.0f}  steep45 {mr['upper_steep45']:.3f}/{mg['upper_steep45']:.3f}"
              f"  high {mr['high_share']:.2f}/{mg['high_share']:.2f}  relief {mr['relief']:.0f}/{mg['relief']:.0f}", flush=True)
    with open(os.path.join(out, 'metrics.tsv'), 'w') as f:
        keys = list(rows[0][1].keys())
        f.write('id\t' + '\t'.join('real_' + k for k in keys) + '\t' + '\t'.join('game_' + k for k in keys) + '\n')
        for id, mr, mg in rows:
            f.write(id + '\t' + '\t'.join(f'{mr[k]:.4f}' for k in keys) + '\t' + '\t'.join(f'{mg[k]:.4f}' for k in keys) + '\n')


if __name__ == '__main__':
    main()
