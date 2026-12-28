# Собирает крылья: python3 tools/wings.py <папка assets/wings из пака>
import json, math, os, shutil, sys, glob
from PIL import Image
OUT='src/main/resources/assets/nightvisual/'
def rot(p,piv,r):
    x,y,z=(p[i]-piv[i] for i in range(3)); a,b,c=(math.radians(v) for v in r)
    y,z=y*math.cos(a)-z*math.sin(a), y*math.sin(a)+z*math.cos(a)
    x,z=x*math.cos(b)+z*math.sin(b), -x*math.sin(b)+z*math.cos(b)
    x,y=x*math.cos(c)-y*math.sin(c), x*math.sin(c)+y*math.cos(c)
    return [x+piv[0],y+piv[1],z+piv[2]]
def faces(geo):
    g=geo['minecraft:geometry'][0]; d=g['description']; bones={b['name']:b for b in g['bones']}
    for b in g['bones']:
        for q in b.get('cubes',[]):
            o,s=q['origin'],q['size']; i=q.get('inflate',0)
            x1,x2=-(o[0]+s[0])-i,-o[0]+i; y1,y2=o[1]-i,o[1]+s[1]+i; z1,z2=o[2]-i,o[2]+s[2]+i
            F={'north':[(x2,y2,z1),(x1,y2,z1),(x1,y1,z1),(x2,y1,z1)],'south':[(x1,y2,z2),(x2,y2,z2),(x2,y1,z2),(x1,y1,z2)]}
            uv=q.get('uv',{})
            if isinstance(uv,list):
                u,v=uv; w,h,dp=(int(n) for n in s)
                uv={'north':{'uv':[u+dp,v+dp],'uv_size':[w,h]},'south':{'uv':[u+dp*2+w,v+dp],'uv_size':[w,h]}}
            for n,pts in F.items():
                if n not in uv: continue
                pts=[list(p) for p in pts]
                chain=([q] if 'rotation' in q else [])
                k=b
                while k: chain.append(k); k=bones.get(k.get('parent'))
                for t in chain:
                    if 'rotation' in t:
                        pv=t.get('pivot',[0,0,0]); r=t['rotation']
                        pts=[rot(p,[-pv[0],pv[1],pv[2]],[-r[0],-r[1],r[2]]) for p in pts]
                yield pts,uv[n]['uv'],uv[n]['uv_size'],d
def preview(geo,tex):
    fs=list(faces(geo)); S=128
    xs=[p[0] for f in fs for p in f[0]]; ys=[p[1] for f in fs for p in f[0]]
    k=(S-10)/max(max(xs)-min(xs),max(ys)-min(ys),1); cx=(max(xs)+min(xs))/2; cy=(max(ys)+min(ys))/2
    img=Image.new('RGBA',(S,S))
    for pts,uv,sz,d in sorted(fs,key=lambda f:sum(p[2] for p in f[0])):
        s=tex.width/d['texture_width']
        u,v,w,h=uv[0]*s,uv[1]*s,sz[0]*s,sz[1]*s
        P=[(S/2-(p[0]-cx)*k, S/2-(p[1]-cy)*k) for p in pts]
        (ax,ay),(bx,by),(dx,dy)=P[0],P[1],P[3]
        det=(bx-ax)*(dy-ay)-(dx-ax)*(by-ay)
        if abs(det)<0.5 or not w or not h: continue
        a,b=(dy-ay)/det,-(dx-ax)/det; c,e=-(by-ay)/det,(bx-ax)/det
        part=tex.transform((S,S),Image.AFFINE,(a*w,b*w,u-(a*ax+b*ay)*w, c*h,e*h,v-(c*ax+e*ay)*h),Image.NEAREST)
        mask=Image.new('L',(S,S)); from PIL import ImageDraw, ImageChops
        ImageDraw.Draw(mask).polygon(P,fill=255)
        part.putalpha(ImageChops.multiply(part.getchannel('A'),mask)); img.alpha_composite(part)
    return img
names=[]
os.makedirs(OUT+'textures/wings/preview',exist_ok=True); os.makedirs(OUT+'wings',exist_ok=True)
for f in sorted(glob.glob(sys.argv[1]+'/*/geometry.json')):
    d=os.path.dirname(f); i=os.path.basename(d).lower()
    meta=json.load(open(d+'/meta.json',encoding='utf-8-sig')); geo=json.load(open(f,encoding='utf-8-sig'))
    os.makedirs(OUT+'wings/'+i,exist_ok=True)
    for n in ('geometry.json','animation.json'): shutil.copy(d+'/'+n,OUT+'wings/'+i+'/'+n)
    shutil.copy(d+'/texture.png',OUT+'textures/wings/'+i+'.png')
    preview(geo,Image.open(d+'/texture.png').convert('RGBA')).save(OUT+'textures/wings/preview/'+i+'.png')
    names.append('%s|%s|%s'%(i,meta.get('display_name_ru',i),meta.get('display_name_en',i)))
open(OUT+'wings/list.txt','w',encoding='utf-8').write('\n'.join(names)+'\n')
