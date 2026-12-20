"""Build the HTTPS directory from a public Radio Garden snapshot or a local checkout."""
import json
import re
import sys
from pathlib import Path
from urllib.parse import urlsplit
from urllib.request import urlopen

assets = Path(__file__).resolve().parents[1] / 'app/src/main/assets'
base = 'https://raw.githubusercontent.com/PierrunoYT/openradio.world/main/'


def read(name):
    if len(sys.argv) > 1:
        return (Path(sys.argv[1]) / name).read_bytes()
    path = name if name == 'LICENSE' else 'public/data/' + name
    with urlopen(base + path, timeout=60) as response:
        return response.read()


def clean(value):
    return ' '.join(value.split())


places = {p['id']: p for p in json.loads(read('places.json'))}
rows = {}
for station in json.loads(read('stations.json')):
    sid = station['id']
    url = station['streamUrl'].strip()
    parsed = urlsplit(url)
    if parsed.scheme != 'https' or not parsed.hostname:
        continue
    assert re.fullmatch(r'[a-zA-Z0-9_-]+', sid) and sid not in rows
    p = places[station['placeId']]
    lon, lat = p['geo']
    assert -90 <= lat <= 90 and -180 <= lon <= 180
    hls = parsed.path.lower().endswith('.m3u8')
    if parsed.username or re.search('token|auth|secret|password|expires|signature|key=', url, re.I):
        url = f'https://radio.garden/api/ara/content/listen/{sid}/channel.mp3'
    rows[sid] = '\t'.join(['rg-' + sid, clean(station['name']), clean(p['country']),
                           clean(p['title']), str(lat), str(lon), 'https:' + clean(url[6:]),
                           str(int(hls)), 'radio garden'])

license_text = read('LICENSE')
assert rows and b'MIT License' in license_text
(assets / 'garden-LICENSE.txt').write_bytes(license_text)
(assets / 'garden.tsv').write_text('\n'.join(rows.values()) + '\n', encoding='utf-8')
print(len(rows), 'HTTPS listings')
