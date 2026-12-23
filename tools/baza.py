"""MalwareBazaar eksportidan faqat APK barmoq izlarini ajratadi."""
import csv, io, re, sys, zipfile

with zipfile.ZipFile(sys.argv[1]) as z:
    text = io.TextIOWrapper(z.open(z.namelist()[0]), encoding="utf-8", errors="replace")
    rows = csv.reader((line for line in text if not line.startswith("#")), skipinitialspace=True)
    hashes = sorted({r[1].lower() for r in rows
                     if len(r) > 6 and r[6].lower() == "apk" and re.fullmatch(r"[0-9a-fA-F]{64}", r[1])})
if len(hashes) < 100:
    sys.exit(f"Juda kam yozuv ({len(hashes)}): eksport formati tekshirilsin")
open("apk-hashes.txt", "w").write("\n".join(hashes) + "\n")
print(len(hashes), "ta APK barmoq izi")
