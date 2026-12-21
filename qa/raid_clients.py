"""Local 26.3 server load test. The extra connections acknowledge a pack but never render.
Read-only encounter clock from the QA log, ordinary play packets only. No teleport or damage API.
The optional Vision client joins as leader before this script and does not use this controller.
"""
import asyncio,math,struct,sys,time
from pathlib import Path
from observers import listen,name,txt,vi

class Member:
    def __init__(self,n):
        self.n=n
        self.role=('guard','blade','blade','cantor','blade')[n%5]
        self.send=None
        self.in_lobby=False
        self.x=self.z=self.y=0
        self.shift=False
        self.next_attack=self.next_f=self.next_sip=0
        self.t=0
        self.team=0
    def loaded(self,send):
        self.send=send
        asyncio.get_running_loop().call_later(1.1,self.queue)
    def queue(self):
        if '--open' in sys.argv:
            self.send(7,txt('vesper open '+self.role))
        else:
            self.send(7,txt('vesper join '+self.role))
        self.in_lobby=True
        self.next_attack=self.next_f=self.next_sip=self.t=0
    def position(self,xyz):
        self.x,self.y,self.z=xyz
    def step(self,now,move,age,mode,bx,bz,zx,zz):
        if not self.send or self.y!=64 or mode=='idle' or self.t>=now:return
        dt=min(5,max(1,now-self.t))
        self.t=now
        a=math.pi-self.team*math.pi/2
        row=self.n//4
        # Approximate horizontal walking speed. Spread out on the way to the assigned post.
        rad=12.6 if self.role=='cantor' else 5.5 if self.role=='guard' else 6.25
        cx,cz=bx,bz
        a+=(row-3.5)*.155
        if move=='SEALS' and age<165 and mode!='miss':
            cx=cz=0.
            a=math.pi-self.team*math.pi/2+(row-3.5)*.046
            rad=13+(.52 if row%2 else -.52)
        if move=='CORE' and 5<=age<60:cx,cz,rad=zx,zz,12.65
        if move=='GAP' and 6<=age<49:cx,cz,rad=0.,0.,10.
        if move=='RIM' and 5<=age<62:cx,cz,rad=0.,0.,7.
        x,z=cx+rad*math.sin(a),cz+rad*math.cos(a)
        scale=min(1.,19.8/max(.001,math.hypot(x,z)))
        dx,dz=x*scale-self.x,z*scale-self.z
        fac=min(1.,.19*dt/max(.001,math.hypot(dx,dz)))
        self.x+=fac*dx;self.z+=fac*dz
        self.send(31,struct.pack('>dddffB',self.x,64.,self.z,math.degrees(math.atan2(self.x-bx,bz-self.z)),-14,1))
        hits={'SWEEP':[42],'LANCE':[30],'CORE':[51],'RIM':[54],'GAP':[44],
              'STAR':[58],'RETURN':[28,46,64],'WHEEL':[40,60,80,100],'METEOR':[62]}
        # Move near the crest to evade instead of rolling at the first sound.
        lag={'SWEEP':3,'LANCE':4,'RIM':8,'CORE':9,'GAP':3,'STAR':3,'RETURN':3,'WHEEL':2,'METEOR':0}.get(move,0)
        dodge=any(2<=beat+lag-age<=5 for beat in hits.get(move,[])) and (self.n+now//100)%11!=0
        if dodge!=self.shift:
            self.shift=dodge
            self.send(43,bytes([32 if dodge else 0]))
        if move not in ['INTRO','SEALS','RISE']:
            if now>=self.next_attack:
                self.send(46)
                self.next_attack=now+11
            if now>=self.next_f and not dodge:
                self.send(41,vi(7)+struct.pack('>qB',0,0)+vi(0))
                self.next_f=now+{'blade':156,'guard':212,'cantor':192}[self.role]
            if now>=self.next_sip:
                self.send(41,vi(4)+struct.pack('>qB',0,0)+vi(0))
                self.next_sip=now+354
        self.send(13)

async def run(n,mode):
    path=Path('run/console.log')
    people={name(i):Member(i) for i in range(1,n+1)}
    with path.open() as log:
        log.seek(0,2)
        peers=[asyncio.create_task(listen(mem.n,mem)) for mem in people.values()]
        announced=False
        queued=0
        while True:
            for t in peers:
                if t.done():t.result()
            if not announced and all(m.in_lobby for m in people.values()):
                print('assembled',n,flush=True);announced=True
            for line in log.readlines():
                if 'VESPER ' not in line:continue
                v=line.split('VESPER ',1)[1].split()
                if v[0]=='seat' and v[1] in people:people[v[1]].team=int(v[3])
                if v[0]=='step':
                    for mem in people.values():mem.step(int(v[1]),v[2],int(v[3]),mode,float(v[9]),float(v[11]),float(v[15]),float(v[16]))
                if v[0]=='ended':print('RESULT',line.strip(),flush=True)
            flag=Path('build/vesper-queue')
            if flag.is_file() and announced:
                mode=flag.read_text().strip()
                flag.unlink()
                for mem in people.values():mem.queue()
                queued+=1;print('queue',mode,queued,flush=True)
            await asyncio.sleep(.016)
if __name__=='__main__':
    n=int(sys.argv[1])
    assert 1<=n<=31
    assert 'server-ip=127.0.0.1' in Path('run/server.properties').read_text()
    try:asyncio.run(run(n,sys.argv[2] if len(sys.argv)>2 else 'fight'))
    except KeyboardInterrupt:pass
