"""Exercise the permission round trip, whole-device scan and exact-copy results."""
import base64
import tempfile
from pathlib import Path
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
with tempfile.TemporaryDirectory() as folder:
    png=Path(folder)/"qa-photo.png"
    png.write_bytes(base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jOioAAAAASUVORK5CYII="))
    adb("push",str(png),"/sdcard/Documents/QA/qa-photo.png")
    note=Path(folder)/"qa-note.txt"
    note.write_text("Tekst kontrolny ABC",encoding="utf8")
    adb("push",str(note),"/sdcard/Documents/QA/qa-note.txt")
adb("shell","am","start","-W","-n",PKG+"/.Main")
find("Skanuj całą pamięć",tap=True)
for attempt in range(15):
    if "settings" in "\n".join(line for line in adb("shell","dumpsys","activity","activities").lower().splitlines() if "resumedactivity" in line):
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

find("Przegląd",tap=True)
find("Zajętość",tap=True)
for filename,expected in [("qa-photo.png","Obraz"),("qa-note.txt","Tekst kontrolny ABC")]:
    find("Znajdź plik do podglądu",tap=True)
    find("Szukaj nazwy lub ścieżki",tap=True)
    adb("shell","input","text",filename)
    adb("shell","input","keyevent","4")
    find("/Documents/QA/"+filename,tap=True)
    find(expected)
    find("Zamknij",tap=True)
print("Photo and document previews opened and returned to results.")
