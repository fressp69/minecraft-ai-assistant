"""Interactive, opt-in Protocol companion launcher. No installs or credential storage."""
import argparse, json, os, pathlib, shutil, subprocess, sys, urllib.error, urllib.request

ROOT=pathlib.Path(__file__).resolve().parent
BASE="http://127.0.0.1:11434"

def api(path):
    with urllib.request.urlopen(BASE+path,timeout=3) as response:
        return json.load(response)

def models():
    try:return [m["name"] for m in api("/api/tags").get("models",[]) if isinstance(m.get("name"),str)]
    except (OSError,ValueError,KeyError):return None

def token():
    # Export directory lives immediately under the Minecraft config directory.
    config=ROOT.parent/"smpassistant.json"
    try:
        value=json.loads(config.read_text(encoding="utf-8")).get("voiceToken","")
        return value if isinstance(value,str) and len(value)>=24 else ""
    except (OSError,ValueError):return ""

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--doctor",action="store_true")
    p.add_argument("--benchmark",action="store_true")
    args=p.parse_args()
    available=models()
    if args.doctor:
        print("Python:",sys.version.split()[0],"Ollama CLI:",shutil.which("ollama") or "not on PATH")
        print("Ollama API:", "unavailable" if available is None else "online")
        print("Models:", ", ".join(available or []) or "none")
        print("Companion token:", "present" if token() else "missing; enable Local companion in Minecraft")
        import importlib.util
        for module in ("faster_whisper","sounddevice","numpy","pyttsx3"):
            print(module, "available" if importlib.util.find_spec(module) else "missing")
        return
    if available is None:
        print("Ollama API unavailable. Start Ollama, then retry. See https://docs.ollama.com/windows")
        return
    print("Available Ollama models:")
    for i,name in enumerate(available,1):print(f"{i}. {name}")
    print("Enter a model number or an exact model name. Cloud models require sign-in and may incur charges.")
    choice=input("Model: ").strip()
    if choice.isdigit() and 1<=int(choice)<=len(available):choice=available[int(choice)-1]
    if not choice or len(choice)>150 or any(c.isspace() for c in choice):return
    if choice.lower().endswith((":cloud","-cloud")):
        if input("Send prompts and recent history to Ollama Cloud? [y/N] ").strip().lower()!="y":return
    if args.benchmark:
        from benchmark import run
        run(choice)
        return
    secret=token()
    if not secret:
        print("Enable Local companion in Minecraft and save settings first.")
        return
    mode=input("Start [t]ext or [v]oice? [T/v] ").strip().lower()
    if mode not in ("","t","v"):return
    if mode=="v":
        import importlib.util
        missing=[m for m in ("faster_whisper","sounddevice","numpy","pyttsx3") if not importlib.util.find_spec(m)]
        if missing:
            print("Voice dependencies missing. Install requirements.txt in your Python environment first.")
            return
    env=os.environ.copy()
    env["SMP_ASSISTANT_TOKEN"]=secret
    cmd=[sys.executable,str(ROOT/"assistant.py"),"--backend","ollama","--model",choice]
    if mode!="v":cmd.append("--text-only")
    try:subprocess.run(cmd,cwd=ROOT,env=env,check=False)
    except KeyboardInterrupt:pass

if __name__=="__main__":main()
