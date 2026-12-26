from PIL import Image, ImageDraw
import os
def sheet(names,out,cols,bg=(24,24,28),pad=14,maxw=1500):
    ims=[Image.open("/tmp/himg/%s.png"%n).convert("RGBA") for n in names]
    w=max(i.width for i in ims); h=max(i.height for i in ims)
    rows=(len(ims)+cols-1)//cols
    S=Image.new("RGBA",(cols*(w+pad)+pad,rows*(h+pad)+pad),bg+(255,))
    for k,i in enumerate(ims): S.paste(i,(pad+(k%cols)*(w+pad),pad+(k//cols)*(h+pad)),i)
    if maxw and S.width>maxw: S=S.resize((maxw,int(S.height*maxw/S.width)),Image.LANCZOS)
    S.convert("RGB").save(out)
sq=["steps_segments","steps_block","steps_dots","steps_goal"]
sheet([f"{d}_{s}" for s in ("mid","zero","done") for d in sq],"/tmp/hsheets/steps_sq.png",4)
sheet([f"steps_pill_{s}" for s in ("mid","zero","done","big","perm","nosensor","noreading")],"/tmp/hsheets/steps_pill.png",2)
sheet([f"{d}_{s}" for s in ("perm","nosensor","noreading") for d in sq[:2]],"/tmp/hsheets/steps_na.png",3)
wq=["water_1","water_2","water_dots"]
sheet([f"{d}_{s}" for s in ("half","zero","done","odd") for d in wq]+[f"water_pill_{s}" for s in ("half","zero","done","odd")],"/tmp/hsheets/water.png",3)
bd=["buds_2","buds_volume","buds_circle","buds_arc","buds_bar","buds_case"]
for s in ("conn_batt","conn_na","disc","off","conn_long","conn_low","conn_nameless","nobt"):
    sheet([f"{d}_{s}" for d in bd],f"/tmp/hsheets/bt_{s}.png",3)
