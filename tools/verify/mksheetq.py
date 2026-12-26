from PIL import Image
def sheet(names,out,cols,bg=(24,24,28),pad=14,maxw=1500):
    ims=[Image.open("/tmp/qimg/%s.png"%n).convert("RGBA") for n in names]
    w=max(i.width for i in ims); h=max(i.height for i in ims)
    rows=(len(ims)+cols-1)//cols
    S=Image.new("RGBA",(cols*(w+pad)+pad,rows*(h+pad)+pad),bg+(255,))
    for k,i in enumerate(ims): S.paste(i,(pad+(k%cols)*(w+pad),pad+(k//cols)*(h+pad)),i)
    if maxw and S.width>maxw: S=S.resize((maxw,int(S.height*maxw/S.width)),Image.LANCZOS)
    S.convert("RGB").save(out)
fns="wifi airplane alarm bluetooth dark data dnd hotspot location rotate sound torch vibrate".split()
sheet([f"qs1_{f}_on" for f in fns],"/tmp/qsheets/tiles_wide_on.png",3)
sheet([f"qs2_{f}_on" for f in fns],"/tmp/qsheets/tiles_square_on.png",5)
sheet([f"qs2_{f}_off" for f in fns],"/tmp/qsheets/tiles_square_off.png",5)
sheet([f"qs4_{f}_off" for f in fns],"/tmp/qsheets/tiles_pill_off.png",3)
sheet([f"qs4_{f}_on" for f in fns[:6]]+[f"qs4_{f}_unk" for f in ("hotspot","data")]+[f"qs4_torch_na",f"qs1_hotspot_unk",f"qs1_torch_na",f"qs2_data_unk"],"/tmp/qsheets/tiles_states.png",3)
sheet([f"alert_1_{r}" for r in ("SILENT","VIBRATE","NORMAL","null")]+[f"volume_1_{p}" for p in ("0","6","30","68","100","null")]+[f"brightness_1_{p}" for p in ("68","noperm","null")],"/tmp/qsheets/sliders_wide.png",3)
sheet([f"alert_2_{r}" for r in ("SILENT","VIBRATE","NORMAL")]+[f"volume_2_{p}" for p in ("0","6","30","68","100","null")]+[f"brightness_2_{p}" for p in ("68","noperm","null")],"/tmp/qsheets/sliders_tall.png",6)
sheet([f"alert_3_{r}" for r in ("SILENT","VIBRATE","NORMAL","null")]+[f"alert_4_{r}" for r in ("SILENT","VIBRATE","NORMAL","null")],"/tmp/qsheets/alert_sq.png",4)
