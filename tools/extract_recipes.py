"""Regenerate the bundled recipe index from the official Java 1.21.11 client."""
import hashlib,json,sys,zipfile
from pathlib import Path

jar=Path(sys.argv[1])
expected='ba2df812c2d12e0219c489c4cd9a5e1f0760f5bd'
with jar.open('rb') as f:actual=hashlib.file_digest(f,'sha1').hexdigest()
if actual!=expected:raise SystemExit('Not the official Minecraft Java 1.21.11 client hash')
with zipfile.ZipFile(jar) as z:
    if json.loads(z.read('version.json'))['id']!='1.21.11':raise SystemExit('Wrong Minecraft version')
    recipes={Path(n).stem:json.loads(z.read(n)) for n in z.namelist() if n.startswith('data/minecraft/recipe/') and n.endswith('.json')}
output=Path(__file__).resolve().parents[1]/'companion/recipes-1.21.11.json'
# Metadata URL is retained from the first verified extraction, not fetched at runtime.
metadata=json.loads(output.read_text(encoding='utf-8'))['version_metadata_url']
output.write_text(json.dumps({'minecraft_version':'1.21.11','client_sha1':expected,'version_metadata_url':metadata,'recipes':recipes},separators=(',',':')),encoding='utf-8')
print('Extracted',len(recipes),'recipes')
