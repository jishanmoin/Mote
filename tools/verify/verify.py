import os, re, sys, glob
from lxml import etree
import tree_sitter_kotlin as tsk
from tree_sitter import Language, Parser
root="/home/claude/Mote/app/src/main"
parser=Parser(Language(tsk.language()))
bad=0
kts=[]
for p in glob.glob(root+"/java/**/*.kt", recursive=True):
    src=open(p,'rb').read()
    tree=parser.parse(src)
    def errs(n,acc):
        if n.type=="ERROR" or n.is_missing: acc.append(n)
        for c in n.children: errs(c,acc)
    acc=[]; errs(tree.root_node,acc)
    if acc:
        bad+=1
        for n in acc[:3]: print("SYNTAX", os.path.relpath(p,root), n.start_point[0]+1, src[n.start_byte:n.start_byte+60])
    kts.append(p)
print("kotlin files:",len(kts),"with syntax problems:",bad)
# XML
xb=0
for p in glob.glob(root+"/**/*.xml", recursive=True):
    try: etree.parse(p)
    except Exception as e: xb+=1; print("XML",p,e)
print("xml ok" if xb==0 else "xml bad %d"%xb)
# resources defined
res={}
for kind in ("drawable","layout","xml","mipmap","values"):
    pass
defined={"font":set(),"drawable":set(),"layout":set(),"xml":set(),"mipmap":set(),"string":set(),"id":set(),"color":set(),"style":set()}
for p in glob.glob(root+"/res/**/*",recursive=True):
    if os.path.isfile(p):
        d=os.path.basename(os.path.dirname(p)).split("-")[0]
        n=os.path.splitext(os.path.basename(p))[0]
        if d in defined and d!="string": defined[d].add(n)
        if d=="values":
            t=open(p,encoding="utf-8").read()
            for m in re.finditer(r'<string name="([^"]+)"',t): defined["string"].add(m.group(1))
            for m in re.finditer(r'<color name="([^"]+)"',t): defined["color"].add(m.group(1))
            for m in re.finditer(r'<style name="([^"]+)"',t): defined["style"].add(m.group(1).replace(".","_"))
for p in glob.glob(root+"/res/layout/*.xml"):
    for m in re.finditer(r'@\+id/(\w+)',open(p).read()): defined["id"].add(m.group(1))
miss=0
for p in kts:
    t=open(p).read()
    for m in re.finditer(r'\bR\.(drawable|layout|xml|mipmap|string|id|color|font)\.(\w+)',t):
        if m.group(2) not in defined[m.group(1)]: miss+=1; print("MISSING R.",m.group(1),m.group(2),os.path.basename(p))
for p in glob.glob(root+"/**/*.xml",recursive=True):
    t=open(p,encoding="utf-8").read()
    for m in re.finditer(r'@(drawable|layout|xml|mipmap|string|color|font)/(\w+)',t):
        if m.group(2) not in defined[m.group(1)] and not m.group(2).startswith("glance_"): miss+=1; print("MISSING @",m.group(1),m.group(2),os.path.basename(p))
    for m in re.finditer(r'@style/([\w.]+)',t):
        if m.group(1).replace(".","_") not in defined["style"]: miss+=1; print("MISSING style",m.group(1))
print("missing resource refs:",miss)
# manifest classes
man=open(root+"/AndroidManifest.xml").read()
allsrc="\n".join(open(p).read() for p in kts)
cm=0
for m in re.finditer(r'android:name="(\.[\w.]+)"',man):
    cls=m.group(1).split(".")[-1]
    if not re.search(r'\bclass '+cls+r'\b',allsrc): cm+=1; print("MANIFEST class missing",m.group(1))
print("manifest class problems:",cm)

# ---------------- glass widgets / weather: configuration and update logic ----------------
import xml.dom.minidom as _md
gl=0
man_dom=_md.parse(root+"/AndroidManifest.xml")
recv={}
for r in man_dom.getElementsByTagName("receiver"):
    n=r.getAttribute("android:name")
    for md in r.getElementsByTagName("meta-data"):
        if md.getAttribute("android:name")=="android.appwidget.provider": recv[n]=md.getAttribute("android:resource")
strings_txt=open(root+"/res/values/strings.xml",encoding="utf-8").read()
gw=open(root+"/java/com/mote/app/features/glass/GlassWidget.kt").read()
SENSOR={"STEPS_PILL","STEPS_SQUARE","WATER_SQUARE","WATER_PILL","BLUETOOTH_BUDS"}
PERSONAL={"PERSONAL_CARD","COUNTDOWN","EVENT_COUNTDOWN","TEXT_PLATE_WIDE","TEXT_PLATE_SQUARE","HABIT_STREAK","YEAR_PROGRESS","QR_CODE","BOOKMARKS"}
kinds=re.findall(r'^\s+(\w+)\("[^"]+",\s*\S+,\s*(\w+)::class\.java',gw,re.M)
print("glass kinds found:",len(kinds))
for kind,cls in kinds:
    key=".features.glass."+cls
    if key not in recv: gl+=1; print("GLASS receiver not in manifest:",cls); continue
    xml_name=recv[key].replace("@xml/","")
    path=root+"/res/xml/"+xml_name+".xml"
    if not os.path.exists(path): gl+=1; print("GLASS provider xml missing:",xml_name); continue
    t=open(path).read()
    want_cfg="PersonalConfigActivity" if kind in PERSONAL else ("SensorConfigActivity" if kind in SENSOR else ("QsConfigActivity" if kind.startswith("QS_") else "GlassConfigActivity"))
    if f'android:configure="com.mote.app.features.glass.{want_cfg}"' not in t: gl+=1; print("GLASS provider has wrong/no config activity:",xml_name)
    if kind in PERSONAL and 'updatePeriodMillis="0"' not in t: gl+=1; print("PERSONAL widget must not poll (updatePeriodMillis=0):",xml_name)
    if "reconfigurable" not in t: gl+=1; print("GLASS provider not reconfigurable:",xml_name)
    per=int(re.search(r'updatePeriodMillis="(\d+)"',t).group(1))
    if per not in (0,) and per<1800000: gl+=1; print("GLASS update period below 30 min:",xml_name,per)
    if kind in SENSOR and per not in (0,1800000): gl+=1; print("SENSOR update period unexpected:",xml_name,per)
    if kind.startswith("WATER") and per!=0: gl+=1; print("WATER widget must not poll:",xml_name)
    if kind.startswith("WEATHER") and per not in (0,1800000): gl+=1; print("GLASS weather update period unexpected:",xml_name,per)
    for m in re.finditer(r'@string/(\w+)',t):
        if f'name="{m.group(1)}"' not in strings_txt: gl+=1; print("GLASS string missing:",m.group(1))
    lab=[r for r in man_dom.getElementsByTagName("receiver") if r.getAttribute("android:name")==key][0].getAttribute("android:label")
    if lab.startswith("@string/") and f'name="{lab[8:]}"' not in strings_txt: gl+=1; print("GLASS label missing:",lab)
for cls in ("GlassConfigActivity","WxRefreshActivity","GlassMidnightReceiver","PersonalConfigActivity","SensorConfigActivity"):
    if ".features.glass."+cls not in re.findall(r'android:name="(\.features\.glass\.\w+)"',man): gl+=1; print("GLASS manifest entry missing:",cls)
# weather permissions: coarse location only, never background/fine
for bad in ("ACCESS_BACKGROUND_LOCATION","ACCESS_FINE_LOCATION"):
    if bad in man: gl+=1; print("GLASS forbidden permission present:",bad)
if "ACCESS_COARSE_LOCATION" not in man: gl+=1; print("GLASS coarse location permission missing")
# widgets must never touch the network: only the repository/worker may
for f in glob.glob(root+"/java/com/mote/app/features/glass/*.kt"):
    n=os.path.basename(f)
    if n!="WxData.kt" and re.search(r'HttpURLConnection|openConnection',open(f).read()): gl+=1; print("GLASS network access outside WxData.kt:",n)
# fonts referenced by glass layouts/code exist, are TTF and subsets carry digits
from_fonts=set(re.findall(r'@font/(\w+)',"".join(open(p,encoding="utf-8").read() for p in glob.glob(root+"/res/layout/glass_*.xml"))))
from_fonts|=set(re.findall(r'R\.font\.(\w+)',"".join(open(f).read() for f in glob.glob(root+"/java/com/mote/app/features/glass/*.kt"))))
for fnt in from_fonts:
    fp=root+f"/res/font/{fnt}.ttf"
    if not os.path.exists(fp): gl+=1; print("GLASS font file missing:",fnt)
    elif open(fp,"rb").read(4) not in (b"\x00\x01\x00\x00",b"true"): gl+=1; print("GLASS font is not TrueType:",fnt)
print("glass fonts referenced:",len(from_fonts))
print("glass/weather config problems:",gl)

# ---------------- Phase 2D: personalise and productivity ----------------
pp=0
gdir=root+"/java/com/mote/app/features/glass/"
found={k for k,_ in kinds}
if not PERSONAL<=found: pp+=1; print("PERSONAL kinds missing from GlassKind:",PERSONAL-found)
print("personal kinds registered:",len(PERSONAL&found),"of",len(PERSONAL))
# editor activity is exported (launcher binds it) and handles APPWIDGET_CONFIGURE
pa=re.search(r'<activity\s+android:name="\.features\.glass\.PersonalConfigActivity"(.*?)</activity>',man,re.S)
if not pa or 'android:exported="true"' not in pa.group(1) or "APPWIDGET_CONFIGURE" not in pa.group(1): pp+=1; print("PERSONAL editor manifest entry wrong")
# FileProvider only for the QR cache folder
fp=re.search(r'<provider\s+android:name="androidx\.core\.content\.FileProvider"(.*?)</provider>',man,re.S)
if not fp or 'android:exported="false"' not in fp.group(1) or 'grantUriPermissions="true"' not in fp.group(1) or '.fileprovider' not in fp.group(1): pp+=1; print("PERSONAL FileProvider entry wrong")
pth=root+"/res/xml/mote_file_paths.xml"
if not os.path.exists(pth) or "<cache-path" not in open(pth).read() or "root-path" in open(pth).read() or "external" in open(pth).read(): pp+=1; print("PERSONAL file_paths wrong (must expose only the cache/qr folder)")
if "QrExport" not in "".join(open(f).read() for f in glob.glob(gdir+"*.kt")) or 'packageName + ".fileprovider"' not in open(gdir+"QrExport.kt").read(): pp+=1; print("PERSONAL QrExport authority mismatch")
# no storage/camera/contacts permissions were added
for bad in ("READ_EXTERNAL_STORAGE","WRITE_EXTERNAL_STORAGE","READ_MEDIA_IMAGES","CAMERA","READ_CONTACTS","SCHEDULE_EXACT_ALARM","USE_EXACT_ALARM"):
    if bad in man.split("<application")[0]: pp+=1; print("PERSONAL unexpected permission:",bad)
# design ids unique, designs non-empty, every kind has a design list
pd=open(gdir+"PersonalDesigns.kt").read()
ids=re.findall(r'^\s+"((?:card|cd|event|plate|habit|year|qr|bookmarks)_\w+)",',pd,re.M)
if len(ids)!=len(set(ids)) or len(ids)<10: pp+=1; print("PERSONAL design ids not unique / too few:",ids)
print("personal designs:",len(ids))
# data stays local: personal files must not use the network or Intent.ACTION_SEND for data other than the QR image
for n in ("PersonalModels.kt","PersonalStore.kt","PersonalDesigns.kt","PersonalConfigActivity.kt","QrCode.kt","QrExport.kt"):
    t=open(gdir+n).read()
    if re.search(r'java\.net\.(URL|HttpURLConnection)|openConnection|okhttp|WorkManager',t): pp+=1; print("PERSONAL network/background use in",n)
# habit check-in and midnight refresh are wired
gwt=open(gdir+"GlassWidget.kt").read()
if "class GlassHabitAction" not in gwt or "toggleToday" not in gwt: pp+=1; print("PERSONAL habit action missing")
if "for (k in values())" not in gwt.split("suspend fun updateAllPlaced")[1][:200]: pp+=1; print("PERSONAL midnight refresh does not cover every kind")
# PendingIntent flags stay immutable
if re.search(r'PendingIntent\.get\w+\([^)]*\)',gwt) and "FLAG_IMMUTABLE" not in gwt: pp+=1; print("PERSONAL PendingIntent without FLAG_IMMUTABLE")
print("personal (phase 2D) config problems:",pp)


# ---------------- Phase 2E-1: health and Bluetooth ----------------
he=0
if not SENSOR<=found: he+=1; print("SENSOR kinds missing from GlassKind:",SENSOR-found)
print("sensor kinds registered:",len(SENSOR&found),"of",len(SENSOR))
sa=re.search(r'<activity\s+android:name="\.features\.glass\.SensorConfigActivity"(.*?)</activity>',man,re.S)
if not sa or 'android:exported="true"' not in sa.group(1) or "APPWIDGET_CONFIGURE" not in sa.group(1): he+=1; print("SENSOR editor manifest entry wrong")
perm_part=man.split("<application")[0]
for want in ("ACTIVITY_RECOGNITION","BLUETOOTH_CONNECT"):
    if want not in perm_part: he+=1; print("SENSOR permission missing:",want)
if not re.search(r'permission\.BLUETOOTH"\s+android:maxSdkVersion="30"',perm_part): he+=1; print("SENSOR legacy BLUETOOTH permission must carry maxSdkVersion=30")
for bad in ("BLUETOOTH_ADMIN","BLUETOOTH_SCAN","BLUETOOTH_ADVERTISE","ACCESS_FINE_LOCATION","BODY_SENSORS","READ_PHONE_STATE","BIND_ACCESSIBILITY_SERVICE","CHANGE_WIFI_STATE"):
    if "permission."+bad in perm_part: he+=1; print("SENSOR unexpected permission:",bad)
for feat in ("sensor.stepcounter","hardware.bluetooth"):
    m_=re.search(r'<uses-feature\s+android:name="android\.'+re.escape("hardware."+feat if not feat.startswith("hardware") else feat)+r'"\s+android:required="false"',man)
    if not m_: he+=1; print("SENSOR uses-feature must be required=false:",feat)
btr=re.search(r'<receiver\s+android:name="\.features\.glass\.GlassBluetoothReceiver"(.*?)</receiver>',man,re.S)
if not btr: he+=1; print("SENSOR Bluetooth receiver missing")
else:
    for a in ("ACL_CONNECTED","ACL_DISCONNECTED","STATE_CHANGED","a2dp.profile.action.CONNECTION_STATE_CHANGED"):
        if a not in btr.group(1): he+=1; print("SENSOR Bluetooth receiver filter missing:",a)
hn=("HealthModels.kt","HealthData.kt","HealthDesigns.kt","BtData.kt","BtDesigns.kt","SensorConfigActivity.kt")
for n in hn:
    t=open(gdir+n).read()
    if re.search(r'java\.net\.(URL|HttpURLConnection)|openConnection|okhttp|Socket\(',t): he+=1; print("SENSOR network use in",n)
    if re.search(r'getDeclaredMethod|getMethod\(|Class\.forName|\.setAccessible|dalvik\.system|su -c|Runtime\.getRuntime',t): he+=1; print("SENSOR reflection/hidden API/shell in",n)
    if re.search(r'startForeground|ForegroundService|WakeLock|newWakeLock|startScan|BluetoothLeScanner|registerListener\([^)]*SensorManager\.SENSOR_DELAY_\w+\)\s*$',t): he+=1; print("SENSOR service/wake lock/scan in",n)
# the step sensor is read once and unregistered; never left registered
sd=open(gdir+"HealthData.kt").read()
if "unregisterListener" not in sd or "withTimeoutOrNull" not in sd: he+=1; print("SENSOR step reader must be one-shot with timeout and unregister")
# Bluetooth: public Battery Service only; one worker; connectGatt closed
bd=open(gdir+"BtData.kt").read()
if "0000180f" not in bd.lower() or "00002a19" not in bd.lower(): he+=1; print("SENSOR Battery Service UUIDs missing")
if "getBatteryLevel" in bd: he+=1; print("SENSOR hidden BluetoothDevice.getBatteryLevel used")
if len(re.findall(r"class \w+\([^)]*\)\s*:\s*(?:Coroutine|Listenable)?Worker",bd))!=1: he+=1; print("SENSOR expected exactly one worker in BtData.kt")
if ".close()" not in bd or "TRANSPORT_LE" not in bd: he+=1; print("SENSOR GATT connection must use TRANSPORT_LE and be closed")
if "PeriodicWorkRequest" in sd+bd: he+=1; print("SENSOR must not schedule periodic work")
# widgets: the work happens in provideGlance before provideContent, actions are one-shot
if "class GlassDoAction" not in gwt: he+=1; print("SENSOR action callback missing")
if "fun updateBluetooth" not in gwt or "fun updateHealth" not in gwt: he+=1; print("SENSOR companion updates missing")
if "!isHealth && !isBluetooth" not in gwt: he+=1; print("SENSOR isPersonal must exclude health/Bluetooth kinds")
for t_ in re.findall(r'PendingIntent\.\w+\(',"".join(open(gdir+n).read() for n in hn)): he+=1; print("SENSOR unexpected PendingIntent")
# every health/BT design: unique ids, and no fake sample numbers in the drawing code
hdz=open(gdir+"HealthDesigns.kt").read()+open(gdir+"BtDesigns.kt").read()
ids=re.findall(r'^\s+(?:bt\(|BitmapDesign4\(|waterDesign\(|BitmapDesign\()?\s*"((?:steps|water|buds)_\w+)"',hdz,re.M)
if len(ids)!=len(set(ids)): he+=1; print("SENSOR design ids not unique:",ids)
print("health/bluetooth designs:",len(set(ids)))
if re.search(r'"\d{3,}"',hdz): he+=1; print("SENSOR hard-coded numeric sample text in designs")
print("health/bluetooth (phase 2E-1) config problems:",he)

# ---------------- Phase 2E-2: Quick Settings ----------------
qe=0
QS={"QS_SLIDER_WIDE","QS_SLIDER_TALL","QS_ALERT_SQUARE","QS_TILE_WIDE","QS_TILE_SQUARE","QS_TILE_PILL"}
if not QS<=found: qe+=1; print("QS kinds missing from GlassKind:",QS-found)
print("quick-settings kinds registered:",len(QS&found),"of",len(QS))
qa=re.search(r'<activity\s+android:name="\.features\.glass\.QsConfigActivity"(.*?)</activity>',man,re.S)
if not qa or 'android:exported="true"' not in qa.group(1) or "APPWIDGET_CONFIGURE" not in qa.group(1): qe+=1; print("QS editor manifest entry wrong")
ql=re.search(r'<activity\s+android:name="\.features\.glass\.QsLaunchActivity"([^>]*)>',man,re.S)
if not ql or 'android:exported="false"' not in ql.group(1) or "Translucent" not in ql.group(1): qe+=1; print("QS launch trampoline must be non-exported and translucent")
for want in ("ACCESS_WIFI_STATE","WRITE_SETTINGS","ACCESS_NOTIFICATION_POLICY"):
    if "permission."+want not in perm_part: qe+=1; print("QS permission missing:",want)
for bad in ("READ_PHONE_STATE","ACCESS_FINE_LOCATION","CHANGE_WIFI_STATE","BLUETOOTH_ADMIN","BIND_ACCESSIBILITY_SERVICE","WRITE_SECURE_SETTINGS","MODIFY_PHONE_STATE","BLUETOOTH_PRIVILEGED"):
    if "permission."+bad in perm_part: qe+=1; print("QS unexpected permission:",bad)
for k in sorted(QS):
    f="widget_info_glass_"+k.lower()+".xml"
    fp=os.path.join(os.path.dirname(gdir.rstrip("/")),"..","..","..","..","..","res","xml",f) if False else None
import glob
for k in sorted(QS):
    cand=glob.glob("/home/claude/Mote/app/src/main/res/xml/widget_info_glass_qs_*.xml")
if len(cand)!=6: qe+=1; print("QS expected 6 provider xml files, got",len(cand))
for c in cand:
    t=open(c).read()
    if "QsConfigActivity" not in t or 'updatePeriodMillis="1800000"' not in t: qe+=1; print("QS provider xml wrong:",c)
qn=("QsModels.kt","QsData.kt","QsDesigns.kt","QsConfigActivity.kt","QsWorker.kt")
qw=open(gdir+"QsWorker.kt").read()
for n in qn:
    t=open(gdir+n).read()
    if re.search(r'java\.net\.(URL|HttpURLConnection)|openConnection|okhttp|Socket\(',t): qe+=1; print("QS network use in",n)
    if re.search(r'getDeclaredMethod|getMethod\(|Class\.forName|\.setAccessible|dalvik\.system|su -c|Runtime\.getRuntime|AccessibilityService|ITelephony|setWifiEnabled|setBluetoothEnabled|\.enable\(\)|\.disable\(\)',t): qe+=1; print("QS reflection/hidden API/shell/deprecated toggle in",n)
    if re.search(r'startForeground|ForegroundService|WakeLock|newWakeLock|PeriodicWorkRequest|PendingIntent\.\w+\(',t): qe+=1; print("QS service/wake lock/periodic/PendingIntent in",n)
qd=open(gdir+"QsData.kt").read()
if len(re.findall(r"class \w+\([^)]*\)\s*:\s*(?:Coroutine|Listenable)?Worker",qd+qw))!=1: qe+=1; print("QS expected exactly one worker")
if "unregisterTorchCallback" not in qd or "finally" not in qd or "withTimeoutOrNull" not in qd: qe+=1; print("QS torch read must be one-shot with timeout and unregister in finally")
if "Settings.Panel" in qd and "Q" not in qd: pass
if not re.search(r'SDK_INT\s*>=\s*(Build\.VERSION_CODES\.Q|29)',qd) or "ACTION_INTERNET_CONNECTIVITY" not in qd: qe+=1; print("QS Settings.Panel use must be guarded for API 29")
if "SecurityException" not in qd: qe+=1; print("QS actions must catch SecurityException")
if "FLAG_IMMUTABLE" in qd: pass
if "fun updateQuickSettings" not in gwt or "updateQuickSettings" not in gwt.split("class GlassDoAction")[1]: qe+=1; print("QS update path missing in action callback")
if "updateQuickSettings" not in qw: qe+=1; print("QS worker must refresh widgets")
if "!isQuickSettings" not in gwt: qe+=1; print("QS isPersonal must exclude Quick Settings kinds")
qz=open(gdir+"QsDesigns.kt").read()
ids=re.findall(r'"((?:alert|volume|brightness)_\d)"',qz)
ids=sorted(set(ids))
print("quick-settings slider designs:",len(ids))
if len(ids)!=8: qe+=1; print("QS expected 8 slider/alert design ids, got",ids)
if "QsCatalog" not in qz: qe+=1; print("QS tile designs must come from QsCatalog")
if re.search(r'"\d{2,}%?"',qz): qe+=1; print("QS hard-coded numeric sample text in designs")
print("quick-settings (phase 2E-2) config problems:",qe)

# ---------------- cross-file label check (found a real bug in Phase 2E-2 review) ----------------
le=0
for f_ in glob.glob(gdir+"../../**/*.kt",recursive=True):
    t_=open(f_).read()
    cls_=set(re.findall(r'\b(?:class|object)\s+(\w+)',t_))
    for m_ in re.finditer(r'this@(\w+)',t_):
        if m_.group(1) not in cls_: le+=1; print("LABEL this@%s not declared in %s (line %d)"%(m_.group(1),os.path.basename(f_),t_[:m_.start()].count("\n")+1))
print("this@label problems:",le)
