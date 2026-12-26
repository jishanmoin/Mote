import sys
from PIL import Image
def sheet(names,out,cols,bg=(24,24,28),pad=16,maxw=1500):
    ims=[Image.open("/tmp/pimg/%s.png"%n).convert("RGBA") for n in names]
    w=max(i.width for i in ims); h=max(i.height for i in ims)
    rows=(len(ims)+cols-1)//cols
    S=Image.new("RGBA",(cols*(w+pad)+pad,rows*(h+pad)+pad),bg+(255,))
    for k,i in enumerate(ims): S.paste(i,(pad+(k%cols)*(w+pad),pad+(k//cols)*(h+pad)),i)
    if maxw and S.width>maxw: S=S.resize((maxw,int(S.height*maxw/S.width)),Image.LANCZOS)
    S.convert("RGB").save(out)
sheet(["card_photo","card_initial","card_one_link","card_longname","card_empty","year"],"/tmp/psheets/wide1.png",2)
sheet(["habit","habit_done","habit_none","habit_empty","plate_wide","plate_wide_3","plate_wide_long"],"/tmp/psheets/wide2.png",2)
sheet(["cd_birthday","cd_birthday_yearly","cd_birthday_today","cd_birthday_past","cd_birthday_empty","cd_anniversary","cd_anniversary_yearly","cd_anniversary_today"],"/tmp/psheets/sq1.png",4)
sheet(["event_bar","event_bar_yearly","event_bar_today","event_bar_empty","plate_square","plate_square_2","bookmarks","bookmarks_two","bookmarks_empty"],"/tmp/psheets/sq2.png",5)
sheet(["qr_dark","qr_dark_wifi","qr_dark_bad","qr_light","qr_light_wifi","qr_light_empty"],"/tmp/psheets/qr.png",3)
