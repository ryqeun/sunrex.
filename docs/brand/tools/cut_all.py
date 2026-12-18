"""Re-cuts the app's Sunrex art from the sheets: python3 docs/brand/tools/cut_all.py (needs Pillow, numpy, scipy)."""
import os, sys
sys.path.insert(0, os.path.dirname(__file__))
from cut import cut, save
from PIL import Image
ROOT=os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
B=ROOT+'/docs/brand/'
OUT=ROOT+'/app/src/main/res/drawable-xxhdpi/'
A=B+'03-expressions-a-dry-light.png'; X=B+'04-expressions-b-dark-absurd.png'; P=B+'05-poses-actions.png'
def g(r,c,cols=4,rows=3,W=1254,H=1254): 
    cw,ch=W/cols,H/rows; return (int(c*cw)+2,int(r*ch)+2,int((c+1)*cw)-2,int((r+1)*ch)-2)
jobs={
 'grin':(A,g(1,0)),'proud':(A,g(1,1)),'confused':(A,g(1,2)),'really':(A,g(2,3)),
 'sweat':(A,g(2,0)),'yawn':(A,g(2,1)),'giggle':(A,g(2,2)),
 'panic':(X,g(1,0)),'glee':(X,g(2,3)),
 'run':(P,g(0,1,4,3,1536,1024)),'sleeping':(P,g(0,3,4,3,1536,1024)),
}
for k,(s,b) in jobs.items():
    cut(s,b,OUT+'sunrex_%s.webp'%k)
# The first five were cut by hand earlier: only shrunk to the same size and palette.
for k in ['deadpan','roar','mug','phone_sit','betrayed']:
    f=OUT+'sunrex_%s.webp'%k; im=Image.open(f).convert('RGBA')
    if im.height > 360: save(im.resize((round(im.width*360/im.height),360),Image.LANCZOS), f)
