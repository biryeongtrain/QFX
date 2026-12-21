"""Isolated local 26.3 QA clients, no renderer. Fixed loopback fixture. IDs checked with PacketTable."""
import asyncio, sys, time, zlib, json, uuid, hashlib, struct, os
from pathlib import Path
def vi(n):
    assert n>=0
    return bytes([n]) if n<128 else bytes([128|(n&127)])+vi(n>>7)
def var(data):
    n=0
    for i,b in enumerate(data[:5]):
        n|=(b&127)<<(i*7)
        if b<128:return n,data[i+1:]
    raise ValueError('varint')
def txt(t):
    d=t.encode()
    return vi(len(d))+d
def uid(name):
    return uuid.UUID(bytes=hashlib.md5(('OfflinePlayer:'+name).encode()).digest(),version=3)
def name(n):return 'QuayQA%02d'%n
async def listen(n,fixture=None):
    await asyncio.sleep(.24*n)
    user=name(n)
    r,w=await asyncio.open_connection('127.0.0.1',25673)
    compression=False
    def send(id,data=b''):
        body=vi(id)+data
        if compression:body=b'\0'+body
        w.write(vi(len(body))+body)
    send(0,vi(777)+txt('127.0.0.1')+struct.pack('>H',25673)+vi(2))
    send(0,txt(user)+uid(user).bytes)
    state='login'
    # Polymer AutoHost negotiates before JOIN. Acknowledge in configuration,
    # then wait for PLAY before sending any commands. This fixture never renders.
    acknowledged=False
    def acknowledge(body,packet):
        nonlocal acknowledged
        if '--decline-pack' in sys.argv:
            send(packet,body[:16]+vi(1))
            print('DECLINED',user,'packet',packet,flush=True)
        else:
            for code in [3,4,0]:send(packet,body[:16]+vi(code))
        acknowledged=True
    def joined():
        print('observing',user,flush=True)
        if fixture:fixture.loaded(send)
    stats=[0,0,0,0]
    file=open('build/'+user+'.csv','w',buffering=1)
    last=int(time.time())
    try:
        while True:
            size=0
            for i in range(5):
                b=(await r.readexactly(1))[0]
                size|=(b&127)<<(7*i)
                if b<128:break
            frame=await r.readexactly(size)
            if compression:
                original,frame=var(frame)
                if original:frame=zlib.decompress(frame)
            pkt,body=var(frame)
            if state=='login':
                if pkt==3:compression=True
                elif pkt==2:send(3);state='config'
                elif pkt==4:send(2,vi(var(body)[0])+b'\0')
                elif pkt==0:raise RuntimeError(body[:128])
            elif state=='config':
                if pkt==4:send(4,body)
                elif pkt==5:send(5,body)
                elif pkt==15:send(7,b'\0')
                elif pkt==9:acknowledge(body,6)
                elif pkt==3:
                    send(3);state='play'
                    if acknowledged:joined()
                elif pkt==2:raise RuntimeError(body[:128])
            else:
                now=int(time.time())
                if now>last:
                    print(last,*stats,sep=',',file=file)
                    last=now;stats=[0,0,0,0]
                stats[0]+=size+i+1
                stats[1]+=1
                if pkt==101:stats[2]+=size+i+1
                if pkt==48:stats[3]+=size+i+1
                if pkt==45:send(28,body)
                elif pkt==11:send(11,struct.pack('>f',12))
                elif pkt==73:
                    idx,p=var(body);send(0,vi(idx)+p[:24]+p[48:56])
                    send(44)
                    if fixture:fixture.position(struct.unpack('>ddd',p[:24]))
                elif pkt==82:
                    first=not acknowledged
                    acknowledge(body,50)
                    if first:joined()
                elif pkt==32:raise RuntimeError(body[:128])
    finally:
        file.close();w.close()
async def workload(count):
    await asyncio.gather(*(listen(i+1) for i in range(count)))
if __name__=='__main__':
    count=int(sys.argv[1])
    assert 1<=count<=39
    if '--prepare' in sys.argv:
        p=Path('run/whitelist.json')
        assert 'server-ip=127.0.0.1' in Path('run/server.properties').read_text() and Path('run/qfx-ticks.csv').exists()
        current=json.loads(p.read_text())
        for u in [name(i+1) for i in range(count)]+['MinigameQA']:
            if not any(row['uuid']==str(uid(u)) for row in current):
                current.append(dict(name=u,uuid=str(uid(u))))
        p.write_text(json.dumps(current,indent=2))
    else:
        asyncio.run(workload(count))
