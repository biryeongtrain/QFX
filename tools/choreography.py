"""World-space contacts for Vesper. The rig is +Z forward, +Y up, origin midway between the heels."""
import numpy as np
from math import sin,cos,pi,sqrt,atan2
from art import V,rx,ry,rz,tau

def unit(d):
    return d/max(1.e-8,np.linalg.norm(d))

def rotate(src,dst):
    u=unit(src);v=unit(dst);d=np.dot(u,v)
    if d<-.99998:
        n=unit(np.cross(u,V(1.,0.,0.)))
        return 2*np.outer(n,n)-np.eye(3)
    a,b,c=np.cross(u,v)
    K=np.array([[0.,-c,b],[c,0.,-a],[-b,a,0.]])
    return np.eye(3)+K+K@K/(1.+d)

def ramp(t,start,end):
    s=min(1.,max(0.,(t-start)/(end-start)))
    return s*s*(3.-2.*s)
def arch(t,a,b,c,d):
    return ramp(t,a,b)*(1.-ramp(t,c,d))
def pulse(t,a,b,c):
    return arch(t,a,b,b,c)

def solve(P,D,R,b,end,guide,tip):
    # Two segments, analytic bend with a stable elbow / knee plane.
    base=D[b]
    L=np.linalg.norm(P[b+1]-P[b]);M=np.linalg.norm(P[tip]-P[b+1])
    span=np.linalg.norm(end-base)
    distance=np.clip(span,abs(L-M)+.01,L+M-.001)
    direction=unit(end-base)
    pole=unit(guide-direction*guide.dot(direction))
    along=(L*L-M*M+distance*distance)/(2.*distance)
    mid=base+direction*along+pole*sqrt(max(0.,L*L-along*along))
    D[b+1]=mid;D[tip]=base+direction*distance
    R[b]=rotate(P[b+1]-P[b],mid-base)
    R[b+1]=rotate(P[tip]-P[b+1],D[tip]-mid)

def pursuit_fraction(t,linked=False):
    # The first launch and the next cycle meet at the same nonzero speed.
    if t>=16.:return 1.
    if linked:return max(0.,t/16.)
    u=min(1.,max(0.,(t-1.8)/14.2))
    return u*u*(2.1125-1.1125*u+1.45*(1.-u)**3)

def strides(P,D,R,t,units,linked=False):
    """Two contacts per 16 ticks. Grounded feet use world anchors. The trailing
    boot is still in recovery when the next target sample arrives."""
    scale=units/30.
    d=7.5*scale*pursuit_fraction(t,linked)
    reach=.52+.48*scale
    drive=1. if linked else ramp(t,0.,4.85)
    for sign,j,foot in ((-1,9,21),(1,11,22)):
        D[j]=D[0]+R[0]@(P[j]-P[0])
        if sign==1:
            # Knee snaps through ahead of the shin. Hang back until the
            # last instant, extend for the catch, then kick the heel up.
            plant=(-.18+(4.05 if linked else 3.16)*scale)-d
            flight=arch(t,.55,3.65,4.5,6.0)
            z=-.18+1.18*reach*ramp(t,.55,4.4)
            height=1.04*flight
            pitch=.76*pulse(t,.15,2.5,4.85)
            if linked:
                z=-1.28+2.48*reach*ramp(t,0.,4.8)
                height=1.23+.13*sin(t*pi/4.)
                height*=1.-ramp(t,4.1,6.)
                pitch=1.05*(1.-ramp(t,1.2,4.8))
            enter=ramp(t,3.5,5.92)
            z+=(plant-z)*enter
            pitch+=-.145*pulse(t,4.75,5.78,6.45)+.91*pulse(t,8.8,10.65,13.55)
            exit=ramp(t,9.55,12.)
            rear=-1.28-.73*reach*pulse(t,10.4,12.64,16.)
            z+=(rear-z)*exit
            height+=.36*pulse(t,9.7,11.95,14.7)+1.23*ramp(t,10.18,15.9)
            pitch+=1.05*ramp(t,11.18,15.5)
            # Keep the plant fixed in x, even when the hips rotate over it.
            x=.84-.29*drive
            roll=arch(t,5.0,5.82,10.,11.75)
        else:
            # Drive through the forefoot. The ankle unfolds from the hip
            # before the long leading leg reaches down for the second strike.
            z=.13-d
            back=-1.91*reach
            z+=(back-z)*ramp(t,3.4,5.15)
            z+=(1.13*reach-z)*ramp(t,5.65,12.7)
            z+=(.13+7.5*scale-d-z)*ramp(t,11.5,14.)
            pitch=.9*pulse(t,2.16,4.25,7.85)+.82*pulse(t,5.15,8.35,12.5)
            pitch-=.135*pulse(t,12.22,13.75,14.45)
            height=(.47*pulse(t,3.3,5.5,7.45)+1.44*arch(t,4.2,7.75,10.8,14.))*reach
            x=-.75+.20*arch(t,3.45,6.,11.9,13.9)
            roll=1.-arch(t,3.45,5.5,12.8,13.9)
        yaw=ry(sign*(.12-.085*drive))
        pivot=V(0.,-.26,.86 if pitch>0 else -.21)
        tilt=rx(pitch)
        ankle=V(x,.26+.056*drive+height,z)+yaw@(pivot-tilt@pivot)*roll
        # Toe clearance during flight, including the long sabatons.
        ankle[1]=max(ankle[1],.26+.056*drive+.86*max(0.,sin(pitch))-.26*(1.-cos(pitch)))
        solve(P,D,R,j,ankle,V((.44-.285*drive)*sign,.12-.11*drive,1.),foot)
        R[foot]=yaw@tilt

def sprint(P,parents,t,linked):
    """Accelerating launch or sustained sprint. Both leave the same loaded pose."""
    D=P.copy()
    R=[np.eye(3) for _ in P]
    def fk(k,r):
        b=parents[k]
        D[k]=D[b]+R[b]@(P[k]-P[b])
        R[k]=R[b]@r
    phase=tau*t/16.
    run=1. if linked else ramp(t,0.,4.9)
    load=0. if linked else pulse(t,0.,2.03,4.95)
    split=sin(phase-.59)*run
    compression=(.5+.5*cos(phase*2.+.1))*run
    # The chest drives forward, with a low, stable gaze under the brow.
    # The hips drop into the planted leg. Opposed shoulder and pelvis rotations
    # widen the silhouette without wagging the whole character sideways.
    lean=.11+.57*run+.42*load+.116*compression
    turn=-.43*split+.13*load
    chest=.672*split-.132*run-.34*load
    roll=-.045*split+.08*load
    shift=-.105*load-.072*cos(phase)*run
    drop=.68*load+.085*run+.465*compression
    D[0]+=V(shift,-.19-drop,.26*run-.13*load+.075*split)
    R[0]=ry(turn)@rz(roll*.46)
    fk(1,ry(chest)@rx(lean)@rz(roll))
    # Keep the visor level in the travel frame while the breastplate twists.
    # Match the neutral neck pitch at launch and look down under the brow.
    fk(2,np.eye(3))
    R[2]=ry(.052*split-.05*load)@rx(.1029+.185*run+.12*load)@rz(-.035*split)
    strides(P,D,R,t,30,linked)
    # Pull the bell past the rear hip and hold it there through the next
    # step. The rim lags the shoulder, low enough to skim the floor.
    fk(3,np.eye(3))
    lag=sin(phase-1.14)*run
    arm=V(-.52,-1.84,.53)+V(-.31,1.10,-1.87)*run+V(.12,.31,-.69)*load+V(-.09,.18,.63)*lag
    solve(P,D,R,3,D[3]+R[1]@arm,R[1]@V(-1.,-.37+.17*run,-.74-.02*run),5)
    pull=1. if linked else ramp(t,.15,6.25)
    yaw=-.33-2.065*pull+.15*lag
    pitch=max(-.44-.24*run+.077*lag,-np.arcsin(min(.98,max(0.,(D[5,1]-.62-.24*run)/(4.58-.13*run)))))
    R[5]=ry(yaw)@rx(-pi*.5-pitch)@ry(-.32*lag)
    fk(20,ry(.12*lag))
    # Bent free arm cuts from the rear to a high, leading gauntlet.
    fk(6,rz(.33+.155*run-.125*split)@ry(-.37*split)@rx(-.21+1.14*split-.135*run-.62*load))
    fk(7,rx(-.55-.80*run+.35*split-.57*load))
    fk(8,np.eye(3))
    R[8]=rz(-.16-.23*run-.23*split)@rx(.70*run-.21*lag)
    for j in range(4):
        trail=1. if linked else ramp(t,.75+.64*j,4.9+.72*j)
        wave=sin(2.*phase-.83*j)
        fk(13+j,rx((-.73*lean if j==0 else 0)+.092+.097*wave+
                   (.425 if j==0 else .089)*trail+.063*trail*sin(2.*phase-1.1*j))@
           rz(.064+.123*sin(phase-.415*j)-.085*trail-.078*lag)@
           ry(.114*cos(phase-.415*j)-.086*trail*wave))
    fk(17,rz(.16*run-.17*lag))
    fk(18,rx(-.82*drop-.28*run)@rz(-.21*split))
    fk(19,rx(-.19*drop+.14*lag)@rz(-.17*lag))
    return np.asarray(R),D

def pose(P,parents,code,t,n,beat):
    if code==0:return sprint(P,parents,t,False)
    R=[np.eye(3) for _ in P];D=P.copy()
    u=t/n
    idle=sin(tau*u)
    w=t-beat
    # Anticipation, release, overrun and recovery use different timing. Neither the
    # shoulders nor the chain stop at the strike frame. Continuous breathing joins the clips.
    pre=arch(w,-beat+3,-14,-10,1)
    strike=arch(w,-9,2,5,n-beat-2)
    settle=pulse(w,0,5,min(23,n-beat-1))
    air=0.;drop=.053*idle;turn=0.;twist=.07*idle;lean=.11-.043*idle
    side=-.075*idle;off=.07*idle;step=0.;spin=0.;sway=.16*idle
    lift=0.;snap=0.;floatArm=0.;head=0.;shake=0.
    yaw=-.33;pitch=-.44;hand=V(-.52,-1.84,.53)
    lead=0.;drag=0.;fromGround=0.
    if code in (1,9):
        # Forward arc, reverse cut, then a second half-turn with a low planted finish.
        cross=ramp(w,-7,7)
        load=arch(w,-beat+2,-15,-9,4)
        rest=ramp(w,10,n-beat-3)
        back=finish=0.
        if code==9:
            rest=ramp(w,40,n-beat-1)
            back=ramp(w,9,25)
            finish=ramp(w,26,42)
            settle+=.64*pulse(w,15,21,30)+.95*pulse(w,33,40,54)
            spin=pi*(back+finish)
            air=.56*pulse(w,7,13,19)+.83*pulse(w,23,30,36)
        follow=cross*(1-rest)
        sweep=arch(w,-12,-3,7 if code==1 else 39,n-beat-1)
        turn=-.64*load+.65*follow
        twist+=-.82*load+1.04*follow-.84*(back-finish)
        lean+=-.29*load+.39*follow+.19*settle
        side+=.37*load-.38*follow+.35*settle
        off+=-.74*load+.96*follow
        step=-.86*load+.58*arch(w,-11,2,8,n-beat-3)
        drop+=.71*load+.42*follow+.35*settle
        floatArm=load-.75*follow
        yaw+=-1.92*load+2.61*follow-1.86*pulse(w,-6,0,7)
        if code==9:
            yaw-=1.75*(back-finish)
            yaw+=.38*pulse(w,8,14,21)-.86*pulse(w,28,35,43)
            twist+=.77*pulse(w,10,18,26)-.95*pulse(w,24,31,40)
            side-=.78*pulse(w,10,18,26)
            off-=1.48*pulse(w,7,17,29)
            pitch+=1.05*pulse(w,22,30,37)-.42*pulse(w,34,37,47)
            hand+=V(-1.37,1.42,.14)*pulse(w,21,30,37)
        pitch+=.61*load+.41*sweep-.13*settle-.49*pulse(w,-6,0,6)
        # Motion is described in the rotating chest's coordinates.
        hand+=V(-1.02,1.78,-1.14)*load+V(1.5,1.6,1.05)*follow
        snap=arch(w,-12,-2,4,14)
        if code==9:snap+=arch(w,10,17,21,26)+arch(w,28,35,39,49)
        lead=1.1*follow;drag=1.53*load
        sway-=1.42*load-1.5*follow
    elif code==2:
        # Crouch, throw the back foot, drive the entire shaft ahead, skid and recoil.
        lance=arch(w,-5,4,10,21)
        charge=arch(w,-7,4,12,n-beat-2)
        drop+=.97*pre+.32*charge+.67*settle
        air=1.02*pulse(w,-2,5,12)
        turn=.58*lance-.73*pre;twist+=.42*charge-.68*pre
        lean+=.37*pre+.73*lance+.26*settle
        side+=.19*charge-.2*pre
        step=-1.23*pre+.81*charge-.46*pulse(w,13,19,28)
        off+=-.53*pre+.31*lance
        hand+=V(-.96,1.04,-1.19)*pre+V(-.34,1.71,1.32)*lance
        yaw-=.87*pre;pitch+=.68*pre+.29*lance
        snap=lance;lead=1.25*charge;drag=1.1*pre;floatArm=-1.05*charge+.93*pre
    elif code in (3,5,15):
        # Aerial hammer, spiral breaker, and two-ring feint. Compress before the jump;
        # accelerate under gravity and let the knees absorb the landing before standing.
        height={3:6.25,5:2.88,15:3.78}[code]
        gather=arch(w,-beat+4,-31,-29,-19)
        jump=arch(w,-28,-12,-12,0)
        hang=arch(w,-26,-13,-9,0)
        fall=arch(w,-8,1,6,n-beat-4)
        if code==3:
            # Short takeoff and a ballistic middle, followed by a cushioned landing.
            arc=max(0.,1.-((w+14)/14.)**2)
            jump=.28*jump+.72*arc*arch(w,-28,-25,-2,0)
        air=height*jump
        drop+=1.09*gather+.25*jump+.97*fall+.21*settle
        lean+=.74*gather-.48*hang+.99*fall
        step=-1.21*gather+(.32 if code!=15 else .7)*arch(w,-26,0,8,n-beat-3)
        off+=-.49*hang+.48*fall
        turn=-.55*hang+.47*fall
        twist+=-.72*hang+.29*fall
        spin=tau*ramp(w,-27,2) if code==5 else 0.
        side+=-.23*hang+.18*fall
        lift=hang
        hand+=V(-.37,3.55,-.01)*hang+V(.69,.82,1.)*fall
        # Overhead rotation, through vertical at the apex and into the floor.
        pitch+=2.36*hang-.15*fall+.46*gather
        yaw+=.17*hang+.31*fall
        floatArm=1.18*jump-.2*fall
        snap=fall;lead=.95*fall;drag=.8*gather
        fromGround=fall;shake=settle;head=.56*hang
    elif code in (4,10,11):
        # The free hand leads an upward cast. Four distinct spin impulses for the clock.
        end=n-beat
        orbit=arch(w,-beat+3,-11,end-22,end-1)
        if code==10:
            spin=sum(.5*pi*ramp(w,at-9,at+8) for at in (0,20,40,60))
            wave=sum(pulse(w,at-9,at+1,at+9) for at in (0,20,40,60))
        else:
            spin=-tau*ramp(w,-22,6) if code==4 else 0.
            wave=strike
        air=(2.6 if code==11 else .92)*arch(w,-23,-5,end-28,end-17)
        drop+=.71*arch(w,-beat+2,-25,-24,-14)+.28*wave
        turn=-.67*orbit+.63*wave;twist+=-.52*orbit+1.14*wave
        lean+=-.27*orbit+.52*wave
        pitch+=(.94 if code!=10 else .54)*orbit-.46*wave
        yaw-=1.22*orbit-.95*wave
        hand+=V(-1.31,2.13,.23)*orbit+V(.57,-.65,.53)*wave
        floatArm=1.31*orbit-.93*wave
        sway+=1.32*orbit-.96*wave
        side+=.27*wave-.13*orbit
        step=.63*orbit
    elif code in (6,8,12,14):
        gather=arch(u,.0,.24,.33,.52)
        bloom=arch(u,.27,.61,.72,1.)
        if code==14:gather=1.-ramp(u,.06,.59)
        lean+=.73*gather-.42*bloom
        turn+=-.68*gather+.41*bloom
        twist+=.39*bloom
        drop+=1.08*gather+.27*bloom
        air=(2.1 if code in (8,12) else .28)*bloom
        head=-.37*bloom;floatArm=1.57*bloom
        hand+=V(-.89,2.95,.13)*bloom
        yaw+=-.69*bloom;pitch+=1.21*bloom
        step=-.32*gather
    elif code in (7,13):
        fall=ramp(u,.0,.24)*(1.-ramp(u,.68,1.)) if code==7 else ramp(u,.04,.46)
        drop+=(1.31 if code==7 else 1.49)*fall
        lean+=.87*fall;twist+=-.44*fall;side+=.36*fall
        step=.64*fall;floatArm=-.51*fall;head=.33*fall
        sway+=.8*fall
        if code==13:
            drop+=ramp(u,.51,1.)*3.5
            lean+=.53*ramp(u,.46,.76)
            side+=.87*ramp(u,.45,.89)

    # Land on the outside foot and let the rear heel catch up. The ankle gets
    # its own transform, so a flexing shin cannot lever the sole underground.
    D[0]+=V(off,air-.19-drop,step)
    R[0]=ry(turn+spin)@rz(.4*side)
    def fk(k,r):
        parent=parents[k]
        D[k]=D[parent]+R[parent]@(P[k]-P[parent])
        R[k]=R[parent]@r
    fk(1,ry(twist)@rx(lean)@rz(side*.63))
    fk(2,ry(-twist*.64-turn*.43)@rx(.06+head-.61*lean)@rz(-side*.36))
    airborne=min(1.,air*.84)
    for sign,j,foot in [(-1,9,21),(1,11,22)]:
        fk(j,np.eye(3))
        crossing=.49*turn+spin
        stride=sign*(.36*lead+.21*drag)
        ankle=ry(crossing)@(P[foot]+V(sign*drop*.21,0.,stride))
        arc=0.
        if code==9:
            arc+=.56*pulse(w,8,13,18)+.59*pulse(w,24,31,36)
            ankle[2]+=sign*.74*(pulse(w,9,16,24)-pulse(w,26,33,41))
        if code in (1,2,9,3,5,15):
            arc+=.44*pulse(w,-14 if sign==1 else -8,-6 if sign==1 else 0,1 if sign==1 else 8)
            end=n-beat
            arc+=.34*pulse(w,end-19 if sign==1 else end-13,end-11 if sign==1 else end-6,end-5 if sign==1 else end-1)
            # Late shoulder and early lead-foot, then recover the rear heel.
            if code in (1,9):ankle[2]+=sign*.51*pulse(w,-14,-5,3)
        ankle+=V(.74*off,air+arc+airborne*(.49+.23*sign),step)
        if code in (3,5,15):ankle[2]+=sign*airborne*.78
        if code==13:ankle[1]-=ramp(u,.53,1.)*3.6
        pole=ry(crossing)@V(.44*sign,.12,1)
        solve(P,D,R,j,ankle,pole,foot)
        R[foot]=ry(crossing+.12*sign)@rx(.52*airborne-.16*arc)
    # The wrist and bell follow separate constraints. The shoulder leads, the
    # head rotates late through a much wider arc and the brass links lag behind.
    fk(3,np.eye(3))
    elbow=R[1]@V(-1,-.37,-.74)
    wrist=D[3]+R[1]@hand
    if code==2:wrist+=V(.86,-.06,1.52)*snap
    if code in (1,9):
        yaw+=1.26*pulse(w,-6,0,7)
        if code==9:yaw-=.57*pulse(w,12,18,24)+.12*pulse(w,30,36,42)
    if code in (3,5,15):
        wrist+=V(0.,.38,.44)*fromGround
        wrist[1]=max(1.28,wrist[1])
    solve(P,D,R,3,wrist,elbow,5)
    maxDown=min(.98,max(.0,(D[5,1]-.62)/4.58))
    pitch=max(pitch,-np.arcsin(maxDown))
    if code in (3,5,15):pitch-=fromGround*(pitch+np.arcsin(maxDown))
    if code==2:yaw+=.44*snap
    R[5]=ry(yaw+spin)@rx(-pi*.5-pitch)@ry(.37*idle+.59*sway)
    fk(20,ry(.09*idle))
    fk(6,rz(.33+floatArm)@ry(.36*sway)@rx(-.21+.51*floatArm))
    fk(7,rx(-.55-.21*idle-.28*floatArm))
    fk(8,rx(.74-.25*floatArm)@rz(-.18-floatArm*.68))
    # Gravity keeps the pendant under the gauntlet during overhand swings.
    R[8]=ry(spin)@rz(-.16-.46*floatArm)@rx(.21*sin(u*tau*2)-.35*sway)
    for j in range(4):
        phase=tau*u*2-.83*j
        fk(13+j,rx((-.73*lean if j==0 else 0)+.092+.097*sin(phase)+.057*snap)@
           rz(.064+.123*sin(phase*.5)+.13*sway)@ry(.114*cos(phase*.5)))
    fk(17,rz(.33*idle+.36*floatArm))
    fk(18,rx(-.74*min(1,drop)-.34*airborne)@rz(.21*idle))
    fk(19,rx(-.19*drop)@rz(-.17*idle))
    return np.asarray(R),D
