"""Open the installed app and verify that its folder action reaches Android DocumentsUI."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET

def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=30)

adb("install", "-r", "android/app/build/outputs/apk/debug/app-debug.apk")
adb("shell", "am", "start", "-W", "-n", "dev.kanik.myleaner/.Main")
for attempt in range(25):
    time.sleep(2)
    try:
        adb("shell", "uiautomator", "dump", "/sdcard/myleaner-ui.xml")
        root = ET.fromstring(adb("shell", "cat", "/sdcard/myleaner-ui.xml"))
    except (subprocess.SubprocessError, ET.ParseError):
        continue
    match = next((node for node in root.iter("node") if "Wybierz folder do analizy" in (node.get("text","")+" "+node.get("content-desc",""))), None)
    if match is None:
        continue
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", match.attrib["bounds"]))
    adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))
    for _ in range(12):
        time.sleep(1)
        focused=adb("shell","dumpsys","activity","activities")
        if any("documentsui" in line.lower() and "resumedactivity" in line.lower() for line in focused.splitlines()):
            print("Folder selector opened.")
            raise SystemExit(0)
    break
raise SystemExit("Could not verify the main screen and folder selector.")
