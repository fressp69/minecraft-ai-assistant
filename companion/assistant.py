"""Local, opt-in voice companion. No arbitrary shell actions or cloud model calls."""
import argparse, asyncio, collections, hmac, http.server, json, os, queue, re, tempfile, threading, time
from urllib.parse import urlparse
from router import route
from vanilla_locator import locate
BACKEND="none"
MODEL=""

TOKEN = os.environ.get("SMP_ASSISTANT_TOKEN", "")
REQUESTS = queue.Queue(maxsize=8)
REPLIES = queue.Queue(maxsize=16)
SPEAKING = threading.Event()
LISTENING = threading.Event()
PENDING = threading.Event()

class Handler(http.server.BaseHTTPRequestHandler):
    def authorized(self):
        return hmac.compare_digest(self.headers.get("Authorization",""), "Bearer "+TOKEN)
    def send_json(self, obj, code=200):
        data=json.dumps(obj).encode()
        self.send_response(code); self.send_header("Content-Type","application/json"); self.send_header("Content-Length",str(len(data))); self.end_headers(); self.wfile.write(data)
    def do_GET(self):
        if not self.authorized(): return self.send_json({},403)
        if self.path!="/request": return self.send_json({},404)
        try: text=REQUESTS.get_nowait()
        except queue.Empty: text=""
        self.send_json({"text":text,"state":"speaking" if SPEAKING.is_set() else "thinking" if PENDING.is_set() else "listening" if LISTENING.is_set() else "idle"})
    def do_POST(self):
        if not self.authorized(): return self.send_json({},403)
        if self.path not in ("/reply","/interpret","/locate"): return self.send_json({},404)
        try:
            length=int(self.headers.get("Content-Length","0"))
            if not 0<length<=4096: return self.send_json({},400)
            body=json.loads(self.rfile.read(length))
            if self.path=="/locate":
                try: return self.send_json({"text":locate(body)})
                except Exception as exc: return self.send_json({"text":"Vanilla prediction failed: "+str(exc)[:160]})
            text=body["text"]
            if not isinstance(text,str) or len(text)>1000: return self.send_json({},400)
            if self.path=="/interpret":
                return self.send_json({"text":route(text[:200],BACKEND,MODEL)})
            REPLIES.put_nowait(text); PENDING.clear()
        except (ValueError,KeyError,TypeError,queue.Full): return self.send_json({},400)
        self.send_json({"ok":True})
    def log_message(self,*args): pass

def speech_worker(online, voice):
    import pyttsx3
    engine=pyttsx3.init()
    while True:
        text=REPLIES.get()
        SPEAKING.set()
        try:
            print("Assistant:",text,flush=True)
            # Offline speech is the default. Edge TTS is explicit opt-in.
            if online:
                import edge_tts
                import subprocess
                with tempfile.TemporaryDirectory() as d:
                    path=os.path.join(d,"speech.mp3")
                    asyncio.run(edge_tts.Communicate(text,voice,rate="-6%",pitch="-12Hz").save(path))
                    # ffplay must be installed separately; argv only, no shell.
                    subprocess.run(["ffplay","-nodisp","-autoexit","-loglevel","error",path],check=True,timeout=40)
            else:
                engine.say(text);engine.runAndWait()
        except Exception as exc: print("Speech failed:",exc,flush=True)
        finally: SPEAKING.clear()

def listen(wake):
    import numpy as np
    import sounddevice as sd
    from faster_whisper import WhisperModel
    model=WhisperModel("tiny.en",device="cpu",compute_type="int8",cpu_threads=2)
    stt=WhisperModel("base.en",device="cpu",compute_type="int8",cpu_threads=2)
    audio_queue=queue.Queue(maxsize=100)
    def callback(indata,frames,timing,status):
        try: audio_queue.put_nowait(indata[:,0].copy())
        except queue.Full: pass
    def transcript(m,audio):
        segments,_=m.transcribe(audio,language="en",vad_filter=True,beam_size=1)
        return " ".join(s.text.strip() for s in segments).strip()
    with sd.InputStream(samplerate=16000,channels=1,dtype="float32",blocksize=1600,callback=callback):
        frames=collections.deque(maxlen=20); command=[]; armed=False; silence=0; pending_since=0
        print("Listening for",wake,flush=True)
        while True:
            a=audio_queue.get()
            if PENDING.is_set() and time.monotonic()-pending_since>15:PENDING.clear()
            if SPEAKING.is_set() or PENDING.is_set():
                frames.clear();command.clear();armed=False;LISTENING.clear();continue
            if not armed:
                frames.append(a)
                if len(frames)<20:continue
                phrase=transcript(model,np.concatenate(frames));frames.clear()
                match=re.search(r"\b"+re.escape(wake)+r"\b",phrase,re.I)
                if not match:continue
                remaining=phrase[match.end():].strip(" ,.!?")
                if remaining:
                    try:REQUESTS.put_nowait(route(remaining[:200],BACKEND,MODEL));PENDING.set();pending_since=time.monotonic()
                    except queue.Full:pass
                    continue
                armed=True;LISTENING.set();silence=0;command=[];continue
            command.append(a)
            silence=silence+1 if float(np.sqrt(np.mean(a*a)))<0.008 else 0
            if len(command)>=80 or (len(command)>=10 and silence>=8):
                text=transcript(stt,np.concatenate(command));command=[];armed=False;LISTENING.clear();frames.clear()
                if text:
                    try:REQUESTS.put_nowait(route(text.strip(" .!?")[:200],BACKEND,MODEL));PENDING.set();pending_since=time.monotonic()
                    except queue.Full:pass

def main():
    global BACKEND,MODEL
    p=argparse.ArgumentParser();p.add_argument("--wake",default="assistant");p.add_argument("--edge-tts",action="store_true");p.add_argument("--voice",default="en-US-ChristopherNeural");p.add_argument("--backend",choices=("none","ollama","omniroute"),default="none");p.add_argument("--model",default="");args=p.parse_args()
    BACKEND,MODEL=args.backend,args.model
    if len(TOKEN)<24: p.error("Set SMP_ASSISTANT_TOKEN to the token in Minecraft config/smpassistant.json.")
    server=http.server.ThreadingHTTPServer(("127.0.0.1",8766),Handler)
    threading.Thread(target=server.serve_forever,daemon=True).start()
    threading.Thread(target=speech_worker,args=(args.edge_tts,args.voice),daemon=True).start()
    try:listen(args.wake)
    finally:server.shutdown()

if __name__=="__main__": main()
