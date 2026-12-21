"""Check baked heel plants, transitions and shadow parity in the actual server pack."""
from pathlib import Path
from PIL import Image
import numpy as np
import io,json,zipfile,sys
root=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(root/'tools'))
import vesper
from choreography import pursuit_fraction
with zipfile.ZipFile(root/'build/qfx.zip') as pack:
    def sheet(label):
        with Image.open(io.BytesIO(pack.read('assets/qfx/textures/item/eclipse_'+label+'.png'))) as im:
            return np.asarray(im)[:,:,:3]
    body=sheet('vesper')
    field=sheet("field");trail=sheet("trail")
    neutral=body[1,512:604]
    for clip in [1,2,3,4,5,9,10,11,15]:
        base=512+96*(clip//8)
        for frame in [0,120]:
            row=1+121*(clip%8)+frame
            assert np.array_equal(neutral,body[row,base:base+92]),(clip,frame)
    for clip in [8,14]:
        base=512+96*(clip//8)
        assert np.array_equal(neutral,body[121*(clip%8+1),base:base+92])
    drift=[];length_error=[];heights=[]
    loop=body[400:521,:92]
    assert np.array_equal(loop,vesper.running()[0])
    assert np.array_equal(loop[0],loop[-1]) and np.array_equal(loop[0],body[121,512:604])
    assert not np.array_equal(loop[0],neutral)
    for model in (field,trail):assert np.array_equal(loop,model[400:521,:92])
    airborne=[]
    for linked,row in [(False,0),(True,656)]:
        atlas=body[row:row+363,704:992]
        assert np.array_equal(atlas,vesper.stride_table(linked))
        for model in (field,trail):assert np.array_equal(atlas,model[row:row+363,704:992])
        bank=loop if linked else body[1:122,512:604]
        start=bank[0]
        for units in range(31):
            x=24*(units%12);y=121*(units//12)
            leg=atlas[y:y+121,x:x+24].reshape(121,6,4,3)
            assert np.array_equal(leg[-1],loop[0].reshape(23,4,3)[list(vesper.GAIT)])
            for index,bone in enumerate(vesper.GAIT):
                assert np.array_equal(leg[0,index],start[bone*4:bone*4+4])
                if units==30:assert np.array_equal(leg[:,index],bank[:,bone*4:bone*4+4])
            xyz=(leg[:,:,2].astype(float)*256+leg[:,:,3]-32768)/2048
            for i,j in [(0,1),(1,4),(2,3),(3,5)]:
                expected=np.linalg.norm(vesper.P[vesper.GAIT[i]]-vesper.P[vesper.GAIT[j]])
                length_error.append(abs(np.linalg.norm(xyz[:,i]-xyz[:,j],axis=1)-expected).max())
            if units==30:
                for t in [5.,12.]:
                    # Both boots are up. Verify the toe with its pitched shoe, not
                    # just a raised heel on a grounded foot.
                    R,D=vesper.sprint(vesper.P,vesper.PARENT,t,linked)
                    low=min(float((D[k]+R[k]@np.array([0.,-.26,z]))[1]) for k in [21,22] for z in [-.21,.86])
                    airborne.append(round(low,4))
            # Evaluate in arena coordinates at sub-tick times on the support intervals.
            for foot,lo,hi in [(5,6.60,8.64),(4,14.6,15.96)]:
                t=np.linspace(lo,hi,91); samples=np.arange(121)/7.5
                pos=np.array([np.interp(t,samples,col) for col in xyz[:,foot].T]).T
                pos[:,2]+=units*.25*np.array([pursuit_fraction(time,linked) for time in t])
                heights.append(float(pos[:,1].min()))
                drift.append(float(np.linalg.norm(pos-pos[0],axis=1).max()))
    full=[vesper.sprint(vesper.P,vesper.PARENT,i/7.5,True) for i in range(121)]
    visor=max(abs(np.degrees(np.arcsin(r[2,1,0]))) for r,d in full)
    fist=min(d[8,0]-d[2,0] for r,d in full if abs(d[8,1]-d[2,1])<.65)
    lean=[np.degrees(np.arccos(r[1,1,1])) for r,d in full]
    assert visor<2.1 and fist>.70 and min(lean)>35
    print(json.dumps(dict(variants=62,helmet_roll_deg=round(float(visor),3),
        fist_lateral_separation=round(float(fist),3),
        chest_inclination_deg=[round(float(v),3) for v in (min(lean),max(lean))],airborne_sole_clearance=airborne,frames=121,leg_joints=6,support_intervals=len(drift),
        max_plant_displacement=max(drift),min_planted_ankle_height=min(heights),
        max_segment_length_error=float(max(length_error))),indent=2))
    assert min(airborne)>.06 and max(drift)<.005 and max(length_error)<.001
