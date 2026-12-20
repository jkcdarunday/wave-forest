"""Build the offline Natural Earth atlas. Run from the project root with Python 3 and ImageMagick."""
import collections, json, math, pathlib, struct, subprocess, sys, urllib.request, zipfile
cache = pathlib.Path(sys.argv[1] if len(sys.argv)>1 else '/tmp/wf-map')
cache.mkdir(exist_ok=True)
assets = pathlib.Path('app/src/main/assets')

def fetch(file,url):
    path=cache/file
    if not path.exists(): urllib.request.urlretrieve(url,path)
    return path

def features(layer):
    path=fetch(layer+'.json',f'https://raw.githubusercontent.com/nvkelso/natural-earth-vector/master/geojson/ne_{layer}.geojson')
    return json.loads(path.read_text())['features']

def clip(poly,axis,edge,sign):
    result=[]
    for a,b in zip(poly[-1:]+poly,poly):
        d,e=sign*(a[axis]-edge), sign*(b[axis]-edge)
        if d*e<0:
            result.append([x+(y-x)*d/(d-e) for x,y in zip(a,b)])
        if e>=0: result.append(b)
    return result

# Split large polygons recursively for frustum culling and stable horizon clipping.
def split(ring,cells):
    if len(ring)<3:return
    for axis in (0,1):
        values=[p[axis] for p in ring]
        lo,hi=min(values),max(values)
        edge=math.floor((lo+hi)/20+.5)*10
        if not lo<edge<hi: edge=(math.floor(lo/10)+1)*10
        if lo+1e-7<edge<hi-1e-7:
            split(clip(ring,axis,edge,1),cells)
            split(clip(ring,axis,edge,-1),cells)
            return
    center=tuple(math.floor(sum(p[a] for p in ring)/len(ring)/10)*10+5 for a in (0,1))
    cells[center].append(ring)

def polygons(layer):
    cells=collections.defaultdict(list)
    for f in features(layer):
        g=f['geometry']
        for poly in (g['coordinates'] if g['type']=='MultiPolygon' else [g['coordinates']]):
            for ring in poly:split(ring,cells)
    return cells

def point(lon,lat):
    lon,lat=map(math.radians,(lon,lat))
    return struct.pack('>hhh',*(round(v*32767) for v in (math.cos(lat)*math.cos(lon),math.cos(lat)*math.sin(lon),math.sin(lat))))

def write_layer(out,cells):
    out.write(struct.pack('>i',len(cells)))
    for center,rings in cells.items():
        out.write(point(*center)+struct.pack('>i',len(rings)))
        for ring in rings:
            out.write(struct.pack('>i',len(ring)))
            out.write(b''.join(point(*p) for p in ring))

with (assets/'atlas.bin').open('wb') as out:
    for layer in ['50m_land','10m_land','50m_lakes']:
        write_layer(out,polygons(layer))
    lines=[]
    for f in features('50m_admin_0_boundary_lines_land'):
        g=f['geometry']
        lines.extend(g['coordinates'] if g['type']=='MultiLineString' else [g['coordinates']])
    write_layer(out,{(0,0):lines})
    labels=[]
    for f in features('50m_admin_0_countries'):
        p=f['properties']
        labels.append((p['MIN_LABEL'], -p['POP_EST'],p['LABEL_X'],p['LABEL_Y'],p['NAME'].upper(),True))
    for f in features('10m_populated_places_simple'):
        p=f['properties']
        labels.append((max(3.5,p['min_zoom']+2),-p['pop_max'],*f['geometry']['coordinates'],p['name'],False))
    out.write(struct.pack('>i',len(labels)))
    for level,_,x,y,name,country in sorted(labels):
        raw=name.encode()
        out.write(point(x,y)+struct.pack('>f?H',level,country,len(raw))+raw)

with zipfile.ZipFile(fetch('relief.zip','https://naturalearth.s3.amazonaws.com/50m_raster/SR_50M.zip')) as archive:
    archive.extract('SR_50M.tif',cache)
subprocess.run(['magick',str(cache/'SR_50M.tif'),'-resize','3600x1800','-quality','90',str(assets/'relief.jpg')],check=True)
