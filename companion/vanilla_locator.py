"""Optional exact-version vanilla world simulation in an isolated temporary directory.
Never touches a player's saves. Requires an explicitly supplied official 1.21.11
server jar and user acceptance of Mojang's EULA. Results are predictions."""
import io, gzip, json, math, os, pathlib, queue, re, struct, subprocess, sys, tempfile, threading, time, zlib

SETTINGS_PATH=pathlib.Path(__file__).with_name("vanilla-locator.json")
LOCAL_DEPS=pathlib.Path(__file__).with_name("locator-deps")
if LOCAL_DEPS.is_dir():sys.path.insert(0,str(LOCAL_DEPS))

def runtime_settings():
    """Local settings apply to GUI-launched companions without changing system Java."""
    settings=json.loads(SETTINGS_PATH.read_text(encoding="utf-8")) if SETTINGS_PATH.is_file() else {}
    if not isinstance(settings,dict):raise ValueError("vanilla-locator.json must contain an object")
    heap=int(os.environ.get("SMP_VANILLA_MAX_HEAP_MB",settings.get("maxHeapMb",2048)))
    if not 512<=heap<=4096:raise ValueError("Vanilla maxHeapMb must be between 512 and 4096")
    return {"serverJar":os.environ.get("SMP_VANILLA_SERVER_JAR") or settings.get("serverJar",""),
            "javaExecutable":os.environ.get("SMP_VANILLA_JAVA") or settings.get("javaExecutable","java"),
            "acceptEula":os.environ.get("SMP_ACCEPT_EULA")=="true" if "SMP_ACCEPT_EULA" in os.environ else settings.get("acceptEula") is True,
            "maxHeapMb":heap}

LOCK=threading.Lock()
DIMENSIONS={"minecraft:overworld":"","minecraft:the_nether":"DIM-1","minecraft:the_end":"DIM1"}
STRUCTURE_ALIASES={"village":"#minecraft:village","stronghold":"minecraft:stronghold","nether fortress":"minecraft:fortress","fortress":"minecraft:fortress","desert temple":"minecraft:desert_pyramid","jungle temple":"minecraft:jungle_pyramid","bastion":"minecraft:bastion_remnant","trial chambers":"minecraft:trial_chambers","ocean monument":"minecraft:monument","woodland mansion":"minecraft:mansion","ruined portal":"#minecraft:ruined_portal","ocean ruin":"#minecraft:ocean_ruin","shipwreck":"#minecraft:shipwreck","mineshaft":"#minecraft:mineshaft"}

def identifier(name,kind):
    value=name.strip().lower()
    if kind=="structure":value=STRUCTURE_ALIASES.get(value,value)
    value=value.replace(" ","_")
    if ":" not in value:value="minecraft:"+value
    if not re.fullmatch(r"#?minecraft:[a-z0-9_/]+",value):raise ValueError("Invalid vanilla registry identifier")
    return value

def unpack_index(words,i,bits):
    per=64//bits
    return ((int(words[i//per]) & ((1<<64)-1)) >> ((i%per)*bits)) & ((1<<bits)-1)

def chunk_blocks(root,name,cx,cz,x,y,z):
    best=None;count=0
    for section in root.get("sections",[]):
        states=section.get("block_states")
        if states is None:continue
        palette=states.get("palette",[])
        wanted={i for i,p in enumerate(palette) if str(p.get("Name"))==name}
        if not wanted:continue
        bits=max(4,(len(palette)-1).bit_length());data=states.get("data")
        if data is None and len(palette)!=1:raise ValueError("Invalid palette")
        base_y=int(section["Y"])*16
        for i in range(4096):
            idx=0 if data is None else unpack_index(data,i,bits)
            if idx not in wanted:continue
            bx=cx*16+(i&15);bz=cz*16+((i>>4)&15);by=base_y+(i>>8)
            d=(bx-x)**2+(by-y)**2+(bz-z)**2
            if best is None or d<best[0]:best=(d,bx,by,bz)
            count+=1
    return best,count

def read_chunk(region,cx,cz):
    import nbtlib
    with open(region,"rb") as f:
        f.seek(4*((cx&31)+32*(cz&31)));entry=f.read(4)
        if len(entry)!=4:return None
        sector=int.from_bytes(entry[:3],"big")
        if not sector:return None
        f.seek(sector*4096);length=int.from_bytes(f.read(4),"big")
        if length<2 or length>entry[3]*4096-4:raise ValueError("Invalid region chunk length")
        compression=f.read(1)[0];raw=f.read(length-1)
        if compression==1:raw=gzip.decompress(raw)
        elif compression==2:raw=zlib.decompress(raw)
        elif compression!=3:raise ValueError("Unsupported chunk compression")
        return nbtlib.File.parse(io.BytesIO(raw))

class Server:
    def __init__(self,jar,work,java="java",max_heap_mb=2048):
        self.proc=subprocess.Popen([java,"-Xms256m",f"-Xmx{max_heap_mb}m","-jar",str(jar),"nogui"],cwd=work,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,encoding="utf-8",errors="replace",bufsize=1,creationflags=subprocess.CREATE_NO_WINDOW if os.name=="nt" else 0)
        self.lines=queue.Queue(maxsize=4096)
        def pump():
            for line in self.proc.stdout:
                try:self.lines.put_nowait(line.strip())
                except queue.Full:pass
        threading.Thread(target=pump,daemon=True).start()
    def wait(self,predicate,seconds):
        end=time.monotonic()+seconds
        while time.monotonic()<end:
            if self.proc.poll() is not None:raise RuntimeError("Vanilla generator exited")
            try:line=self.lines.get(timeout=min(1,max(.01,end-time.monotonic())))
            except queue.Empty:continue
            if predicate(line):return line
        raise TimeoutError("Vanilla generation timed out")
    def cmd(self,text):
        self.proc.stdin.write(text+"\n");self.proc.stdin.flush()
    def close(self):
        if self.proc.poll() is None:
            try:self.cmd("stop");self.proc.wait(timeout=15)
            except Exception:self.proc.kill();self.proc.wait(timeout=5)

def locate(spec):
    if spec.get("kind") in ("structure","biome"):
        from seed_api import locate as api_locate
        return api_locate(spec)
    settings=runtime_settings()
    jar_value=settings["serverJar"]
    if not jar_value or not settings["acceptEula"]:
        return "Vanilla seed engine not configured. Supply an official 1.21.11 server JAR and explicitly accept its EULA."
    jar=pathlib.Path(jar_value).expanduser().resolve()
    if not jar.is_file():return "Configured vanilla server JAR was not found."
    kind=spec.get("kind");dim=spec.get("dimension")
    if kind not in ("structure","biome","block") or dim not in DIMENSIONS:raise ValueError("Unsupported search")
    name=identifier(str(spec["name"]),kind)
    if kind!="structure" and name.startswith("#"):raise ValueError("Use a single registry ID")
    seed=int(spec["seed"])
    if not -(1<<63)<=seed<(1<<63):raise ValueError("Seed out of range")
    x,y,z=(int(spec[k]) for k in ("x","y","z"))
    if max(abs(x),abs(z))>29999900 or not -64<=y<=319:raise ValueError("Coordinates out of range")
    if not LOCK.acquire(blocking=False):return "Another vanilla prediction is running."
    try:
        with tempfile.TemporaryDirectory(prefix="smp-assistant-prediction-") as tmp:
            work=pathlib.Path(tmp)
            (work/"eula.txt").write_text("eula=true\n")
            (work/"server.properties").write_text(
                f"level-seed={seed}\nlevel-name=prediction\nlevel-type=minecraft\\:normal\nserver-ip=127.0.0.1\nserver-port=0\n"
                "view-distance=2\nsimulation-distance=2\nspawn-protection=0\nenable-rcon=false\n"
                "enable-query=false\nonline-mode=true\nmax-tick-time=-1\n"
                "difficulty=peaceful\nspawn-animals=false\nspawn-monsters=false\nspawn-npcs=false\n")
            server=Server(jar,work,settings["javaExecutable"],settings["maxHeapMb"])
            try:
                server.wait(lambda l:"Starting minecraft server version 1.21.11" in l,60)
                server.wait(lambda l:'Done (' in l,120)
                if kind in ("structure","biome"):
                    server.cmd(f"execute in {dim} positioned {x} {y} {z} run locate {kind} {name}")
                    line=server.wait(lambda l:"nearest" in l.lower() or "could not find" in l.lower() or "unknown" in l.lower(),90)
                    match=re.search(r"\[\s*(-?\d+)\s*,\s*(~|-?\d+)\s*,\s*(-?\d+)\s*\]",line)
                    if not match:return "No vanilla prediction returned for "+name+"."
                    return "Vanilla predicted "+name+" at "+", ".join(match.groups())+". Not verified on the SMP."
                return progressive_blocks(server,work,dim,name,x,y,z)
            finally:server.close()
    finally:LOCK.release()


def outside_distance_sq(cx,cz,radius,x,z):
    """Lower bound for any block outside the fully examined chunk square."""
    return min(x-((cx-radius)*16-1),((cx+radius+1)*16)-x,
               z-((cz-radius)*16-1),((cz+radius+1)*16)-z)**2

def progressive_blocks(server,work,dim,name,x,y,z):
    cx,cz=x//16,z//16
    region=work/"prediction"/DIMENSIONS[dim]/"region"
    best=None;count=0;examined=set();certified=False
    deadline=time.monotonic()+240
    for radius in (1,2,4,7):
        if time.monotonic()>deadline:break
        server.cmd(f"execute in {dim} run forceload add {(cx-radius)*16} {(cz-radius)*16} {(cx+radius)*16+15} {(cz+radius)*16+15}")
        pending=[(ax,az) for ax in range(cx-radius,cx+radius+1)
                 for az in range(cz-radius,cz+radius+1) if (ax,az) not in examined]
        pending.sort(key=lambda p:(p[0]*16+8-x)**2+(p[1]*16+8-z)**2)
        completed=True
        for ax,az in pending:
            while time.monotonic()<deadline:
                server.cmd(f"execute in {dim} if loaded {ax*16+8} {y} {az*16+8}")
                line=server.wait(lambda l:"Test passed" in l or "Test failed" in l,10)
                if "Test passed" in line:break
                time.sleep(.15)
            else:
                completed=False;break
        if not completed:break
        server.cmd("save-all flush")
        server.wait(lambda l:"Saved the game" in l,45)
        stage=[]
        for ax,az in pending:
            path=region/f"r.{ax//32}.{az//32}.mca"
            if not path.is_file():raise RuntimeError("Generated region missing")
            root=read_chunk(path,ax,az)
            if root is None or str(root.get("Status")) not in ("minecraft:full","full"):raise RuntimeError("Chunk not fully generated")
            candidate,n=chunk_blocks(root,name,ax,az,x,y,z)
            stage.append((ax,az,candidate,n))
        for ax,az,candidate,n in stage:
            examined.add((ax,az));count+=n
            if candidate and (best is None or candidate[0]<best[0]):best=candidate
        if best is not None and best[0]<=outside_distance_sq(cx,cz,radius,x,z):
            certified=True;break
    if not examined:return "Prediction timed out before a complete search area was generated."
    if best is None:return f"No predicted {name} in {len(examined)} fully examined chunks. Search bounded; not proof of absence."
    scope="Nearest by geometric bound in this default generated world" if certified else f"Nearest found in {len(examined)} examined chunks; farther search incomplete"
    return f"Predicted {name} at {best[1]}, {best[2]}, {best[3]}, {round(math.sqrt(best[0]))} blocks away. {scope}. Not verified on the SMP."
