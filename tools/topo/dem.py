"""Real elevation sampling from AWS Terrain Tiles (terrarium), cached on disk.

Matches TopoTemplateBuilder's crop geometry: a crop is centred on (lat, lon), its long axis at
axisDeg (counter-clockwise from east), `along` metres along it and `across` metres across.
"""
import math, os, io, urllib.request, threading
import numpy as np
from PIL import Image

CACHE = os.path.expanduser('~/dem-cache')
os.makedirs(CACHE, exist_ok=True)
_tiles = {}
_lock = threading.Lock()


def tile(z, x, y):
    key = (z, x, y)
    with _lock:
        if key in _tiles:
            return _tiles[key]
    path = os.path.join(CACHE, f'{z}_{x}_{y}.npy')
    if os.path.exists(path):
        arr = np.load(path)
    else:
        url = f'https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png'
        for attempt in range(4):
            try:
                data = urllib.request.urlopen(url, timeout=60).read()
                break
            except Exception:
                if attempt == 3:
                    raise
        im = np.asarray(Image.open(io.BytesIO(data)).convert('RGB')).astype(np.float64)
        arr = (im[:, :, 0] * 256 + im[:, :, 1] + im[:, :, 2] / 256 - 32768).astype(np.float32)
        np.save(path, arr)
    with _lock:
        _tiles[key] = arr
    return arr


def sample(lat, lon, z):
    """Bilinear elevation at arrays of lat/lon (degrees)."""
    lat = np.asarray(lat, dtype=np.float64); lon = np.asarray(lon, dtype=np.float64)
    n = 2 ** z
    px = (lon + 180) / 360 * n * 256 - 0.5
    lr = np.radians(lat)
    py = (1 - np.log(np.tan(lr) + 1 / np.cos(lr)) / math.pi) / 2 * n * 256 - 0.5
    x0 = np.floor(px).astype(np.int64); y0 = np.floor(py).astype(np.int64)
    fx = px - x0; fy = py - y0
    out = np.zeros(px.shape)
    def at(xx, yy):
        tx = xx // 256; ty = yy // 256
        res = np.empty(xx.shape, dtype=np.float64)
        keys = set(zip(tx.ravel().tolist(), ty.ravel().tolist()))
        for (a, b) in keys:
            m = (tx == a) & (ty == b)
            t = tile(z, a % n, b)
            res[m] = t[yy[m] - b * 256, xx[m] - a * 256]
        return res
    out = (at(x0, y0) * (1 - fx) * (1 - fy) + at(x0 + 1, y0) * fx * (1 - fy)
           + at(x0, y0 + 1) * (1 - fx) * fy + at(x0 + 1, y0 + 1) * fx * fy)
    return out


def crop_grid(lat, lon, axis_deg, along_m, across_m, cell_m, z=12):
    """Elevation grid [across, along] over a rotated crop centred on lat/lon (j = across, i = along)."""
    w = int(round(along_m / cell_m)); h = int(round(across_m / cell_m))
    ux, uy = math.cos(math.radians(axis_deg)), math.sin(math.radians(axis_deg))
    i = (np.arange(w) + 0.5 - w / 2) * cell_m
    j = (np.arange(h) + 0.5 - h / 2) * cell_m
    A, C = np.meshgrid(i, j)
    east = A * ux - C * uy; north = A * uy + C * ux
    la = lat + north / 111320.0
    lo = lon + east / (111320.0 * math.cos(math.radians(lat)))
    return sample(la, lo, z)
