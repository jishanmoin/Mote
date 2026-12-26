"""Decodes the QR widget designs as RENDERED (both looks) with ZXing-C++: proves the picture on the home screen scans."""
import sys, zxingcpp, numpy as np
from PIL import Image
d = sys.argv[1]
exp = {"qr_dark": "https://example.com/pay?ref=MOTE-1234", "qr_dark_wifi": "WIFI:T:WPA;S:Home;P:secret1234;;",
       "qr_light": "https://example.com/pay?ref=MOTE-1234", "qr_light_wifi": "WIFI:T:WPA;S:Home;P:secret1234;;"}
ok = 0
for n, t in exp.items():
    r = zxingcpp.read_barcodes(np.array(Image.open(f"{d}/{n}.png").convert("L")), formats=zxingcpp.BarcodeFormat.QRCode)
    good = bool(r) and r[0].text == t
    ok += good
    if not good: print("  FAILED", n)
print(f"rendered widget QR images decoded: {ok}/{len(exp)}")
sys.exit(0 if ok == len(exp) else 1)
