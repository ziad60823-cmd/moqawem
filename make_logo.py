from PIL import Image, ImageDraw
import math, os
S=1024
# dark background rounded square, single color brain (light blue)
img=Image.new("RGBA",(S,S),(0,0,0,0))
d=ImageDraw.Draw(img)
d.rounded_rectangle([0,0,S,S],radius=220,fill=(10,34,46,255))
cx,cy=512,512
bumps=[(-190,-60,150),(-120,-150,160),(0,-175,175),(130,-150,160),(200,-55,150),
       (-205,60,140),(-110,120,150),(10,140,160),(125,120,150),(205,60,140),(0,-40,230)]
brain=Image.new("RGBA",(S,S),(0,0,0,0)); bd=ImageDraw.Draw(brain)
for dx,dy,r in bumps:
    bd.ellipse([cx+dx-r,cy+dy-r,cx+dx+r,cy+dy+r],fill=(143,227,245,255))
img.alpha_composite(brain)
d=ImageDraw.Draw(img,"RGBA")
dark=(10,34,46,255)
d.line([(cx,cy-300),(cx,cy+255)],fill=dark,width=20)
def squiggle(x,y,w,amp,phase=0):
    pts=[(x+i,y+amp*math.sin(phase+i/38)) for i in range(0,w,6)]
    d.line(pts,fill=dark,width=17,joint="curve")
squiggle(cx-300,cy-140,210,42); squiggle(cx+90,cy-140,210,42,2)
squiggle(cx-320,cy-10,230,46,1); squiggle(cx+90,cy-10,230,46,3)
squiggle(cx-270,cy+125,190,40,2); squiggle(cx+85,cy+125,190,40,0)
out=os.path.expanduser("~/workspace/your_files/rakkez-maaya-apk/qawem-logo-v17.png")
img.save(out)
img.resize((512,512),Image.LANCZOS).save(os.path.expanduser("~/workspace/build/rakkez-maaya-v17/assets/logo.png"))
sizes={"mdpi":48,"hdpi":72,"xhdpi":96,"xxhdpi":144,"xxxhdpi":192}
base=os.path.expanduser("~/workspace/build/rakkez-maaya-v17/res")
for name,sz in sizes.items():
    img.resize((sz,sz),Image.LANCZOS).save(f"{base}/mipmap-{name}/ic_launcher.png")
    m=Image.new("L",(sz,sz),0); ImageDraw.Draw(m).ellipse([0,0,sz,sz],fill=255)
    rnd=Image.new("RGBA",(sz,sz),(0,0,0,0)); rnd.paste(img.resize((sz,sz),Image.LANCZOS),(0,0),m)
    rnd.save(f"{base}/mipmap-{name}/ic_launcher_round.png")
    fg_sz=int(sz*2.25); fg=Image.new("RGBA",(fg_sz,fg_sz),(0,0,0,0))
    inner=img.resize((int(fg_sz*0.72),int(fg_sz*0.72)),Image.LANCZOS)
    fg.paste(inner,((fg_sz-inner.width)//2,(fg_sz-inner.height)//2),inner)
    fg.save(f"{base}/mipmap-{name}/ic_launcher_foreground.png")
print("done",out)
# padlock overlay (simple, dark with light outline) - redraw on top and re-save all
from PIL import Image, ImageDraw
import os
img=Image.open(os.path.expanduser("~/workspace/your_files/rakkez-maaya-apk/qawem-logo-v17.png")).convert("RGBA")
d=ImageDraw.Draw(img,"RGBA")
cx,cy=512,560
# shackle
d.arc([cx-110,cy-260,cx+110,cy-40],start=180,end=360,fill=(10,34,46,255),width=44)
# body
d.rounded_rectangle([cx-150,cy-150,cx+150,cy+170],radius=36,fill=(10,34,46,255),outline=(143,227,245,255),width=14)
# keyhole
d.ellipse([cx-38,cy-50,cx+38,cy+26],fill=(143,227,245,255))
d.polygon([(cx-22,cy+10),(cx+22,cy+10),(cx+34,cy+95),(cx-34,cy+95)],fill=(143,227,245,255))
out=os.path.expanduser("~/workspace/your_files/rakkez-maaya-apk/qawem-logo-v17.png")
img.save(out)
img.resize((512,512),Image.LANCZOS).save(os.path.expanduser("~/workspace/build/rakkez-maaya-v17/assets/logo.png"))
sizes={"mdpi":48,"hdpi":72,"xhdpi":96,"xxhdpi":144,"xxxhdpi":192}
base=os.path.expanduser("~/workspace/build/rakkez-maaya-v17/res")
for name,sz in sizes.items():
    img.resize((sz,sz),Image.LANCZOS).save(f"{base}/mipmap-{name}/ic_launcher.png")
    m=Image.new("L",(sz,sz),0); ImageDraw.Draw(m).ellipse([0,0,sz,sz],fill=255)
    rnd=Image.new("RGBA",(sz,sz),(0,0,0,0)); rnd.paste(img.resize((sz,sz),Image.LANCZOS),(0,0),m)
    rnd.save(f"{base}/mipmap-{name}/ic_launcher_round.png")
    fg_sz=int(sz*2.25); fg=Image.new("RGBA",(fg_sz,fg_sz),(0,0,0,0))
    inner=img.resize((int(fg_sz*0.72),int(fg_sz*0.72)),Image.LANCZOS)
    fg.paste(inner,((fg_sz-inner.width)//2,(fg_sz-inner.height)//2),inner)
    fg.save(f"{base}/mipmap-{name}/ic_launcher_foreground.png")
print("lock done")
