"""The Four Vows. Offline orchestration, original music for the Vesper raid.
Builds use the rendered Oggs. To re-render, install numpy, scipy, soundfile,
pyloudnorm and oggenc, then run this script. Inputs are hash pinned VSCO CE.
"""
from pathlib import Path
import hashlib, json, subprocess, sys, urllib.parse
from concurrent.futures import ThreadPoolExecutor
from functools import lru_cache
import numpy as np
import scipy.signal as sig
from scipy.ndimage import maximum_filter1d, uniform_filter1d
import soundfile as sf
import pyloudnorm
from score import bronze, drum

root=Path(__file__).resolve().parents[1]
library=json.loads((root/'tools/vsco-inputs.json').read_text())
cache=Path(sys.argv[1]) if len(sys.argv)>1 else root/'build/vsco'
cache.mkdir(exist_ok=True,parents=True)
rate=44100
tau=np.pi*2
R=np.random.default_rng(75931)
def load(key):
    ref=library['samples'][key]
    p=cache/(key+'.wav')
    if not p.exists():
        src='https://raw.githubusercontent.com/'+library['repo']+'/'+library['commit']+'/'+urllib.parse.quote(ref['path'])
        subprocess.run(['curl','-fLsS','--retry','2',src,'-o',str(p)],check=True)
    if hashlib.sha256(p.read_bytes()).hexdigest()!=ref['sha256']:raise ValueError(key)
    y,s=sf.read(p,always_2d=True,dtype='float32')
    if s!=rate:y=sig.resample_poly(y,rate,s,axis=0)
    return y.mean(axis=1)

def norm(y):
    n=min(len(y),int(rate*.055))
    return y/max(.00001,float(np.sqrt(uniform_filter1d(y*y,n).max())))
def edge(y,a,b):
    y=y.copy()
    n=min(len(y),max(2,round(a*rate)))
    m=min(len(y),max(2,round(b*rate)))
    y[:n].T[:]*=.5-.5*np.cos(np.linspace(0,np.pi,n))
    y[-m:].T[:]*=.5+.5*np.cos(np.linspace(0,np.pi,m))
    return y

@lru_cache(None)
def sample(section,note,detune):
    cello=sorted(int(k[3:]) for k in bank if k.startswith(section+'_'))
    ref=min(cello,key=lambda v:abs(v-note))
    a=bank[section+'_'+str(ref)]
    speed=2**((note-ref+.01*detune)/12.)
    a=np.interp(np.arange(0,len(a),speed),np.arange(len(a)),a).astype('float32')
    a=a[max(0,np.argmax(abs(a)>np.max(abs(a))*.042)-720):]
    return norm(a)

# Staggered glottal pulses through five vowel resonances. None of the voices
# contain recorded syllables or lyrics. Upper/lower sections use different tracts.
vowels={'o':(465,805,2500,2950,3480),'a':(750,1140,2630,2960,3420),'e':(520,1660,2440,3100,3520),
        'u':(350,720,2230,2890,3390)}
@lru_cache(140)
def voices(n,vowel,beats):
    length=int(rate*beats/20)
    t=np.arange(length)/rate
    y=np.zeros((length,2))
    high=n>=62
    for i in range(7):
        vib=R.uniform(4.6,6.1)
        drift=.0045*np.sin(t*tau*vib+R.uniform(0,6.28))*np.clip((t-.08)*3,0,1)
        drift+=R.normal(0,.0045)+.0025*np.sin(t*6.3+i)-.021*np.exp(-t*27)
        phase=(R.uniform(0,1)+np.cumsum((440*2**((n-69)/12)/rate)*(1+drift)))%1
        pulse=np.sin(tau*phase)**2*(phase<.5)
        # Derivative controls formant brightness, with slight aspiration at onset.
        source=np.diff(pulse,prepend=0)+.0009*R.normal(size=length)*(.45+2*np.exp(-20*t))
        tone=np.zeros_like(t)
        tract=(1.135 if high else .97)*R.uniform(.976,1.024)
        for k,(form,bw,db) in enumerate(zip(vowels[vowel],[79,98,155,199,250],[0,-4,-11,-14,-23])):
            f=form*tract
            b,a=sig.iirpeak(f,f/bw,fs=rate)
            tone+=sig.lfilter(b,a,source)*10**(db/20)
        a=edge(norm(tone),min(beats/85,R.uniform(.062,.19)),min(beats/70,.28))
        a*=.9+.09*np.sin(t*6.3+i)
        pan=(i-3)*.204
        delay=R.integers(60,1710)
        y[delay:]+=a[:-delay,None]*np.sqrt([1.-pan,1.+pan])
    return (y/2.45).astype('float32')

def hall(x):
    result=x.copy()
    t=np.arange(int(rate*3.8))/rate
    for i in (0,1):
        # An early stone reflection cluster and a darker late diffuse field.
        r=R.normal(size=len(t))*np.exp(-2.05*t)*np.minimum(1.,np.maximum(0.,(t-.023)*19))
        r=sig.sosfilt(sig.butter(2,[160,4400],fs=rate,btype='bandpass',output='sos'),r)
        r=r/np.linalg.norm(r)*.39
        for s,g in ((.042,.096),(.067,.088),(.098,.077),(.169,.064)):r[int(rate*(s+R.uniform(-.005,.005)))]+=g
        result[:,i]+=sig.oaconvolve(x[:,i]*.68+x[:,1-i]*.32,r,mode='full')[:len(x)]
    return result

def master(k,x,lufs):
    y=hall(x)
    y=sig.sosfilt(sig.butter(2,32,fs=rate,btype='highpass',output='sos'),y,axis=0)
    # The first beat has space for the live bell or break cue.
    y=edge(y,.009,.42 if k.startswith('act') else .8)
    meter=pyloudnorm.Meter(rate)
    for _ in range(2):
        gain=10**((lufs-meter.integrated_loudness(y))/20)
        y*=gain
        peak=maximum_filter1d(abs(y).max(axis=1),int(rate*.096))
        y/=uniform_filter1d(np.maximum(1.,peak/.82),int(rate*.076))[:,None]
    raw=np.rint(np.clip(y,-.88,.88)*32767.).astype('<i2').tobytes()
    target=root/'score'/(k+'.ogg')
    subprocess.run(['oggenc','-Q','-r','-R',str(rate),'-C','2','-q','5','-s',str(90121+sum(map(ord,k))),
        '-t','The Four Vows / '+k,'-a','QFX','-o',str(target),'-'],input=raw,check=True)
    print(k,len(y)/rate,round(meter.integrated_loudness(y),2),target.stat().st_size,flush=True)

# Soprano motif D - Eb - A - F, the fourth toll delayed over a bass change.
# Each row is four dotted beats (twelve subdivisions). 0 is a breath.
chords={'d':(38,45,53,57,62),'x':(38,46,55,58,63),'e':(39,46,55,58,63),
        'b':(34,41,50,53,58),'g':(31,43,50,58,62),'c':(36,43,52,55,60),
        'f':(29,41,48,57,65),'a':(33,45,52,61,64),'s':(33,45,52,58,62),
        'm':(33,45,53,57,62),'r':(36,43,51,55,60),'h':(35,41,50,56,62)}
lines=[
 [('d',62,63,69,65),('x',67,65,63,0),('b',62,65,70,69),('s',64,62,61,0),
  ('d',69,0,67,65),('c',67,64,62,60),('g',58,62,67,65),('a',64,61,57,0),
  ('b',65,69,70,74),('e',75,74,70,67),('r',72,67,63,62),('a',61,64,69,70),
  ('d',69,65,62,69),('g',70,69,67,62),('s',64,65,70,69),('a',64,62,61,57),
  ('d',74,75,81,77),('e',79,77,75,70),('b',74,77,82,81),('f',77,76,72,69),
  ('g',70,74,79,77),('e',75,74,70,67),('s',64,70,69,65),('a',64,61,57,0)],
 [('x',75,74,70,67),('d',69,74,77,76),('e',75,70,67,63),('a',64,69,73,76),
  ('g',79,77,74,70),('b',77,74,70,65),('c',67,72,76,79),('s',76,74,70,69),
  ('r',72,75,79,82),('g',79,77,74,67),('e',70,74,75,79),('h',77,74,68,65),
  ('d',69,65,62,63),('b',65,70,74,77),('s',76,77,82,81),('a',76,74,73,69),
  ('d',74,69,65,62),('e',63,67,70,75),('f',77,72,69,65),('g',67,70,74,79),
  ('x',75,79,82,79),('d',81,77,76,74),('s',70,69,64,62),('a',61,64,69,0)],
 [('d',74,75,81,77),('x',82,79,75,74),('d',81,77,74,69),('a',76,73,69,64),
  ('b',70,74,77,82),('f',81,77,76,72),('g',79,77,74,70),('e',75,74,70,67),
  ('r',72,75,79,84),('b',82,77,74,70),('g',79,82,86,82),('a',81,76,73,69),
  ('d',65,69,74,75),('e',79,75,70,67),('s',70,69,65,62),('a',61,64,69,73),
  ('d',74,77,81,86),('c',84,79,76,72),('b',82,81,77,74),('e',75,79,82,87),
  ('g',86,82,79,77),('m',81,77,74,69),('s',70,74,76,70),('a',69,64,61,0)]]

def render(index):
    global R
    R=np.random.default_rng(92032+index)
    act=index<=3
    length=[0,72,60,48,7.35,4.92][index]
    mix=np.zeros((round(length*rate),2))
    tick=length/(12*24) if act else .18
    def add(t,w,vol,pan=0):
        start=max(0,round((t*tick+R.uniform(-.009,.009))*rate))
        m=min(len(w),len(mix)-start)
        if m<=0:return
        mix[start:start+m]+=(w[:m,None] if w.ndim==1 else w[:m])*vol*np.sqrt([1.-pan,1.+pan])
    def play(sec,t,n,d,g,p):
        staccato=sec in ('sf','ff','fc','fv')
        a=sample(sec,n,int(R.choice([-4,0,4])))
        dur=max(.13,d*tick)
        y=a[:int((dur+(.055 if staccato else .125))*rate)]
        y=edge(y,.002 if staccato else .035,min(.055 if staccato else .16,dur*.44))
        add(t,y,g*R.uniform(.90,1.04),p+R.uniform(-.045,.045))
    def choir(t,n,d,v,g,p):
        while n<42:n+=12
        while n>79:n-=12
        add(t,voices(n,v,max(6,round((d*tick+.118)*20))),1.46*g,p)
    def perc(t,k,g,p=0):
        add(t,edge(norm(bank[k]),.001,.08),g,p)
    def strike(t,vol,big):
        perc(t,'bdrum_fff_2' if big else 'bdrum_f_1',.84*vol)
        add(t,drum(48 if big else 57),1.76*vol)
        perc(t,'EthnicLargeSticks_hit_f_1',.46*vol,-.22)
        if big:
            perc(t,'crash_hit_ff_loose',.36*vol,-.48)
            perc(t,'Timpani2_Hit_v4_rr1_Sum',.74*vol,.23)
    if not act:
        win=index==4
        strike(0,.92,True)
        add(.22,bronze(62 if win else 50,5.9),.94,.28)
        for j,notes in enumerate(([(38,45,53,62,69),(34,41,50,65,70),(38,45,54,62,69)]
                                  if win else [(38,45,53,62,65),(39,46,55,63,67),(38,45,50,57,62)])):
            t=([0,7,14] if win else [0,5,9])[j]
            d=([7,7,21] if win else [5,4,13])[j]
            for n,sec,pan in zip(notes,['cb','vc','fr','vn','vn'],[.48,.4,-.22,-.5,-.23]):
                play(sec,t,n,d,.34,pan)
                choir(t,n,d,'a' if win else 'u',.17,-pan)
            if j==2:add(t,bronze(69 if win else 45,4.),.6)
        master('dawn' if win else 'descent',mix,-19 if win else -21)
        return
    for j,(key,*mel) in enumerate(lines[index-1]):
        root,bass,third,inner,high=chords[key]
        b=12*j
        group=j//4
        heavy=j%4==0
        lift=[[.76,.67,.88,.61,1,.86],[1,.86,.68,.82,1.10,.98],[1.1,.93,1.08,.70,1.22,1.05]][index-1][group]
        accent=(j%4 in [0,3])
        strike(b,lift,heavy)
        if j%8==0:
            perc(b,'gong_hit_f',.31,.45)
            add(b,bronze(50 if j!=8 else 57,5.6),.72,.34)
        # Contrabass foundation and staggered cello / horn swells.
        play('cb',b,root,11.8,.38*lift,.51)
        play('vc',b+.04,bass,11.7,.29*lift,.3)
        play('vc',b+.17,third,10.8,.19*lift,.64)
        play('fr',b-.15,inner,7.8,.23*lift,-.28)
        play('tr',b+.14,high,11.4,.145*lift,-.64)
        if accent or index!=1:
            play('tu',b-.08,root,5.4,.27*lift,.21)
            play('tb',b-.08,bass,4.45,.25*lift,-.11)
            play('sf',b,root,2.,.31*lift,.08)
        # Breathed calls and responses, then the full choir at the final break.
        choir(b,bass,8.6,'o' if j%3 else 'u',.235*lift,.33)
        choir(b+.10,third,10.7,'a' if accent or index==3 else 'o',.22*lift,-.27)
        if index>1 or group in (2,4,5):
            choir(b,inner,5.35,'a',.19*lift,.57)
            choir(b+6,high,4.8,'e' if j%2==1 else 'o',.22*lift,-.53)
        # Two solo lines, with contrasting rhythm and breathing every fourth bar.
        rhythm=([0,4.5,6,9] if j%3==0 else [0,3,7.5,9] if j%3==1 else [0,3,6,10])+[12]
        for k,n in enumerate(mel):
            if not n:continue
            t=b+rhythm[k]
            d=rhythm[k+1]-rhythm[k]
            lead=n+12 if n<65 and group in (0,3) else n
            play('vn',t-.19,lead,d+.05,.317*lift,-.48)
            play('vn',t-.07,lead,d+.05,.193*lift,.22)
            if index==3 or k%2==0:
                lower=n-12 if n>67 else n
                play('fr' if lower<=65 else 'vc',t-.16,lower,d,.24*lift,-.19)
            if index>1 and group in (0,2,4,5) and k in (0,2):
                play('tp',t-.08,min(80,n) if n<=80 else n-12,d,.128*lift,.53)
            if k in (0,2):
                choir(t-.1,n,5.36 if k==0 else 4.65,'a' if k==0 else 'o',(.16+.033*index)*lift,.1)
        # 3+3+2+2+2 string ostinato against the four dotted beats.
        sub=[root,bass,third,root,bass+12,third,bass,third,root+12,inner,third,bass]
        for i,n in enumerate(sub):
            if index==1 and (i in (1,4,7,9) or (j<4 and i%3==2)):continue
            emph=i in [0,3,6,8,10]
            play('fc',b+i,max(n,34),1.2,(.34 if emph else .17)*lift,.42)
            if index>1 or group in (2,4):
                play('fv',b+i+.035,n+(24 if n<46 else 12),.92,(.19 if emph else .129)*lift,-.56)
            if emph and (index>1 or i in (0,6)):
                play('ff',b+i-.085,inner if i in (3,8) else bass,1.56,.198*lift,-.36)
        if j%4==3:
            perc(b+3.6,'susp_hit_softmall_f',.15,.63)
            roll=bank['Timpani5_Roll_v4_rr1_Sum'][:int(5.9*tick*rate)]
            add(b+6,edge(norm(roll),tick*4,.04),.45,.15)
        for i in ([6,10] if index==1 else [3,6,8,10] if index==2 else [2,3,6,7.5,9,10.5]):
            if i in [6,9]:strike(b+i,lift*.61,False)
            perc(b+i,'Timpani4_Hit_v4_rr1_Sum' if i%3==0 else 'tenor_f_1',.32*lift,.22 if i%2==0 else -.27)
            if index==3 and i%3==0:perc(b+i,'snare_f',.17*lift,-.28)
    master('act'+str(index),mix,[-1,-18.3,-17.7,-17.1][index])

if __name__=='__main__':
    with ThreadPoolExecutor(5) as executor:
        bank=dict(zip(library['samples'],executor.map(load,library['samples'])))
    for i in (list(map(int,sys.argv[2:])) or [1,2,3,4,5]):render(i)
