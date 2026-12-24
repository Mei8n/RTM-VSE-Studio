from pathlib import Path
import subprocess as sp, re
import numpy as np
F=48000
def stats(x):
 c=sp.run(['ffmpeg','-hide_banner','-nostats','-ar','48000','-ac','2','-f','f32le','-i','pipe:0','-af','ebur128=peak=true','-f','null','-'],input=x.astype('<f4').tobytes(),stderr=sp.PIPE,check=True).stderr.decode()
 return np.array([float(re.findall(k,c)[-1]) for k in [r'I:\s*(-?[0-9.]+) LUFS',r'Peak:\s*(-?[0-9.]+) dBFS']])
def fade(x,m):
 x=x.copy()
 x[:m]*=np.sin(np.linspace(0,np.pi/2,m))[:,None]**2
 x[-m:]*=np.cos(np.linspace(0,np.pi/2,m))[:,None]**2
 return x
def encode(x,n):
 p='preview/225-'+n+'.mp3'
 sp.run(['ffmpeg','-loglevel','error','-y','-ar','48000','-ac','2','-f','f32le','-i','pipe:0','-b:a','256k',p],input=x.astype('<f4').tobytes(),check=True)
 t=np.frombuffer(sp.check_output(['ffmpeg','-loglevel','error','-i',p,'-f','f32le','-']),'<f4').reshape(-1,2)
 assert t.shape==x.shape and abs(t).max()<.99
 print(n,len(t)/F,stats(t))
Path('preview').mkdir(exist_ok=True)
for name,ext,typ in [('Studio','pcm','<i2'),('Q2','raw','<f4')]:
 clips=[]
 for mode in ('Dry','Reflections','Platform','Roof'):
  f=Path('clips')/(name+'-'+mode+'.'+ext)
  if not f.exists(): break
  x=np.fromfile(f,typ).reshape(-1,2).astype('float64')
  if typ=='<i2':x/=32768
  seg=x[7*F:13*F]
  gain=min(-19-stats(seg)[0],-3-stats(x)[1])
  x*=10**(gain/20)
  encode(fade(x,2100 if typ=='<f4' else 4800),name+'-'+mode)
  clips.extend([fade(x[7*F:13*F],1900),np.zeros((F,2))])
 if clips:encode(np.concatenate(clips[:-1]),name+'-Compare')
