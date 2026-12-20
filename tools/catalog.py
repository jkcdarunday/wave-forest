"""Build the offline HTTPS index from a Radio Browser search response."""
import json, re, sys, urllib.request, urllib.parse, pathlib
url = 'https://de1.api.radio-browser.info/json/stations/search?has_geo_info=true&hidebroken=true&order=clickcount&reverse=true&limit=12000'
data = json.load(open(sys.argv[1]) if len(sys.argv)>1 else urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'WaveForest/0.1'})))
rows, seen = [], set()
for item in data:
    stream = item['url_resolved']
    name = ' '.join(item['name'].split())
    code = item['countrycode']
    lat, lon = item['geo_lat'], item['geo_long']
    if not name or not code or not stream.startswith('https://') or stream in seen: continue
    parsed = urllib.parse.urlsplit(stream)
    if parsed.username or any(re.search('token|auth|secret|password|expires|signature|key', key, re.I)
                              for key in urllib.parse.parse_qs(parsed.query)): continue
    if not item['lastcheckok'] or item['codec'] not in ('MP3','AAC','AAC+','OGG','FLAC'): continue
    if lat is None or lon is None or abs(lat)>90 or abs(lon)>180 or (lat==lon==0): continue
    if urllib.parse.urlsplit(stream).path.lower().endswith(('.pls','.m3u','.asx')) and not item['hls']: continue
    seen.add(stream)
    rows.append([item['stationuuid'],name,code,item['state'].strip(),round(lat,5),round(lon,5),stream,item['hls'],item['tags'][:80]])
rows.insert(0,['paradise','Radio Paradise • Main Mix','US','California',39.76,-121.62,'https://stream.radioparadise.com/mp3-128',0,'eclectic,rock'])
print(len(rows),len(set(r[2] for r in rows)))
pathlib.Path('app/src/main/assets/stations.tsv').write_text(''.join('\t'.join(' '.join(str(x).split()) for x in r)+'\n' for r in rows))
