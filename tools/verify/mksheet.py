import sys
from PIL import Image
def sheet(names,out,cols,bg=(24,24,28),pad=16,maxw=1500):
    ims=[Image.open(n).convert("RGBA") for n in names]
    w=max(i.width for i in ims); h=max(i.height for i in ims)
    rows=(len(ims)+cols-1)//cols
    S=Image.new("RGBA",(cols*(w+pad)+pad,rows*(h+pad)+pad),bg+(255,))
    for k,i in enumerate(ims):
        S.paste(i,(pad+(k%cols)*(w+pad),pad+(k//cols)*(h+pad)),i)
    if maxw and S.width>maxw: S=S.resize((maxw,int(S.height*maxw/S.width)),Image.LANCZOS)
    S.convert("RGB").save(out)
d="/tmp/rimg/"
sc=sys.argv[1]
wide=["wx_forecast6","wx_forecast2","wx_forecast3","wx_forecast4","wx_weather3","wx_bar"]
sq=["wx_uv3","wx_aq3","wx_weather5","wx_weather1","wx_list","wx_big_icon","wx_aq2","wx_uv2"]
pl=["wx_aq_pill","wx_uv_pill","wx_sunrise","wx_sunset"]
sheet([d+"%s__%s.png"%(sc,n) for n in wide],"/tmp/sheets/%s_wide.png"%sc,2)
sheet([d+"%s__%s.png"%(sc,n) for n in sq],"/tmp/sheets/%s_square.png"%sc,4)
sheet([d+"%s__%s.png"%(sc,n) for n in pl],"/tmp/sheets/%s_pill.png"%sc,2,maxw=1100)
