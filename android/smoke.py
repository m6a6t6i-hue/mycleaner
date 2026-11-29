"""Exercise the permission round trip, whole-device scan and exact-copy results."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PKG = "dev.kanik.myleaner"

def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=90)

def find(label, tap=False, seconds=90):
    stop = time.monotonic() + seconds
    while time.monotonic() < stop:
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/myleaner-ui.xml")
            root = ET.fromstring(adb("shell", "cat", "/sdcard/myleaner-ui.xml"))
        except (subprocess.SubprocessError, ET.ParseError):
            continue
        for node in root.iter("node"):
            if label not in (node.get("text", "") + " " + node.get("content-desc", "")):
                continue
            if tap:
                a,b,c,d = map(int,re.findall(r"\d+",node.get("bounds","")))
                adb("shell","input","tap",str((a+c)//2),str((b+d)//2))
            return
        time.sleep(.3)
    raise RuntimeError("Missing UI element: " + label)

adb("install","-r","android/app/build/outputs/apk/debug/app-debug.apk")
adb("shell","mkdir","-p","/sdcard/Documents/QA","/sdcard/Download/QA")
adb("shell","dd","if=/dev/zero","of=/sdcard/Documents/QA/scan-proof-A.bin","bs=1048576","count=16")
adb("shell","cp","/sdcard/Documents/QA/scan-proof-A.bin","/sdcard/Download/QA/scan-proof-B.bin")
adb("shell","am","start","-W","-n",PKG+"/.Main")
find("Skanuj całą pamięć",tap=True)
for attempt in range(15):
    if "settings" in adb("shell","dumpsys","window").split("mCurrentFocus=")[-1].splitlines()[0].lower():
        break
    time.sleep(1)
else:
    raise RuntimeError("Missing system permission screen")
adb("shell","appops","set","--uid",PKG,"MANAGE_EXTERNAL_STORAGE","allow")
adb("shell","input","keyevent","4")
find("Identyczne kopie",tap=True)
find("scan-proof-A.bin")
find("scan-proof-B.bin")
print("One scan found byte-identical files in Documents and Download.")
