"""Optional local speaker filter; not an authentication mechanism.
Uses a user-supplied WeSpeaker ResNet34 VoxCeleb ONNX model, never downloads
or uploads audio. Enrollment is explicit and stores only an embedding."""
import pathlib
import time

class Speaker:
    def __init__(self,model,profile,threshold=.45,enrolling=False):
        import numpy as np
        import onnxruntime as ort
        self.np=np
        self.session=ort.InferenceSession(str(model),providers=["CPUExecutionProvider"])
        self.profile=pathlib.Path(profile)
        self.threshold=threshold
        self.owner=None
        if not enrolling:
            self.owner=np.load(self.profile,allow_pickle=False)
            if self.owner.shape!=(256,) or not np.isfinite(self.owner).all() or np.linalg.norm(self.owner)<.5:
                raise ValueError("Invalid speaker profile; enroll again.")
            self.owner=self.owner/np.linalg.norm(self.owner)
        hz=np.arange(256)*16000/512
        mel=lambda h:1127*np.log1p(h/700)
        edges=np.linspace(mel(20),mel(8000),82)
        bins=mel(hz)
        self.filters=np.maximum(0,np.minimum((bins[None,:]-edges[:-2,None])/(edges[1:-1,None]-edges[:-2,None]),(edges[2:,None]-bins[None,:])/(edges[2:,None]-edges[1:-1,None])))
    def embedding(self,audio):
        np=self.np
        audio=np.asarray(audio,dtype=np.float64).reshape(-1)
        if len(audio)<12800 or not np.isfinite(audio).all():raise ValueError("Too little usable speech")
        starts=np.arange(0,len(audio)-399,160)
        frames=audio[starts[:,None]+np.arange(400)[None,:]]*32768
        frames-=frames.mean(axis=1,keepdims=True)
        frames[:,1:]-=.97*frames[:,:-1].copy()
        frames[:,0]*=.03
        frames*=((.5-.5*np.cos(2*np.pi*np.arange(400)/399))**.85)
        power=np.abs(np.fft.rfft(frames,512))[:,:256]**2
        features=np.log(np.maximum(power@self.filters.T,1.19e-7))
        features=(features-features.mean(axis=0)).astype(np.float32)
        out=np.asarray(self.session.run(None,{self.session.get_inputs()[0].name:features[None]})[0]).reshape(-1)
        norm=np.linalg.norm(out)
        if out.shape!=(256,) or not np.isfinite(out).all() or norm<1e-8:raise ValueError("Invalid embedding")
        return out/norm
    def accepts(self,audio):
        try:return self.owner is not None and float(self.embedding(audio)@self.owner)>=self.threshold
        except Exception:return False
    def enroll(self):
        import sounddevice as sd
        np=self.np
        vectors=[]
        for phrase in ("Assistant, locate a village near my base.","Please highlight the nearby villagers.","Show me the closest biome."):
            print("Read aloud:",phrase,flush=True)
            input("Press Enter when ready.")
            clip=sd.rec(4*16000,samplerate=16000,channels=1,dtype="float32")
            sd.wait()
            if float(np.sqrt(np.mean(clip*clip)))<.002:raise ValueError("Recording too quiet")
            vectors.append(self.embedding(clip))
        mean=np.mean(vectors,axis=0);mean/=np.linalg.norm(mean)
        self.profile.parent.mkdir(parents=True,exist_ok=True)
        np.save(self.profile,mean,allow_pickle=False)
        print("Local voice profile saved:",self.profile)
