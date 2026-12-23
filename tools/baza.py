"""MalwareBazaar eksportlaridan APK barmoq izlarini ajratib, eski ro'yxatga qo'shadi."""
import csv, io, os, re, sys, zipfile

HASH = re.compile(r"[0-9a-f]{64}")


def read(path):
    if zipfile.is_zipfile(path):
        with zipfile.ZipFile(path) as z:
            return io.TextIOWrapper(io.BytesIO(z.read(z.namelist()[0])), encoding="utf-8", errors="replace")
    return open(path, encoding="utf-8", errors="replace")


hashes = set()
if os.path.exists("apk-hashes.txt"):
    hashes.update(line.strip() for line in open("apk-hashes.txt") if HASH.fullmatch(line.strip()))
old = len(hashes)
sources = 0
for path in sys.argv[1:]:
    if not os.path.exists(path) or (path.endswith(".zip") and not zipfile.is_zipfile(path)):
        continue
    sources += 1
    for r in csv.reader((l for l in read(path) if not l.startswith("#")), skipinitialspace=True):
        if len(r) > 6 and r[6].lower() == "apk" and HASH.fullmatch(r[1].lower()):
            hashes.add(r[1].lower())
if not sources or not hashes:
    sys.exit("Eksport o'qilmadi yoki APK yozuvi yo'q")
open("apk-hashes.txt", "w").write("\n".join(sorted(hashes)) + "\n")
print(f"::notice::{len(hashes)} ta APK barmoq izi (yangi: {len(hashes) - old})")
