"""Decodes every symbol written by QrDump.kt with two independent readers (ZXing-C++ and OpenCV)."""
import json, sys
import numpy as np, cv2, zxingcpp

def render(rows, module=8, quiet=4):
    n = len(rows)
    img = np.full(((n + 2 * quiet) * module,) * 2, 255, np.uint8)
    for y, r in enumerate(rows):
        for x, c in enumerate(r):
            if c == '1':
                img[(y + quiet) * module:(y + quiet + 1) * module, (x + quiet) * module:(x + quiet + 1) * module] = 0
    return img

def zx(img):
    res = zxingcpp.read_barcodes(img, formats=zxingcpp.BarcodeFormat.QRCode)
    return res[0].text if res else None

det = cv2.QRCodeDetector()
total = zx_bad = cv_ok = 0
bad = []
for line in open(sys.argv[1]):
    o = json.loads(line); total += 1
    img = render(o["rows"])
    if zx(img) != o["text"]:
        zx_bad += 1; bad.append((o["name"], o["version"], o["ecc"]))
    t, _, _ = det.detectAndDecode(img)
    if t == o["text"]: cv_ok += 1
print(f"ZXing-C++: {total - zx_bad}/{total} symbols decoded to the exact input text")
print(f"OpenCV   : {cv_ok}/{total} (OpenCV's detector is known to miss dense symbols; informational only)")
for b in bad[:20]: print("  ZXING FAILED", b)
sys.exit(1 if bad else 0)
