"""Vesper sound effects. Orchestral cues are rendered separately by vows.py.
Only needed to regenerate the committed Oggs. Requires numpy and vorbis-tools.
"""
import numpy as np, subprocess
from pathlib import Path
S=44100
T=2*np.pi
out=Path(__file__).resolve().parents[1]/'score'
out.mkdir(exist_ok=True)
rng=np.random.default_rng(21578)
def axis(seconds):return np.arange(round(S*seconds))/S
def hz(n):return 440*2**((n-69)/12)
def noise(t,lo,hi):
    f=np.fft.rfftfreq(len(t),1/S)
    z=np.fft.rfft(rng.normal(0,1,len(t)))
    v=np.fft.irfft(z*np.exp(-(f/hi)**2)*(1-np.exp(-(f/lo)**2)),n=len(t))
    return v/max(1.e-6,v.std())
def envelope(t,a,r):return np.minimum(1,t/a)*np.minimum(1,(t[-1]-t)/r)
def bronze(n,d):
    t=axis(d);f=hz(n)
    y=sum(np.sin(T*f*t*k)*vol*np.exp(-t*decay) for k,vol,decay in
       [(.5,.48,.66),(1,.65,.51),(1.002,.29,.65),(1.196,.27,.8),(1.5,.21,1.03),
        (2.012,.31,.71),(2.75,.25,1.43),(3.904,.32,1.52),(5.857,.2,2.45),(7.28,.16,2.63),(9.7,.19,5.91)])
    y+=noise(t,850,6700)*.32*np.exp(-92*t)
    return y*envelope(t,.002,.5)
def drum(f,w=.83):
    t=axis(w)
    return envelope(t,.002,.22)*((np.sin(T*(f*t+1.06*(1-np.exp(-38*t))))+.35*noise(t,65,193))*np.exp(-5*t)+.35*noise(t,220,3100)*np.exp(-32*t))
def voice(n,d,bright=False):
    t=axis(d);f=hz(n);p=T*rng.random()
    y=np.zeros_like(t)
    for detune in [-.0058,.0052]:
        a=T*f*(1.+detune)*t+.011*f*np.sin(4.57*t+p)+.13*np.sin(32.6*t+p)
        for k in range(1,13):
            form=1.75*np.exp(-((k*f-606)/175)**2)+.84*np.exp(-((k*f-900)/160)**2)
            y+=np.sin(a*k+p*k)*(.82+form if not bright else 1.53)/(k**(1.22 if bright else 1.52))
    return y*envelope(t,.055 if bright else .57,min(.49,d*.4))*(.88+.112*np.sin(t*5.39+p))
def bow(n,d):
    t=axis(d);u=hz(n)*T*t
    y=sum(np.sin(k*u+.16*np.sin(26*t))*np.exp(-t*(2.8+k*.83))/k**.92 for k in range(1,10))
    return (y+.05*noise(t,720,4400)*np.exp(-43*t))*envelope(t,.017,.095)
def verb(x,amount):
    t=axis(2.6)
    n=1<<(len(t)+len(x)-1).bit_length()
    r=noise(t,130,4800)*np.exp(-2.27*t)*envelope(t,.091,.27)
    for at,a in ((.067,18),(.115,13),(.153,9)):r[int(at*S)]+=a
    r/=np.linalg.norm(r)
    return x+amount*np.fft.irfft(np.fft.rfft(x,n)*np.fft.rfft(r,n))[:len(x)]
def save(name,y,wet=.27,level=.77):
    if y.ndim==1:y=y[:,None]
    y=np.stack([verb(ch,wet) for ch in y.T],axis=1)
    y=np.tanh(y*1.4/np.max(np.abs(y)))*level
    y*=envelope(np.arange(len(y))/S,.004,min(.16,len(y)/S*.12))[:,None]
    data=np.rint(y*32767.).astype('<i2').tobytes()
    subprocess.run(['oggenc','-Q','-r','-R',str(S),'-C',str(y.shape[1]),'-q','4','-s',str(71812+sum(map(ord,name))),
        '-t','Vesper - '+name,'-a','QFX','-o',str(out/(name+'.ogg')),'-'],check=True,input=data)
    print(name,len(y)/S,round(20*np.log10(np.sqrt((y*y).mean())),2),flush=True)

def fx():
    save('bronze',bronze(49,6.55),.48,.92)
    save('choir',sum(voice(n,1.76) for n in [62,69,76,81]),.38)
    t=axis(2.64)
    save('thunder',drum(41,2.64)+.3*noise(t,24,144)*np.exp(-2*t)+.22*noise(t,220,2350)*np.exp(-8.4*t),.22,.97)
    t=axis(.93);save('wind',noise(t,343,2582)*np.sin(np.pi*t/.93)**3+.4*np.sin(T*(132*t-36*t*t)),.19)
    t=axis(.41);save('edge',.45*noise(t,670,7200)*np.exp(-23*t)+.22*bronze(78,.41)*np.exp(-5*t)+drum(134,.41)*.36,.14)
    save('hurt',drum(57,.67)+.6*drum(108,.67),.15)
    save('shatter',sum(bronze(n,2.35) for n in [62,69,74])+drum(85,2.35)*2,.21)
if __name__=='__main__':fx()
