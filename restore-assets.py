#!/usr/bin/env python3
"""还原 base64 分卷中的二进制文件（贴图、destinyui jar、成品 mrpack）并校验 sha256。
用法：在仓库根目录运行 python3 restore-assets.py"""
import base64, glob, hashlib, json, os, sys
root = os.path.dirname(os.path.abspath(__file__))
files = {}
for vol in sorted(glob.glob(os.path.join(root, "assets-base64-*.json"))):
    for e in json.load(open(vol, encoding="utf-8")):
        files.setdefault(e["path"], {"sha256": e["sha256"], "size": e["size"], "parts": {}})
        files[e["path"]]["parts"][e.get("part", 0)] = e["b64"]
ok = True
for path, info in sorted(files.items()):
    b64 = "".join(info["parts"][i] for i in sorted(info["parts"]))
    data = base64.b64decode(b64)
    dest = os.path.join(root, path)
    os.makedirs(os.path.dirname(dest) or root, exist_ok=True)
    with open(dest, "wb") as fh: fh.write(data)
    good = len(data) == info["size"] and hashlib.sha256(data).hexdigest() == info["sha256"]
    print(("OK  " if good else "FAIL"), path, len(data))
    ok = ok and good
sys.exit(0 if ok else 1)
