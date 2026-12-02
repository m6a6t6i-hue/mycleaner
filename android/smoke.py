"""Exercise the permission round trip, whole-device scan and exact-copy results."""
import zlib
import struct
import tempfile
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PKG = "dev.kanik.myleaner"

def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=90)

def scroll_results(down=True, upper=None, lower=None):
    w, h = map(int, re.findall(r"(\d+)x(\d+)", adb("shell","wm","size"))[-1])
    upper = upper if upper is not None else int(h*.15)
    lower = lower if lower is not None else int(h*.78)
    top, bottom = upper+int((lower-upper)*.20), upper+int((lower-upper)*.82)
    start, end = (bottom, top) if down else (top, bottom)
    adb("shell","input","swipe",str(w//2),str(start),str(w//2),str(end),"350")
    time.sleep(.45)

def bounds_of(node):
    raw=re.findall(r"\d+",node.get("bounds",""))
    return tuple(map(int,raw)) if len(raw)==4 else (0,0,0,0)

def scroll_window(nodes):
    # WebView accessibility bounds are clipped to the WebView, not its nested
    # CSS scroll container. In particular a button under the footer can look
    # tappable to uiautomator. Compute the actual unobstructed content region.
    _, h = map(int, re.findall(r"(\d+)x(\d+)", adb("shell","wm","size"))[-1])
    upper, lower = int(h*.13), int(h*.92)
    for node in nodes:
        if node.get("resource-id")=="android:id/navigationBarBackground":
            lower=min(lower,bounds_of(node)[1])
    modal=next((n for n in nodes if n.get("class")=="android.app.Dialog"),None)
    if modal is not None:
        _,top,_,bottom=bounds_of(modal)
        if bottom>top: upper,lower=top,bottom
        return upper,lower
    footer=next((n for n in nodes if n.get("class")=="android.widget.Button" and n.get("text")=="Wykonaj sprzątanie"),None)
    if footer is not None:
        _,top,_,bottom=bounds_of(footer)
        if bottom>top and top>upper:lower=min(lower,top-int(h*.035))
    return upper,lower

def find(label, tap=False, seconds=90, exact=False, scroll=False, editable=False):
    stop = time.monotonic() + seconds
    missing_scrolls = 0
    while time.monotonic() < stop:
        try:
            adb("shell", "uiautomator", "dump", "/data/local/tmp/myleaner-ui.xml")
            root = ET.fromstring(adb("shell", "cat", "/data/local/tmp/myleaner-ui.xml"))
        except (subprocess.SubprocessError, ET.ParseError):
            continue
        # A system launcher ANR is an infrastructure failure, not an app result.
        # Dismiss only the known Quickstep ANR; never dismiss a Mylean ANR.
        nodes = list(root.iter("node"))
        if any("quickstep isn't responding" in n.get("text","").casefold() for n in nodes):
            close = next((n for n in nodes if n.get("resource-id") == "android:id/aerr_close"), None)
            if close is not None:
                a,b,c,d = map(int,re.findall(r"\d+",close.get("bounds","")))
                adb("shell","input","tap",str((a+c)//2),str((b+d)//2))
                time.sleep(2)
                adb("shell","am","start","-W","-n",PKG+"/.Main")
                continue
        clipped = False
        direction = True
        upper, lower = scroll_window(nodes) if scroll else (0,0)
        for node in nodes:
            labels=label if isinstance(label,tuple) else (label,)
            if exact and not any(l.casefold() in [node.get("text","").casefold(),node.get("content-desc","").casefold()] for l in labels):
                continue
            if not exact and not any(l.casefold() in (node.get("text", "") + " " + node.get("content-desc", "")).casefold() for l in labels):
                continue
            allowed_roles = ("android.widget.EditText",) if editable else ("android.widget.Button","android.widget.CheckBox")
            if tap and (node.get("clickable") != "true" or node.get("enabled") != "true" or node.get("class") not in allowed_roles):
                # Ignore accessibility containers with all descendant text.
                continue
            bounds = re.findall(r"\d+",node.get("bounds",""))
            if len(bounds) != 4:
                continue
            a,b,c,d = map(int,bounds)
            if c <= a or d <= b:
                clipped = True
                continue
            # A clipped accessibility node may still have nonzero bounds.
            # Scroll it fully into the actual content area before tapping.
            footer_button = node.get("text")=="Wykonaj sprzątanie"
            if scroll and not footer_button and (b < upper or d > lower):
                clipped = True
                direction = d > lower
                continue
            if tap:
                adb("shell","input","tap",str((a+c)//2),str((b+d)//2))
                time.sleep(.35)
            return
        if scroll and clipped:
            scroll_results(direction,upper,lower)
        elif scroll and missing_scrolls < 16:
            # Some WebView versions omit fully offscreen nodes entirely. Search
            # down, then up; keep exact text and enabled/clickable checks.
            scroll_results(missing_scrolls < 8,upper,lower)
            missing_scrolls += 1
        time.sleep(.3)
    dump = adb("shell","cat","/data/local/tmp/myleaner-ui.xml")
    try:
        # Keep the actual button role/name/bounds in CI logs, not just the tail
        # of the accessibility tree (which can contain only dashboard charts).
        for node in ET.fromstring(dump).iter("node"):
            if node.get("text") or node.get("content-desc") or node.get("clickable") == "true":
                print("UI NODE", {k: node.get(k) for k in ("text","content-desc","resource-id","class","clickable","enabled","bounds")})
    except ET.ParseError:
        print(dump[:12000])
    print(dump[-7000:])
    print(adb("logcat","-d","-s","MyleanVault:*","MyleanOperations:*","AndroidRuntime:E")[-24000:])
    print(adb("logcat","-d","-t","600")[-12000:])
    raise RuntimeError("Missing UI element: " + str(label))

# adbd can close the transport during a root restart, even after the
# emulator runner reports boot complete. Retry setup, not test assertions.
def prepare_emulator():
    last = None
    for attempt in range(30):
        try:
            if adb("get-state").strip() != "device":
                raise RuntimeError("ADB transport is not ready")
            if adb("shell","id","-u").strip() != "0":
                try:
                    adb("root")
                except subprocess.SubprocessError as exc:
                    last = exc
                time.sleep(2)
                continue
            if adb("shell","getprop","sys.boot_completed").strip() != "1":
                raise RuntimeError("Android has not finished booting")
            if not re.search(r"\bmounted\b", adb("shell","sm","list-volumes","all")):
                raise RuntimeError("Shared storage is not mounted")
            adb("shell","input","keyevent","KEYCODE_WAKEUP")
            adb("shell","wm","dismiss-keyguard")
            # Avoid a first-launch race with launcher and background boot work.
            adb("shell","settings","put","global","window_animation_scale","0")
            adb("shell","settings","put","global","transition_animation_scale","0")
            adb("shell","settings","put","global","animator_duration_scale","0")
            if adb("shell","getprop","init.svc.bootanim").strip() not in ("stopped",""):
                raise RuntimeError("Boot animation is still running")
            return
        except (subprocess.SubprocessError, RuntimeError) as exc:
            last = exc
        time.sleep(2)
    raise RuntimeError("Emulator did not become ready with root ADB and mounted storage") from last

prepare_emulator()
import os
adb("install","-r",os.environ.get("MYLEAN_SMOKE_APK","android/app/build/outputs/apk/debug/app-debug.apk"))
adb("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS")
def seed(local, directory, name):
    target="/data/media/0/"+directory+"/QA"
    adb("shell","mkdir","-p",target)
    adb("push",str(local),target+"/"+name)
    adb("shell","chown","-R","media_rw:media_rw",target)
    adb("shell","chmod","0775",target)
    adb("shell","chmod","0664",target+"/"+name)
with tempfile.TemporaryDirectory() as folder:
    duplicate=Path(folder)/"scan-proof.bin"
    duplicate.write_bytes(b"duplicate fixture"*65536)
    seed(duplicate,"Documents","scan-proof-A.bin")
    seed(duplicate,"Download","scan-proof-B.bin")
    png=Path(folder)/"qa-photo.png"
    def chunk(tag,data):
        return struct.pack(">I",len(data))+tag+data+struct.pack(">I",zlib.crc32(tag+data))
    png.write_bytes(b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",8,8,8,2,0,0,0))+chunk(b"IDAT",zlib.compress((b"\x00"+b"\x11\x88\x99"*8)*8))+chunk(b"IEND",b""))
    seed(png,"Documents","qa-photo.png")
    video=Path(folder)/"qa-video.mp4"
    subprocess.run(["ffmpeg","-loglevel","error","-f","lavfi","-i","color=blue:size=160x120:rate=15","-t","1","-c:v","libx264","-pix_fmt","yuv420p",str(video)],check=True)
    seed(video,"Documents","qa-video.mp4")
    pdf=Path(folder)/"qa-pages.pdf"
    objects=[b"<< /Type /Catalog /Pages 2 0 R >>",b"<< /Type /Pages /Kids [3 0 R 4 0 R] /Count 2 >>"]+[b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 250 250] /Resources << >> >>"]*2
    data=bytearray(b"%PDF-1.4\n"); offsets=[]
    for i,obj in enumerate(objects,1):
        offsets.append(len(data));data.extend(str(i).encode()+b" 0 obj\n"+obj+b"\nendobj\n")
    start=len(data);data.extend(b"xref\n0 5\n0000000000 65535 f \n")
    for off in offsets:data.extend(("%010d 00000 n \n"%off).encode())
    data.extend(("trailer\n<< /Size 5 /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n"%start).encode())
    pdf.write_bytes(data);seed(pdf,"Documents","qa-pages.pdf")
    note=Path(folder)/"qa-note.txt"
    note.write_text("Tekst kontrolny ABC",encoding="utf8")
    seed(note,"Documents","qa-note.txt")
    old=Path(folder)/"qa-story-v1.txt";old.write_text("Old version unique text",encoding="utf8");seed(old,"Documents","qa-story-v1.txt")
    latest=Path(folder)/"qa-story-v2.txt";latest.write_text("New version unique text",encoding="utf8");seed(latest,"Documents","qa-story-v2.txt")
adb("shell","input","keyevent","KEYCODE_WAKEUP")
adb("shell","wm","dismiss-keyguard")
adb("shell","am","start","-W","-n",PKG+"/.Main")
find("UWAGA — RYZYKO TRWAŁEJ UTRATY DANYCH",exact=True)
find("Przeczytałem ostrzeżenie i rozumiem ryzyko.",tap=True,exact=True,scroll=True)
find("Akceptuję i kontynuuję",tap=True,exact=True,scroll=True)
find("Sprzątanie",tap=True,exact=True,scroll=True)
# Home cleanup starts scanning directly; permission screen follows without a second click.
for attempt in range(15):
    if "settings" in "\n".join(line for line in adb("shell","dumpsys","activity","activities").lower().splitlines() if "resumedactivity" in line):
        break
    time.sleep(1)
else:
    raise RuntimeError("Missing system permission screen")
adb("shell","appops","set","--uid",PKG,"MANAGE_EXTERNAL_STORAGE","allow")
adb("shell","input","keyevent","4")
# Wait for the operation notification, then destroy only Activity (not process/service).
for attempt in range(25):
    notices=adb("shell","dumpsys","notification")
    if re.search(r"NotificationRecord\([^\n]*pkg="+re.escape(PKG)+r"[^\n]*id=41",notices):
        break
    time.sleep(.4)
else:
    raise RuntimeError("Missing Mylean operation notification")
adb("shell","settings","put","global","always_finish_activities","1")
try:
    adb("shell","input","keyevent","KEYCODE_HOME")
    time.sleep(2)
finally:
    adb("shell","settings","put","global","always_finish_activities","0")
adb("shell","am","start","-W","-n",PKG+"/.Main")
find("Kopie",tap=True,exact=True,scroll=True)
find("Zobacz wszystkie kopie: scan-proof",tap=True,scroll=True)
find("scan-proof-A.bin")
find("scan-proof-B.bin",scroll=True)
print("One scan found byte-identical files in Documents and Download.")

find("Wróć do sprzątania",tap=True,scroll=True)
find("Wróć",tap=True,exact=True)
# Use the new main-menu tile directly instead of swiping to a legacy result tile.
find("Stan dysku",tap=True,exact=True,scroll=True)
previous_query = "Wyszukaj największe pliki"
for filename,expected in [("qa-photo.png","Obraz"),("qa-note.txt","Tekst kontrolny ABC"),("qa-pages.pdf","Strona 1 / 2"),("qa-video.mp4","Odtwarzacz")]:
    find(("Wyszukaj największe pliki",previous_query),tap=True,scroll=True,editable=True)
    adb("shell","input","keycombination","113","29")
    adb("shell","input","keyevent","KEYCODE_DEL")
    adb("shell","input","text",filename)
    previous_query = filename
    keyboard = adb("shell","dumpsys","input_method")
    if "mInputShown=true" in keyboard or "mIsInputViewShown=true" in keyboard:
        adb("shell","input","keyevent","KEYCODE_BACK")
    find("Szczegóły pliku: "+filename,tap=True,exact=True,scroll=True)
    find("Podgląd "+filename,tap=True,exact=True,scroll=True)
    find(expected)
    if filename.endswith(".pdf"):
        find("›",tap=True)
        find("Strona 2 / 2")
    if filename.endswith(".mp4"):
        find("Odtwórz",tap=True)
        find("Koniec nagrania")
    find("Obejrzano",tap=True)
    find("Zamknij",tap=True,exact=True,scroll=True)
print("Photo and document previews opened from file details and returned to storage results.")

# Select reversible quarantine for the old version, then run one combined operation.
find("Wróć",tap=True,exact=True)
find("Sprzątanie",tap=True,exact=True,scroll=True)
find("Wersje",tap=True,exact=True,scroll=True)
find("Zobacz wszystkie wersje: qa-story",tap=True,scroll=True)
find("Wybrana wersja do zachowania",exact=True)
find("Bez zmian",scroll=True,exact=True)
find("Do kwarantanny",tap=True,exact=True,scroll=True)
find("Do kwarantanny",scroll=True,exact=True)
find("Wróć do sprzątania",tap=True,scroll=True)
find("Wykonaj sprzątanie",tap=True,scroll=True)
find("Potwierdzam sprzątanie",tap=True,scroll=True)
find("Usunięte pliki: 1 / 1",scroll=True)
find("W kwarantannie: 1 / 1",scroll=True)
paths=["/data/media/0/Documents/QA/scan-proof-A.bin","/data/media/0/Download/QA/scan-proof-B.bin"]
survivors=[]
for p in paths:
    try:
        adb("shell","ls",p)
        survivors.append(p)
    except subprocess.CalledProcessError:
        pass
assert len(survivors)==1, survivors
import hashlib
assert adb("shell","sha256sum",survivors[0]).split()[0]==hashlib.sha256(b"duplicate fixture"*65536).hexdigest()
oldpath="/data/media/0/Documents/QA/qa-story-v1.txt"
newpath="/data/media/0/Documents/QA/qa-story-v2.txt"
assert adb("shell","cat",newpath).strip()=="New version unique text"
try:
    adb("shell","ls",oldpath)
except subprocess.CalledProcessError:
    pass
else:
    raise AssertionError("Version was not moved")
assert "payload" in adb("shell","find","/data/data/"+PKG+"/files/quarantine","-name","payload")
find("Gotowe",tap=True,exact=True)
find("Sprzątanie",tap=True,exact=True,scroll=True)
find("Wyniki skanowania",exact=True,scroll=True)
find("Kwarantanna",tap=True,exact=True,scroll=True)
find("qa-story-v1.txt",scroll=True)
find("Przywróć",tap=True,exact=True,scroll=True)
# A new file at the original path must never be overwritten.
adb("shell","sh","-c","'echo conflict > "+oldpath+"'")
find("Potwierdź przywrócenie",tap=True,scroll=True)
find("Ścieżka docelowa zajęta",scroll=True)
assert adb("shell","cat",oldpath).strip()=="conflict"
adb("shell","rm",oldpath)
find("Potwierdź przywrócenie",tap=True,scroll=True)
try:
    find("Kwarantanna jest pusta.")
except RuntimeError:
    print("Vault files:",adb("shell","ls","-laR","/data/data/"+PKG+"/files/quarantine"))
    print("Destination:",adb("shell","ls","-la","/data/media/0/Documents/QA"))
    raise
assert adb("shell","sha256sum",oldpath).split()[0]==hashlib.sha256(b"Old version unique text").hexdigest()
assert adb("shell","sha256sum",newpath).split()[0]==hashlib.sha256(b"New version unique text").hexdigest()
print("Version quarantine and restore preserve both unique contents.")

# Explicitly select a different revision and trash, then run one combined operation.
trashpath="/data/media/0/Android/.Trash/QA/trash-proof.txt"
with tempfile.TemporaryDirectory() as folder:
    trashfixture=Path(folder)/"trash-proof.txt"
    trashfixture.write_text("Trash fixture",encoding="utf8")
    seed(trashfixture,"Android/.Trash","trash-proof.txt")
    duplicate=Path(folder)/"combined-copy.bin"
    duplicate.write_bytes(b"combined cleanup fixture"*4096)
    seed(duplicate,"Documents","combined-A.bin")
    seed(duplicate,"Download","combined-B.bin")
# Old partial download is opt-in; fresh partial and arbitrary .tmp must survive.
with tempfile.TemporaryDirectory() as folder:
    tmp=Path(folder)/"partial"
    tmp.write_bytes(b"unfinished test download")
    for name in ["qa-old.crdownload","qa-new.crdownload","qa-keep.tmp"]:
        adb("push",str(tmp),"/data/media/0/Download/"+name)
    adb("shell","touch","-t","202001010000","/data/media/0/Download/qa-old.crdownload")
    adb("shell","touch","-t","202001010000","/data/media/0/Download/qa-keep.tmp")
find("Wróć",tap=True,exact=True)
find(("Skanuj","Rozpocznij skanowanie"),tap=True,exact=True)
find("Wersje",tap=True,exact=True,scroll=True)
find("Zobacz wszystkie wersje: qa-story",tap=True,scroll=True)
find("Bez zmian",scroll=True,exact=True)
find("Usuń trwale…",tap=True,exact=True,scroll=True)
find("Wróć do sprzątania",tap=True,scroll=True)
find("Uwzględnij kategorię: Kosz",exact=True,scroll=True)
tree=ET.fromstring(adb("shell","cat","/data/local/tmp/myleaner-ui.xml"))
assert any("Uwzględnij kategorię: Kosz" in (x.get("text",""),x.get("content-desc","")) and x.get("checked")=="false" for x in tree.iter("node")), "Trash must not be preselected"
find("Uwzględnij kategorię: Kosz",tap=True,exact=True,scroll=True)
find("Pliki tymczasowe",tap=True,exact=True,scroll=True)
find("Usuń qa-old.crdownload",exact=True,scroll=True)
tree=ET.fromstring(adb("shell","cat","/data/local/tmp/myleaner-ui.xml"))
assert any(n.get("text")=="Usuń qa-old.crdownload" and n.get("checked")=="false" for n in tree.iter("node")), "Partial download must not be preselected"
find("Usuń qa-old.crdownload",tap=True,exact=True,scroll=True)
find("Wykonaj sprzątanie",tap=True,scroll=True)
find("Usuń pliki",tap=True,scroll=True)
# Background cleanup; it must not rely on WebView issuing per-file RPC calls.
adb("shell","input","keyevent","KEYCODE_HOME")
time.sleep(2)
adb("shell","am","start","-W","-n",PKG+"/.Main")
find("Usunięte pliki: 1 / 1",scroll=True)
find("Usunięte wersje: 1 / 1",scroll=True)
find("Usunięte z kosza: 1 / 1",scroll=True)
find("Usunięte tymczasowe: 1 / 1",scroll=True)
for name in ["qa-new.crdownload","qa-keep.tmp"]:
    assert adb("shell","cat","/data/media/0/Download/"+name).strip()=="unfinished test download"
try:
    adb("shell","ls","/data/media/0/Download/qa-old.crdownload")
except subprocess.CalledProcessError:
    pass
else:
    raise AssertionError("Selected old partial still exists")
combined_survivors=[]
for path in ["/data/media/0/Documents/QA/combined-A.bin","/data/media/0/Download/QA/combined-B.bin"]:
    try:
        adb("shell","ls",path)
        combined_survivors.append(path)
    except subprocess.CalledProcessError:
        pass
assert len(combined_survivors)==1,combined_survivors
assert adb("shell","sha256sum",combined_survivors[0]).split()[0]==hashlib.sha256(b"combined cleanup fixture"*4096).hexdigest()
for path in [oldpath,trashpath]:
    try:
        adb("shell","ls",path)
    except subprocess.CalledProcessError:
        pass
    else:
        raise AssertionError("Selected file still exists: "+path)
assert adb("shell","sha256sum",newpath).split()[0]==hashlib.sha256(b"New version unique text").hexdigest()
find("Gotowe",tap=True,exact=True,scroll=True)
find("Sprzątanie",tap=True,exact=True,scroll=True)
find("Wyniki skanowania",exact=True,scroll=True)
print("Explicit cleanup deleted selected old version and trash, retained latest; home started the next scan directly.")

# Recovery is independent of cleanup and preserves sources.
with tempfile.TemporaryDirectory() as folder:
    fixture=Path(folder)/"recovery-proof.txt"
    fixture.write_text("Recovery source fixture",encoding="utf8")
    seed(fixture,"Android/.Trash","recovery-proof.txt")
    backup=Path(folder)/"recovery-backup.bak"
    backup.write_text("Backup fixture",encoding="utf8")
    seed(backup,"Documents/Backups","recovery-backup.bak")
    # Active image and its cache thumbnail must never be offered as deleted data.
    photo=Path(folder)/"existing-photo.jpg"
    photo.write_bytes(b"existing photo fixture")
    adb("shell","mkdir","-p","/data/media/0/DCIM/.thumbnails","/data/media/0/DCIM/Camera","/data/media/0/Pictures/hlthumbs")
    adb("push",str(photo),"/data/media/0/DCIM/Camera/existing-photo.jpg")
    adb("push",str(photo),"/data/media/0/DCIM/.thumbnails/qa-existing-thumb.jpg")
    adb("push",str(photo),"/data/media/0/Pictures/hlthumbs/qa-existing-hlthumb.jpg")
find("Wróć",tap=True,exact=True)
find("Odzyskiwanie plików",tap=True,exact=True,scroll=True)
find("Skanuj w poszukiwaniu danych",tap=True)
find("recovery-proof.txt",scroll=True)
find("recovery-backup.bak",scroll=True)
# Recovery result count is checked via the actual UI; neither thumbnail is listed.
tree=ET.fromstring(adb("shell","cat","/data/local/tmp/myleaner-ui.xml"))
assert not any("qa-existing-thumb" in (n.get("text") or "") or "qa-existing-hlthumb" in (n.get("text") or "") for n in tree.iter("node"))
find("Wybierz recovery-proof.txt",tap=True,scroll=True)
find("Odzyskaj wybrane (1)",tap=True,scroll=True)
find("Zapisz kopie",tap=True,scroll=True)
find("Odzyskiwanie zakończone",scroll=True)
assert adb("shell","cat","/data/media/0/Android/.Trash/QA/recovery-proof.txt").strip()=="Recovery source fixture"
recovered=adb("shell","sh","-c","'find /data/media/0/Download/Mylean-Recovered-* -type f -name \"*recovery-proof.txt\"'").strip().splitlines()
assert len(recovered)==1,recovered
assert adb("shell","sha256sum",recovered[0]).split()[0]==hashlib.sha256(b"Recovery source fixture").hexdigest()
print("Recovery copied surviving trash data without modifying the source.")

# A valid PNG is embedded in a cache container with an unrelated prefix/suffix.
# The deep search must extract the image, never modify the original container.
with tempfile.TemporaryDirectory() as folder:
    def png_chunk(tag,data):
        return struct.pack(">I",len(data))+tag+data+struct.pack(">I",zlib.crc32(tag+data))
    embedded=b"\x89PNG\r\n\x1a\n"+png_chunk(b"IHDR",struct.pack(">IIBBBBB",3,2,8,2,0,0,0))+png_chunk(b"IDAT",zlib.compress((b"\x00"+b"\x29\x47\x93"*3)*2))+png_chunk(b"IEND",b"")
    container=b"synthetic cache record\x00"+embedded+b"\x00trailing data"
    fixture=Path(folder)/"qa-embedded.cache"
    fixture.write_bytes(container)
    adb("push",str(fixture),"/data/media/0/Download/qa-embedded.cache")
    recovered_hash=hashlib.sha256(embedded).hexdigest()
    recovered_name="Mylean_"+recovered_hash[:12]+".png"
find("Gotowe",tap=True,exact=True,scroll=True)
find("Odzyskiwanie plików",tap=True,exact=True,scroll=True)
find("Szukaj pozostałości",tap=True,exact=True,scroll=True)
find(recovered_name,scroll=True,exact=True)
find("Wybierz "+recovered_name,tap=True,scroll=True,exact=True)
find("Odzyskaj wybrane (1)",tap=True,scroll=True)
find("Zapisz kopie",tap=True,scroll=True)
find("Odzyskiwanie zakończone",scroll=True)
assert adb("shell","sha256sum","/data/media/0/Download/qa-embedded.cache").split()[0]==hashlib.sha256(container).hexdigest()
results=adb("shell","sh","-c","'find /data/media/0/Download/Mylean-Recovered-* -type f -name \"*"+recovered_name+"\"'").strip().splitlines()
assert len(results)==1,results
assert adb("shell","sha256sum",results[0]).split()[0]==recovered_hash
print("Embedded PNG recovered byte-for-byte; source cache remains unchanged.")

# Test actual internal storage benchmark through the foreground service.
find("Gotowe",tap=True,exact=True,scroll=True)
find("Stan dysku",tap=True,exact=True,scroll=True)
find("Sprawdź kondycję",tap=True,exact=True,scroll=True)
find("Woluminy pamięci",scroll=True)
find("Temperatura, zużycie i błędy sprzętowe",scroll=True)
find("Wróć",tap=True,exact=True)
find("Stan dysku",tap=True,exact=True,scroll=True)
find("Uruchom benchmark",tap=True,exact=True,scroll=True)
find("Rozpocznij test",tap=True,exact=True,scroll=True)
find("Test zakończony",seconds=120,scroll=True)
find("Zapis sekwencyjny",scroll=True)
find("Odczyt sekwencyjny (z cache)",scroll=True)
assert not adb("shell","find","/data/data/"+PKG+"/files","-name","benchmark-*.mylean").strip()
print("Native benchmark completed and deleted its own test file.")
