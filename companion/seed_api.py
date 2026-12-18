"""Keyless MineSeedFinder bridge. Sends only seed/search parameters over HTTPS.

Java 1.21.11 uses the API's documented 1.21.9 generation profile. Results are
predictions. No server process or Minecraft world generation runs here.
"""
import collections, http.server, json, math, struct, threading, time
import urllib.parse, urllib.request, urllib.error, zlib

BASE='https://api.mineseedfinder.com'
VERSION='1.21.9'
TYPES={'desert pyramid':1,'desert temple':1,'jungle temple':2,'jungle pyramid':2,
       'swamp hut':3,'witch hut':3,'igloo':4,'village':5,'ocean ruin':6,'ocean ruins':6,
       'shipwreck':7,'ocean monument':8,'monument':8,'woodland mansion':9,'mansion':9,
       'pillager outpost':10,'outpost':10,'ruined portal':11,'nether ruined portal':12,
       'ancient city':13,'buried treasure':14,'mineshaft':15,'trail ruins':23,
       'trial chamber':24,'trial chambers':24}
BIOME_IDS=[0,1,2,3,4,5,6,7,10,11,12,14,16,21,23,24,25,26,27,29,30,32,34,35,36,37,
           38,44,45,46,47,48,49,50,129,131,132,140,155,160,163,165,168,174,175,
           177,178,179,180,181,182,183,184,185,186,187]
CHARS='ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123'
BIOME_CODES=dict(zip(CHARS,BIOME_IDS))
BIOMES=dict(zip(['ocean','plains','desert','windswept_hills','forest','taiga','swamp','river',
    'frozen_ocean','frozen_river','snowy_plains','mushroom_fields','beach','jungle','sparse_jungle',
    'deep_ocean','stony_shore','snowy_beach','birch_forest','dark_forest','snowy_taiga',
    'old_growth_pine_taiga','windswept_forest','savanna','savanna_plateau','badlands','wooded_badlands',
    'warm_ocean','lukewarm_ocean','cold_ocean','deep_warm_ocean','deep_lukewarm_ocean','deep_cold_ocean',
    'deep_frozen_ocean','sunflower_plains','windswept_gravelly_hills','flower_forest','ice_spikes',
    'old_growth_birch_forest','old_growth_spruce_taiga','windswept_savanna','eroded_badlands',
    'bamboo_jungle','dripstone_caves','lush_caves','meadow','grove','snowy_slopes','jagged_peaks',
    'frozen_peaks','stony_peaks','deep_dark','mangrove_swamp','cherry_grove','pale_garden','dappled_forest'],CHARS))
_LOCK=threading.Lock()
_LAST=0.0
_CACHE=collections.OrderedDict()

def name(value):return str(value).strip().lower().removeprefix('minecraft:').replace('_',' ')

def number(value,low,high):
    value=int(value)
    if not low<=value<=high:raise ValueError('Search parameter out of range')
    return value

def request(path,params):
    global _LAST
    key=(path,tuple(sorted((str(k),str(v)) for k,v in params.items())))
    with _LOCK:
        cached=_CACHE.get(key)
        if cached and time.monotonic()-cached[0]<600:return cached[1]
        time.sleep(max(0,1.1-(time.monotonic()-_LAST)))
        _LAST=time.monotonic()
        url=BASE+path+'?'+urllib.parse.urlencode(params)
        req=urllib.request.Request(url,headers={'User-Agent':'Ultron-Minecraft-Assistant/1.0','Accept':'application/json'})
        try:
            with urllib.request.urlopen(req,timeout=12) as response:
                data=response.read(1_000_001)
            if len(data)>1_000_000:raise ValueError('Seed API response is too large')
            result=json.loads(data)
        except urllib.error.HTTPError as exc:
            code=exc.code;exc.close()
            raise RuntimeError('Seed API rate limit reached; retry shortly.' if code==429 else 'Seed API unavailable (HTTP '+str(code)+').') from None
        except (urllib.error.URLError,TimeoutError) as exc:raise RuntimeError('Seed API connection failed; check your internet connection.') from exc
        _CACHE[key]=(time.monotonic(),result)
        while len(_CACHE)>32:_CACHE.popitem(last=False)
        return result

def structures(params):
    seed=number(params.get('seed',0),-(1<<63),(1<<63)-1)
    x=number(float(params.get('x',0)),-29999900,29999900);z=number(float(params.get('z',0)),-29999900,29999900)
    types=[number(v,1,24) for v in str(params.get('types','5')).split(',')]
    if any(v not in set(TYPES.values()) for v in types):raise ValueError('That structure is not exposed by the seed API.')
    result=request('/GetStructures/java',{'seed':str(seed),'x':x,'z':z,'radius':number(params.get('radius',500),1,500),
        'max':number(params.get('max',20),1,100),'types':','.join(map(str,types)),'version':VERSION})
    if not isinstance(result,dict) or not isinstance(result.get('results'),list):raise ValueError('Invalid structure API response')
    for point in result['results']:
        number(point['x'],-30000000,30000000);number(point['z'],-30000000,30000000)
    return result

def biome_grid(params):
    seed=number(params.get('seed',0),-(1<<63),(1<<63)-1)
    size=number(params.get('size',100),1,200);scale=number(params.get('scale',16),4,16)
    if scale not in (4,8,16):raise ValueError('Unsupported biome scale')
    result=request('/GetBiomes',{'seed':str(seed),'x':number(params.get('x',0),-29999900,29999900),
        'z':number(params.get('z',0),-29999900,29999900),'size':size,'scale':scale,'outputformat':'json','version':VERSION})
    if not isinstance(result,list) or len(result)!=size or any(not isinstance(row,str) or len(row)!=size for row in result):raise ValueError('Invalid biome API response')
    if any(c not in BIOME_CODES for row in result for c in row):raise ValueError('Unknown biome code in API response')
    return result

def indexed_png(rows):
    """Preserve numeric biome IDs for the existing Java indexed-PNG reader."""
    def chunk(kind,data):return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)
    size=len(rows)
    raw=b''.join(b'\0'+bytes(BIOME_CODES[c] for c in row) for row in rows)
    palette=bytes(v for i in range(256) for v in (i,(i*73)%256,(i*151)%256))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',size,size,8,3,0,0,0))+chunk(b'PLTE',palette)+chunk(b'IDAT',zlib.compress(raw))+chunk(b'IEND',b'')

def locate(spec):
    kind=spec.get('kind');target=name(spec.get('name',''));dim=spec.get('dimension')
    seed=number(spec['seed'],-(1<<63),(1<<63)-1);x=number(spec['x'],-29999900,29999900);z=number(spec['z'],-29999900,29999900)
    if kind=='structure':
        type_id=TYPES.get(target)
        if type_id is None:return 'The seed API does not expose '+target+'. No Minecraft server was started.'
        if (type_id==12 and dim!='minecraft:the_nether') or (type_id!=12 and dim!='minecraft:overworld'):return 'This seed API cannot locate that structure in the current dimension.'
        points=structures({'seed':seed,'x':x,'z':z,'types':type_id})['results']
        if not points:return 'No predicted '+target+' in the 8,000-block API search radius.'
        p=min(points,key=lambda p:(p['x']-x)**2+(p['z']-z)**2)
        return f"Seed API predicts {target} at {p['x']}, {p['z']}. Not verified on the SMP."
    if kind=='biome':
        code=BIOMES.get(target.replace(' ','_'))
        if code is None:return 'That biome is not supported by the seed API.'
        if dim!='minecraft:overworld' or target in ('deep dark','lush caves','dripstone caves'):return 'This API adapter supports sampled Overworld surface biomes; cave and other-dimension searches are unavailable.'
        best=None
        for ring in range(3):
            for dx in range(-ring,ring+1):
                for dz in range(-ring,ring+1):
                    if max(abs(dx),abs(dz))!=ring:continue
                    tx=x+dx*1600;tz=z+dz*1600
                    rows=biome_grid({'seed':seed,'x':tx,'z':tz,'size':100,'scale':16})
                    for j,row in enumerate(rows):
                        for i,c in enumerate(row):
                            if c!=code:continue
                            bx=tx+(i-50)*16;bz=tz+(j-50)*16;d=(bx-x)**2+(bz-z)**2
                            if best is None or d<best[0]:best=(d,bx,bz)
            if best and best[0]<(ring*1600+784)**2:break
        if not best:return 'No '+target+' found on the bounded API surface grid.'
        return f'Seed API predicts {target} near {best[1]}, {best[2]} ({round(math.sqrt(best[0]))} blocks). Sampled surface estimate; not verified.'
    raise ValueError('The seed API only supports structure and biome searches')

class Bridge(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        try:
            parsed=urllib.parse.urlsplit(self.path)
            if len(self.path)>2048:raise ValueError('Request too long')
            params={k:v[-1] for k,v in urllib.parse.parse_qs(parsed.query).items()}
            if parsed.path=='/status':data=b'{"status":"ok","provider":"MineSeedFinder HTTPS API","version":"1.21.11 via 1.21.9 profile"}';mime='application/json'
            elif parsed.path=='/GetStructures/java':data=json.dumps(structures(params)).encode();mime='application/json'
            elif parsed.path=='/GetBiomes':data=indexed_png(biome_grid(params));mime='image/png'
            else:self.send_error(404);return
            self.send_response(200);self.send_header('Content-Type',mime);self.send_header('Content-Length',str(len(data)));self.end_headers();self.wfile.write(data)
        except Exception as exc:
            data=json.dumps({'error':str(exc)[:180]}).encode();self.send_response(503);self.send_header('Content-Length',str(len(data)));self.end_headers();self.wfile.write(data)
    def log_message(self,*args):pass

def start_bridge():
    try:server=http.server.ThreadingHTTPServer(('127.0.0.1',7890),Bridge)
    except OSError as exc:raise RuntimeError('Port 7890 is occupied; stop the conflicting seed service.') from exc
    threading.Thread(target=server.serve_forever,daemon=True).start()
    return server
