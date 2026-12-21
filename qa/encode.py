"""Write a 30 Hz sampling of real, timestamped RGBA frames, without synthesis or interpolation."""
from pathlib import Path
import sys,bisect,subprocess,statistics
p=Path(sys.argv[1]);dst=Path(sys.argv[2])
a=sorted(p.glob('*.rgba'))
t=[int(x.stem) for x in a]
assert len(t)>120 and all(x.stat().st_size==1920*1080*4 for x in a)
begin=t[0]+150
if len(sys.argv)>3:begin=int(sys.argv[3])
end=begin+6000
assert t[0]<=begin<end<=t[-1]
print('source',len(t),t[0],t[-1],'range',begin,end,'max gap',max(b-a for a,b in zip(t,t[1:]) if begin<=b<=end))
command=['ffmpeg','-nostdin','-hide_banner','-loglevel','error','-y','-f','rawvideo','-pix_fmt','rgba','-s','1920x1080','-r','30','-i','pipe:0','-an','-c:v','libx264','-crf','16','-preset','medium','-pix_fmt','yuv420p','-movflags','+faststart',str(dst)]
picked=[]
with subprocess.Popen(command,stdin=subprocess.PIPE) as proc:
    for k in range(180):
        want=begin+k*1000/30
        j=bisect.bisect_left(t,want)
        i=j-1 if abs(t[j-1]-want)<abs(t[j]-want) else j
        picked.append(t[i])
        proc.stdin.write(a[i].read_bytes())
    proc.stdin.close()
    if proc.wait()!=0:sys.exit(1)
print(len(set(picked)),'unique frames out of 180')

