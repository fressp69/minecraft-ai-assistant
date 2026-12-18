"""Local, opt-in bridge. Model calls may use an explicitly selected cloud tag."""
import argparse, asyncio, collections, hmac, http.server, json, os, queue, re, tempfile, threading, time
from urllib.parse import urlparse
from router import route
from conversation import respond
from vanilla_locator import locate
from speaker import Speaker
from inference import models,InferenceError
BACKEND="none"
MODEL=""

TOKEN = os.environ.get("SMP_ASSISTANT_TOKEN", "")
REQUESTS = queue.Queue(maxsize=8)
REPLIES = queue.Queue(maxsize=16)
SPEAKING = threading.Event()
LISTENING = threading.Event()
PENDING = threading.Event()
INFERENCE = threading.Lock()
FOLLOWUP_UNTIL = 0.0
STOP_SPEECH = threading.Event()

class Handler(http.server.BaseHTTPRequestHandler):
    def authorized(self):
        return hmac.compare_digest(self.headers.get("Authorization",""), "Bearer "+TOKEN)
    def send_json(self, obj, code=200):
        data=json.dumps(obj).encode()
        self.send_response(code); self.send_header("Content-Type","application/json"); self.send_header("Content-Length",str(len(data))); self.end_headers(); self.wfile.write(data)
    def do_GET(self):
        if not self.authorized(): return self.send_json({},403)
        if self.path=="/health":return self.send_json({"ok":True,"backend":BACKEND,"model":MODEL,"seed_api":"MineSeedFinder HTTPS API","seed_profile":"Java 1.21.11 via 1.21.9 profile"})
        if self.path=="/models":
            try:return self.send_json({"models":models(BACKEND)})
            except InferenceError as exc:return self.send_json({"error":str(exc)},503)
        if self.path!="/request": return self.send_json({},404)
        try: text=REQUESTS.get_nowait()
        except queue.Empty: text=""
        self.send_json({"text":text,"state":"speaking" if SPEAKING.is_set() else "thinking" if PENDING.is_set() else "listening" if LISTENING.is_set() else "idle"})
    def do_POST(self):
        global FOLLOWUP_UNTIL
        if not self.authorized(): return self.send_json({},403)
        if self.path not in ("/reply","/alert","/interpret","/locate","/stop","/chat","/ack"): return self.send_json({},404)
        try:
            length=int(self.headers.get("Content-Length","0"))
            if not 0<length<=32768: return self.send_json({},400)
            body=json.loads(self.rfile.read(length))
            if self.path=="/ack":
                PENDING.clear()
                return self.send_json({"ok":True})
            if self.path=="/stop":
                PENDING.clear()
                STOP_SPEECH.set()
                while True:
                    try:REPLIES.get_nowait()
                    except queue.Empty:break
                return self.send_json({"ok":True})
            if self.path=="/locate":
                try: return self.send_json({"text":locate(body)})
                except Exception as exc: return self.send_json({"text":"Vanilla prediction failed: "+str(exc)[:160]})
            text=body["text"]
            if not isinstance(text,str) or len(text)>1000: return self.send_json({},400)
            if self.path=="/alert":
                # Passive speech never releases a command or changes confirmations.
                # Avoid building a backlog of stale directional observations.
                if len(text)>240:return self.send_json({},400)
                if not SPEAKING.is_set() and REPLIES.qsize()<2:REPLIES.put_nowait(text)
                return self.send_json({"ok":True})
            if self.path=="/chat":
                history=body.get("history",[])
                if not isinstance(history,list):return self.send_json({},400)
                mode=body.get("mode","mixed")
                if mode not in ("mixed","casual","aware"):return self.send_json({},400)
                if not INFERENCE.acquire(blocking=False):return self.send_json({"answer":"I'm still processing the previous request.","wiki":"","offer":"","command":""})
                try:return self.send_json(respond(text,history,BACKEND,MODEL,mode))
                finally:INFERENCE.release()
            if self.path=="/interpret":
                return self.send_json({"text":route(text[:200],BACKEND,MODEL)})
            REPLIES.put_nowait(text); PENDING.clear()
            FOLLOWUP_UNTIL=time.monotonic()+40 if body.get("confirm") is True else 0.0
        except (ValueError,KeyError,TypeError,queue.Full): return self.send_json({},400)
        self.send_json({"ok":True})
    def log_message(self,*args): pass

def sentences(text):
    # Keep decimal values and coordinates intact; split on sentence boundaries.
    return [part.strip() for part in re.split(r"(?<=[.!?])\s+(?=[A-Z])",text) if part.strip()]

def speech_worker(online, voice):
    engine=None
    if not online:
        try:
            import pyttsx3
            engine=pyttsx3.init()
        except Exception as exc:print("Offline TTS unavailable:",exc,flush=True)
    while True:
        text=REPLIES.get()
        STOP_SPEECH.clear();SPEAKING.set()
        try:
            print("Assistant:",text,flush=True)
            for part in sentences(text):
                if STOP_SPEECH.is_set():break
                if online:
                    import edge_tts
                    import subprocess
                    # Each sentence is played as soon as its own synthesis completes.
                    with tempfile.TemporaryDirectory() as d:
                        path=os.path.join(d,"speech.mp3")
                        asyncio.run(edge_tts.Communicate(part,voice,rate="-6%",pitch="-12Hz").save(path))
                        proc=subprocess.Popen(["ffplay","-nodisp","-autoexit","-loglevel","error",path])
                        until=time.monotonic()+45
                        while proc.poll() is None and not STOP_SPEECH.is_set() and time.monotonic()<until:time.sleep(.05)
                        if proc.poll() is None:proc.terminate()
                        try:proc.wait(timeout=2)
                        except subprocess.TimeoutExpired:proc.kill();proc.wait()
                elif engine is not None:
                    engine.say(part);engine.runAndWait()
        except Exception as exc: print("Speech failed:",exc,flush=True)
        finally:SPEAKING.clear()

def listen(wake,speaker=None):
    wakes=[word.strip() for word in wake.split("|") if word.strip()]
    if not wakes:raise ValueError("At least one wake word is required")
    wake_pattern=re.compile(r"\b(?:"+"|".join(map(re.escape,wakes))+r")\b",re.I)
    global FOLLOWUP_UNTIL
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
            if PENDING.is_set() and time.monotonic()-pending_since>42:PENDING.clear()
            if SPEAKING.is_set() or PENDING.is_set():
                frames.clear();command.clear();armed=False;LISTENING.clear();continue
            if not armed:
                if FOLLOWUP_UNTIL>time.monotonic():
                    armed=True;LISTENING.set();silence=0;command=[];FOLLOWUP_UNTIL=0.0
                    command.append(a);continue
                frames.append(a)
                if len(frames)<20:continue
                clip=np.concatenate(frames)
                phrase=transcript(model,clip);frames.clear()
                match=wake_pattern.search(phrase)
                if not match or (speaker is not None and not speaker.accepts(clip)):continue
                remaining=phrase[match.end():].strip(" ,.!?")
                if remaining:
                    try:REQUESTS.put_nowait(remaining[:1000]);PENDING.set();pending_since=time.monotonic()
                    except queue.Full:pass
                    continue
                armed=True;LISTENING.set();silence=0;command=[];continue
            command.append(a)
            silence=silence+1 if float(np.sqrt(np.mean(a*a)))<0.008 else 0
            if len(command)>=80 or (len(command)>=10 and silence>=8):
                clip=np.concatenate(command)
                text=transcript(stt,clip) if speaker is None or speaker.accepts(clip) else ""
                command=[];armed=False;LISTENING.clear();frames.clear()
                if text:
                    try:REQUESTS.put_nowait(text.strip(" .!?")[:1000]);PENDING.set();pending_since=time.monotonic()
                    except queue.Full:pass

def main():
    global BACKEND,MODEL,TOKEN
    p=argparse.ArgumentParser();p.add_argument("--text-only",action="store_true");p.add_argument("--wake",default="Protocol|Ultron",help="Wake words separated by |");p.add_argument("--edge-tts",action="store_true");p.add_argument("--voice",default="en-US-ChristopherNeural");p.add_argument("--backend",choices=("none","ollama","omniroute"),default="none");p.add_argument("--model",default="");p.add_argument("--speaker-model");p.add_argument("--speaker-profile",default="speaker-owner.npy");p.add_argument("--speaker-threshold",type=float,default=.45);p.add_argument("--enroll-voice",action="store_true")
    p.add_argument("--config",help="Read only the companion token from an existing mod config")
    p.add_argument("--check",action="store_true",help="Check dependencies/model connection without opening a microphone")
    # Parse after all options are registered; no credentials appear in argv.
    args=p.parse_args()
    BACKEND,MODEL=args.backend,args.model
    if args.config:
        try:
            with open(args.config,encoding="utf-8") as config:TOKEN=json.load(config).get("voiceToken","")
        except (OSError,ValueError):p.error("Cannot read the selected Minecraft config.")
    if not isinstance(TOKEN,str):p.error("Invalid companion token.")
    if not args.text_only:
        import importlib.util
        missing=[name for name in ("numpy","sounddevice","faster_whisper","pyttsx3") if importlib.util.find_spec(name) is None]
        if missing:p.error("Missing voice packages: "+", ".join(missing)+". Install requirements.txt explicitly, or start in text-only mode.")
    if args.check:
        if BACKEND in ("ollama","omniroute"):
            try:print(json.dumps({"models":models(BACKEND),"selected":MODEL}),flush=True)
            except InferenceError as exc:p.error(str(exc))
        else:print("Python ready; backend: "+BACKEND,flush=True)
        return
    if not 0<args.speaker_threshold<1:p.error("Speaker threshold must be between 0 and 1.")
    if args.enroll_voice and not args.speaker_model:p.error("--speaker-model required for enrollment")
    speaker=Speaker(args.speaker_model,args.speaker_profile,args.speaker_threshold,args.enroll_voice) if args.speaker_model else None
    if args.enroll_voice:speaker.enroll();return
    if len(TOKEN)<24: p.error("Set SMP_ASSISTANT_TOKEN to the token in Minecraft config/smpassistant.json.")
    from seed_api import start_bridge
    seed_bridge=start_bridge()
    server=http.server.ThreadingHTTPServer(("127.0.0.1",8766),Handler)
    threading.Thread(target=server.serve_forever,daemon=True).start()
    if args.text_only:
        try:
            while True:
                try:REPLIES.get(timeout=1)
                except queue.Empty:pass
        except KeyboardInterrupt:server.shutdown();seed_bridge.shutdown();return
    threading.Thread(target=speech_worker,args=(args.edge_tts,args.voice),daemon=True).start()
    try:listen(args.wake,speaker)
    finally:server.shutdown();seed_bridge.shutdown()

if __name__=="__main__": main()
