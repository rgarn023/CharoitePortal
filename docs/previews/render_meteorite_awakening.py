"""Owner-approved Meteorite animated boot: contour-matched CCW plasma, crystal lightning and illuminated path.
Next-only asset; no Wine, Android data, game, or prefix access. Native title/audio remain separate.
"""
import math, pathlib, importlib.util, tempfile, subprocess, hashlib, shutil, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy.ndimage import map_coordinates, gaussian_filter
from scipy.interpolate import CubicSpline
ROOT=pathlib.Path(__file__).resolve().parents[2]
OUT=ROOT/'Charoite_C_Energy_Reference_Portal_7s.mp4'
PLASMA=ROOT/'next-generation/assets/charoite_meteorite_plasma_v1.webp'
assert hashlib.sha256(PLASMA.read_bytes()).hexdigest() == 'd17f7fb043ae1928182fcdd1f091e7851d3dd39123b6e9d3bd1138afe0f16ec7', 'Unapproved plasma texture'
spec=importlib.util.spec_from_file_location('portrait',ROOT/'next-generation/make_portrait_boot.py')
mod=importlib.util.module_from_spec(spec);spec.loader.exec_module(mod)
with tempfile.TemporaryDirectory() as t:
    p=pathlib.Path(t)/'art.jpg'
    mod.generate(ROOT/'next-generation/assets/charoite_next_boot_reference.jpg',p)
    base=np.array(Image.open(p).convert("RGB"),dtype=np.uint8)
W,H=960,1840
# Work in original 960x1840 crop coordinates. Original artwork never reprojected.
X0,Y0,X1,Y1=142,480,856,1180; PW,PH=X1-X0,Y1-Y0
bg=base[Y0:Y1,X0:X1].astype(np.float32)
rx,ry=246.,322.
cx,cy=532.,845.
cx-=X0;cy-=Y0
Y,X=np.mgrid[:PH,:PW].astype(np.float32)
R=np.hypot((X-cx)/rx,(Y-cy)/ry)
theta=np.arctan2((Y-cy)/ry,(X-cx)/rx)
def smooth(a,b,x):
    u=np.clip((x-a)/(b-a),0,1);return u*u*(3-2*u)
# Measured inner C silhouette: follow the actual faceted arch, then use
# a gentle free edge through the open gap between its two tips. Unlike the old
# elliptical mask, the vortex's radial geometry itself adopts this contour.
opening=[(368,373),(358,350),(342,327),(318,307),(291,293),(264,288),(237,292),
 (204,307),(179,333),(158,365),(151,401),(156,443),(173,477),(195,507),
 (224,538),(252,562),(278,569),(302,558),(323,538),(337,508),
 (354,480),(367,455),(376,428),(377,402),(373,383)]
control=np.asarray([(2*x-X0,2*y-Y0) for x,y in opening],np.float32)
ctrlx=(control[:,0]-cx)/rx; ctrly=(control[:,1]-cy)/ry
angles=np.arctan2(ctrly,ctrlx);radiuses=np.hypot(ctrlx,ctrly)
order=np.argsort(angles);angles=angles[order];radiuses=radiuses[order]
curve=CubicSpline(np.r_[angles,angles[0]+2*np.pi],np.r_[radiuses,radiuses[0]],bc_type="periodic")
angle_eval=(theta-angles[0])%(2*np.pi)+angles[0]
boundary=np.maximum(.5,curve(angle_eval)).astype(np.float32)
portalR=R/boundary
a=np.linspace(angles[0],angles[0]+2*np.pi,600,endpoint=False)
r=curve(a)
polygon=list(zip(cx+rx*r*np.cos(a),cy+ry*r*np.sin(a)))
mask=Image.new('L',(PW,PH));d=ImageDraw.Draw(mask);d.polygon(polygon,fill=255)
aperture=np.asarray(mask.filter(ImageFilter.GaussianBlur(12)),dtype=np.float32)/255
lower_full=smooth(cy+ry*.32,cy+ry*.83,Y)
alpha=(1-smooth(.82+.075*lower_full,1.12+.065*lower_full,portalR))*aperture
# Large plasma texture with distinct turbulent arms, not the previous smooth energy ribbons.
with Image.open(PLASMA) as im:
    assert im.size == (960,960)
    texture=np.asarray(im.convert('RGB'),dtype=np.float32)
# Source image singularity slightly below center.
texcx,texcy=480.,485.
active=np.where(alpha>.004);rr=portalR[active];tt=theta[active];aa=alpha[active][:,None]
# Real location of crystal rim; broad soft reflected light fades naturally.
rim=[(340,344),(324,320),(299,301),(268,289),(234,286),(199,303),(171,329),(152,368),(150,411),(161,454),(183,493),(208,520),(236,551),(268,565),(294,556),(315,539),(335,509),(346,488)]
rim=np.array([(2*x-X0,2*y-Y0) for x,y in rim],dtype=float)
light=Image.new('L',(PW,PH));ld=ImageDraw.Draw(light);ld.line([tuple(p) for p in rim],fill=200,width=10,joint='curve')
glow=np.asarray(light.filter(ImageFilter.GaussianBlur(22)),dtype=np.float32)/255.
narrow=np.asarray(light.filter(ImageFilter.GaussianBlur(3)),dtype=np.float32)/255.
# Make branched leaders with irregular multi-scale fractal subdivision.
def subdiv(a,b,depth,rng,rough):
    a=np.asarray(a,float);b=np.asarray(b,float)
    if depth==0:return [a,b]
    delta=b-a; normal=np.array([-delta[1],delta[0]])/max(np.linalg.norm(delta),.001)
    m=(a+b)/2+normal*rng.uniform(-rough,rough)
    return subdiv(a,m,depth-1,rng,rough*.55)[:-1]+subdiv(m,b,depth-1,rng,rough*.55)
# Chains branch from crystal into vortex, some run over a facet parallel to the rim.
events=[]
for e,(at,idx,length,tan) in enumerate([(0.72,1,121,-35),(1.21,14,153,-28),(1.85,5,168,25),(2.15,16,116,22),(2.71,3,161,-35),(2.98,8,174,40),(3.44,0,123,28),(3.72,13,152,-24),(4.10,6,185,32),(4.61,2,143,-35),(4.83,15,152,22),(5.31,4,124,28),(5.65,14,108,-30)]):
    rng=np.random.default_rng(66031+e)
    p=rim[idx].copy();inward=np.array([cx,cy])-p;inward/=np.linalg.norm(inward);tangent=np.array([-inward[1],inward[0]])
    q=p+length*inward+tan*tangent
    main=subdiv(p,q,6,rng,length*.16)
    branches=[]
    for j in [10,19,29,40,50]:
        bp=main[j];sign=rng.choice([-1,1])
        end=bp+inward*rng.uniform(15,53)+tangent*sign*rng.uniform(20,51)
        branches.append((j,subdiv(bp,end,4,rng,rng.uniform(6,15))))
    events.append((at,np.asarray(main),branches))
def lightning(t,phase):
    # Every branch shares the source root, and brightness follows a rising leader
    # and slower decay. A broad illuminated corona and tiny white core.
    im=Image.new('L',(PW,PH));draw=ImageDraw.Draw(im)
    for i,(at,main,branches) in enumerate(events):
        dt=t-at
        if not -.10<=dt<=.34:continue
        env=float(smooth(-.10,.018,dt)*(1-smooth(.10,.34,dt)))*phase
        if env<.01:continue
        reveal=float(smooth(-.10,.025,dt))
        n=max(2,min(len(main),round(reveal*len(main))))
        pulse=.87+.13*math.sin(55*dt+i*2)
        draw.line([tuple(v) for v in main[:n]],fill=int(245*env*pulse),width=3,joint='curve')
        for j,branch in branches:
            if j<n:
                bcount=max(2,min(len(branch),int((n-j)/11*len(branch))))
                draw.line([tuple(v) for v in branch[:bcount]],fill=int(162*env*pulse),width=1)
    a=np.asarray(im,dtype=np.float32)/255.
    return a
# Back-trace a contracting counterclockwise flow to the traced crystal rim.
# All plasma derives from the same turbulent photographic texture as the
# vortex. No drawn lines, streaks, beads, or separate vector shapes.
rim_angle=np.unwrap(np.arctan2((rim[:,1]-cy)/ry,(rim[:,0]-cx)/rx))
rim_radius=np.hypot((rim[:,0]-cx)/rx,(rim[:,1]-cy)/ry)
# Add extrapolated endpoints to permit a smooth lookup outside the C.
def wrap(a):
    return (a+2*np.pi)%(2*np.pi)-2*np.pi
def radius_at(a):
    return np.interp(wrap(a),rim_angle[::-1],rim_radius[::-1],left=.73,right=.82)
# Voronoi-like hand-traced root arc, not a uniform ring emitter.
flow_idx=np.where((R>.023)&(R<1.10)&(aperture>.015))
flow_r=R[flow_idx];flow_theta=theta[flow_idx]
age=np.maximum(0,-np.log(np.maximum(flow_r,.025)))/1.10
for _ in range(4):
    source_theta=wrap(flow_theta+1.32*age+.10*age*age)
    radius0=radius_at(source_theta)
    age=np.maximum(0,np.log(radius0/np.maximum(flow_r,.025)))/1.10
source_theta=wrap(flow_theta+1.32*age+.10*age*age)
radius0=radius_at(source_theta)
angular_mask=smooth(-5.68,-5.42,source_theta)*(1-smooth(-.99,-.76,source_theta))
lower_origin=smooth(-5.68,-5.26,source_theta)*(1-smooth(-3.88,-3.45,source_theta))
radial_mask=(1-smooth(radius0*.96,radius0*1.045,flow_r))*smooth(.025,.12,flow_r)
root_mask=angular_mask*radial_mask*aperture[flow_idx]
# Broad, uneven plumes emerge from the facets instead of a set of parallel lines.
broad_plume=.55+.45*(.5+.5*np.cos(source_theta*4.4+.75*np.cos(source_theta*2.3)))
broad_plume=np.maximum(broad_plume,.82*lower_origin)
def energy_from_crystal(t,act,phase,scene):
    # Time of departure from the crystal. This advancing time front makes
    # plasma actually flow inward, rather than fading a static spiral on.
    departure=t-age/1.78-.08+.21*lower_origin
    front=smooth(-.20,.32,departure)
    # Once the central vortex forms, the same plasma becomes a seamless feeder.
    amp=act*(1-.44*smooth(2.65,4.3,t))
    # Sample the very same plasma texture in a continuously advected polar field.
    # Slow varying turbulence moves through each volume, rather than hard strokes.
    turbul=.12*np.sin(3.5*source_theta+departure*2.4)+.08*np.sin(8*source_theta-departure*3.1)
    phi=source_theta+turbul
    sr=305.+106.*np.sin(departure*2.0+1.4*np.sin(source_theta*2.3)) + 28.*np.sin(departure*4.7+source_theta*5.5)
    sx=texcx+sr*np.cos(phi);sy=texcy+sr*np.sin(phi)
    plasma=np.stack([map_coordinates(texture[:,:,c],[sy,sx],order=1,mode='reflect',prefilter=False) for c in range(3)],axis=-1)
    # Actual violet-white wisps in the texture are the emissive part; dark gas
    # fades into the underlying scene instead of adding an unrelated black layer.
    lumin=(plasma[:,0]*.23+plasma[:,1]*.25+plasma[:,2]*.52)/255
    pulse=.72+.28*np.sin(departure*6.7+source_theta*3.8)**2
    volume=np.clip((lumin-.14)*1.6,0.,1.)
    weight=np.clip(root_mask*front*broad_plume*pulse*amp*volume*(1+1.35*lower_origin),0,1.15)
    # Screen-like light compositing with a warm violet tint that shares the
    # portal texture's actual color; feathered broad plumes with fine internal detail.
    rgb=np.zeros((PH,PW,3),np.float32)
    target=scene[flow_idx]
    light_color=np.clip(plasma*.95+np.array([43.,0.,36.],np.float32),0,255)/255
    rgb[flow_idx]=(255-target)*light_color*weight[:,None]*1.40
    # A weak diffuse light spill from the wisps, kept inside the aperture.
    a=np.zeros((PH,PW),np.float32);a[flow_idx]=weight
    blur=gaussian_filter(a,5)
    rgb+=blur[:,:,None]*np.array([35.,8.,65.],np.float32)
    # A short lived singularity ignition as the advancing current converges.
    ignite=float(smooth(.80,1.38,t)*(1-smooth(1.58,2.2,t)))
    core=np.exp(-((X-cx)**2+(Y-cy)**2)/(2*19**2))*ignite
    rgb+=core[:,:,None]*np.array([91,25,168],np.float32)
    return rgb

FLOOR_Y=1156
floor=base[FLOOR_Y:].astype(np.float32)
fh=H-FLOOR_Y
fy,fx=np.mgrid[0:fh,0:W].astype(np.float32)
depth=fy/max(1,fh-1)
# Hand trace polished walkway; avoid illuminating surrounding cliff faces.
path_pts=[(143,578),(338,578),(377,602),(409,629),(415,650),
          (390,670),(372,695),(390,736),(412,796),(430,920),
          (55,920),(66,797),(89,736),(104,695),(86,670),(64,650),
          (74,629),(106,602)]
path_mask=Image.new('L',(W,fh));pd=ImageDraw.Draw(path_mask)
pd.polygon([(2*x,max(0,2*y-FLOOR_Y)) for x,y in path_pts],fill=255)
path_mask=np.asarray(path_mask.filter(ImageFilter.GaussianBlur(24)),dtype=np.float32)/255
floor_luma=(floor[:,:,0]*.28+floor[:,:,1]*.32+floor[:,:,2]*.4)/255
# Existing bright tiles, gold inlays and reflections receive stronger light.
highlight=smooth(.22,.78,floor_luma)
center=np.exp(-((fx-480)/(115+250*depth))**2)
def illuminate_floor(t,act,phase,out):
    # Reflected waves travel from the foreground toward the gateway, soft and
    # broad enough to read as illumination instead of drawn stripes.
    wave=(.5+.5*np.cos(2*np.pi*(depth*1.18+t*.52)))**3
    source=(.52+.48*(1-depth))*(.78+.22*np.sin(t*2.2)**2)
    strength=path_mask*act*(.16+.18*center+.17*highlight+.24*wave*center)*source
    # Violet-white spill brightens the actual polished facets while preserving
    # texture and the natural gold tones in the existing path.
    reflected=(255-floor)*np.array([.76,.40,1.0],np.float32)
    lit=floor+reflected*strength[:,:,None]
    out[FLOOR_Y:]=np.uint8(np.clip(lit,0,255))

def render(t):
    phase=float(smooth(1.05,1.85,t)*(1-smooth(5.4,6.65,t)))
    growth=float(.07+.93*smooth(1.22,3.05,t))
    act=float(smooth(.08,.72,t)*(1-smooth(5.65,6.75,t)))
    scene=bg.copy()
    # Portal opens gradually and stays visibly present until the final fade.
    if phase>0:
        # Rotation plus smoothly varying differential orbital shear. Preserve the
        # recognizable wisps instead of repeatedly twisting them into uniform rings.
        rot=tt+.83*t+.62*np.maximum(0,1-rr)**1.27
        radial=rr/growth*(.91+.025*math.sin(t*1.2))
        sx=texcx+468*radial*np.cos(rot);sy=texcy+468*radial*np.sin(rot)
        warped=np.stack([map_coordinates(texture[:,:,c],[sy,sx],order=1,mode='reflect',prefilter=False) for c in range(3)],axis=-1)
        # Slight organic pulsing, strong dark core and detailed plasma without
        # painted neon or the previous thirty-two overlaid light ribbons.
        gain=.93+.07*math.sin(t*2.1)
        warped=np.clip(warped*gain,0,255)
        # Outer plasma blends with the real rim using transmitted and
        # emissive light, preserving the deep central singularity. The boundary
        # has no opaque solid ring; finer cloudy texture diffuses into the C.
        relative=rr/np.maximum(.01,growth)
        lower_angle=smooth(.25,.90,np.sin(tt))
        edge_blend=(smooth(.59,.97,relative)*(.92-.35*lower_angle))[:,None]
        backdrop=scene[active]
        luminous=255-(255-backdrop)*(1-np.clip(warped/255,0,1)*.79)
        warped=warped*(1-edge_blend)+luminous*edge_blend
        # Soft, wider peripheral opacity lets the original light shine through.
        a=aa*phase*(1-smooth((.81+.08*lower_angle)*growth,(1.125+.05*lower_angle)*growth,rr))[:,None]
        scene[active]=backdrop*(1-a)+warped*a
    if act>0:
        # Volumetric light spill on the actual crystal plus soft dynamic rim
        # caustics. Keep the detailed crystal faces readable.
        ripple=.65+.25*np.sin(theta*4.3-t*3.2)+.10*np.sin(theta*9.1-t*4.8)
        reflected=glow*act*ripple
        scene+=reflected[:,:,None]*np.array([105,34,185],np.float32)
        scene+=narrow[:,:,None]*(act*.70*ripple)[:,:,None]*np.array([116,44,205],np.float32)
        scene+=energy_from_crystal(t,act,phase,scene)
        strike=lightning(t,act)
        if strike.max()>0:
            # Local illumination and soft plasma bloom, not a solid neon outline.
            far=gaussian_filter(strike,9); mid=gaussian_filter(strike,3.0); near=gaussian_filter(strike,.65)
            scene+=far[:,:,None]*np.array([190,50,255],np.float32)*3.4
            scene+=mid[:,:,None]*np.array([170,50,254],np.float32)*2.3
            a=np.clip(near*.93,0,.94)
            scene=scene*(1-a[:,:,None])+a[:,:,None]*np.array([249,213,255],np.float32)
    out=base.copy();out[Y0:Y1,X0:X1]=np.uint8(np.clip(scene,0,255))
    illuminate_floor(t,act,phase,out)
    return out

def verify_frames():
    # The artwork is fully restored before Android dismisses the splash.
    assert base.shape == (1840,960,3)
    assert np.array_equal(render(0),base)
    assert np.array_equal(render(419/60),base)
    middle=render(3.1)
    assert middle.shape == base.shape and middle.dtype == np.uint8
    assert np.count_nonzero(np.any(middle[Y0:1140]!=base[Y0:1140],axis=2)) > 10000
    assert np.count_nonzero(np.any(middle[FLOOR_Y:]!=base[FLOOR_Y:],axis=2)) > 10000
    # Pixels outside the animated scene are unchanged, no baked native title.
    assert np.array_equal(middle[:Y0],base[:Y0])
    print("CHAROITE_METEORITE_CONTOUR_PATH_FRAME_CHECK=PASS")


def main():
    verify_frames()
    if sys.argv[1:] == ["--check"]:
        return
    if len(sys.argv) != 1 or OUT.exists():
        raise SystemExit("Require fresh output, or --check")
    ffmpeg=shutil.which("ffmpeg")
    if not ffmpeg:
        import imageio_ffmpeg
        ffmpeg=imageio_ffmpeg.get_ffmpeg_exe()
    command=[ffmpeg,'-n','-loglevel','error','-f','rawvideo','-pix_fmt','rgb24',
             '-s','960x1840','-r','60','-i','-','-c:v','libx264','-preset','fast',
             '-threads','4','-crf','17','-pix_fmt','yuv420p','-an','-movflags','+faststart',str(OUT)]
    p=subprocess.Popen(command,stdin=subprocess.PIPE)
    try:
        for f in range(420):
            p.stdin.write(render(f/60).tobytes())
        p.stdin.close()
        if p.wait()!=0 or OUT.stat().st_size < 150000:
            raise RuntimeError("Meteorite boot encoding failed")
    finally:
        if p.poll() is None:
            p.kill()
            p.wait()
    print("CHAROITE_METEORITE_960X1840_60FPS_7S=PASS")

if __name__ == "__main__":
    main()
