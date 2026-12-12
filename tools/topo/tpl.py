import gzip, struct, numpy as np
ROOT='/home/user/w/src/main/resources/backcountry_wilds_topography/'
def load(id, set='ranges19'):
    b=gzip.open(f'{ROOT}{set}/{id}.bct').read()
    magic,ver,w,h,cell,relief=struct.unpack('>ihHHff',b[:18])
    g=np.frombuffer(b[18:18+2*w*h],dtype='>u2').astype(np.float32).reshape(h,w)/65535
    return g,cell,relief
