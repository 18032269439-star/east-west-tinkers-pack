#!/usr/bin/env python3
"""把本整合包打成 PCL 可导入的 .mrpack（Modrinth 格式）。

做法：
- mods/ 里能在 Modrinth 上按 sha1 查到的 jar，走 modrinth.index.json 的
  files 引用（导入时由启动器联网下载官方 CDN 文件）；
- 查不到的（CurseForge 独有、自研 destinyui 等）原样放进 overrides/mods/；
- config/（ftbquests 任务书整套）与 kubejs/（命石系统+互锁+掉落平衡
  整套）全部放进 overrides/，一个文件不少；
- server/、client-test/、世界存档、日志一律不进包。

完整性检查内置：jar 总数、任务书章节、kubejs 关键脚本缺一即报错退出；
打包后自动验证成品本身（条目清单、哈希/大小、overrides 与源目录逐文件
一致、模拟全新解压结构）。以后重打包直接跑本脚本即可。

用法：python3 build_mrpack.py
产物：EastWestTinkers-1_3_1.mrpack（版本号下划线，避免传输丢后缀）
同时把打包记录写入 manifest.md 的 mrpack 标记区（重复运行会替换该区）。
"""

import hashlib
import json
import shutil
import sys
import tempfile
import urllib.request
import zipfile
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MODS_DIR = ROOT / "mods"
CONFIG_DIR = ROOT / "config"
KUBEJS_DIR = ROOT / "kubejs"

PACK_NAME = "东方道术 × 西方魔法 × 匠魂"
VERSION_ID = "1.3.1"
OUTPUT = ROOT / "EastWestTinkers-1_3_1.mrpack"
MINECRAFT_VERSION = "1.20.1"
FORGE_VERSION = "47.4.29"  # 与 manifest.md 实测环境一致

EXPECTED_JAR_COUNT = 62

# 任务书整套：序章+三章+命格图鉴，缺一不可
REQUIRED_FTBQUESTS = [
    "config/ftbquests/quests/data.snbt",
    "config/ftbquests/quests/chapter_groups.snbt",
    "config/ftbquests/quests/chapters/prologue.snbt",
    "config/ftbquests/quests/chapters/chapter1.snbt",
    "config/ftbquests/quests/chapters/chapter2.snbt",
    "config/ftbquests/quests/chapters/chapter3.snbt",
    "config/ftbquests/quests/chapters/destiny_guide.snbt",
]

# kubejs 关键脚本：命石系统 + 互锁 + 掉落平衡 + tooltip
REQUIRED_KUBEJS = [
    "kubejs/startup_scripts/destiny_schools.js",
    "kubejs/startup_scripts/destiny_damage.js",
    "kubejs/server_scripts/destiny_stone_logic.js",
    "kubejs/server_scripts/destiny_recipes.js",
    "kubejs/server_scripts/east_west_interlock.js",
    "kubejs/server_scripts/loot_balance.js",
    "kubejs/client_scripts/destiny_tooltips.js",
    "kubejs/startup_scripts/qimen_items.js",
    "kubejs/server_scripts/qimen_logic.js",
    "kubejs/server_scripts/qimen_recipes_and_loot.js",
    "kubejs/client_scripts/qimen_ui.js",
    "kubejs/assets/kubejs/textures/item/qimen_compass.png",
    "kubejs/data/tinkers_spellbooks/weapon_attributes/arcane_staff.json",
    "kubejs/data/tinkers_spellbooks/weapon_attributes/modular_spellbook.json",
    "kubejs/startup_scripts/destiny_medals.js",
    "kubejs/client_scripts/destiny_medals_tooltip.js",
    "kubejs/assets/kubejs/textures/item/destiny_medal.png",
    "kubejs/assets/kubejs/textures/item/ignis_vanquisher_badge.png",
    "kubejs/assets/kubejs/textures/gui/quest_background.png",
    "kubejs/startup_scripts/destiny_focus.js",
    "kubejs/server_scripts/destiny_focus.js",
    "kubejs/client_scripts/destiny_focus_tooltip.js",
    "kubejs/server_scripts/destiny_wheel_skills.js",
    "kubejs/assets/kubejs/textures/item/focus_metal.png",
    "kubejs/assets/kubejs/textures/item/focus_wood.png",
    "kubejs/assets/kubejs/textures/item/focus_water.png",
    "kubejs/assets/kubejs/textures/item/focus_fire.png",
    "kubejs/assets/kubejs/textures/item/focus_earth.png",
    "kubejs/assets/kubejs/textures/item/focus_chaos.png",
    "kubejs/data/curios/tags/items/charm.json",
    "kubejs/config/common.properties",
    "kubejs/config/client.properties",
    "kubejs/assets/kubejs/lang/zh_cn.json",
    "kubejs/assets/kubejs/lang/en_us.json",
    "kubejs/assets/ftbteams/lang/zh_cn.json",
    "kubejs/assets/ftblibrary/lang/zh_cn.json",
    "kubejs/assets/ftbquests/lang/zh_cn.json",
    "kubejs/assets/irons_spellbooks/lang/zh_cn.json",
    "kubejs/assets/curios/lang/zh_cn.json",
    "kubejs/assets/iss_magicfromtheeast/lang/zh_cn.json",
]

# 纯客户端模组：服务端 unsupported（服务器装了会崩，实测确认只有 Oculus）
CLIENT_ONLY = {"oculus-mc1.20.1-1.8.0.jar"}

FORBIDDEN_PREFIXES = ("server/", "client-test/", "saves/", "logs/", "crash-reports/")


def fail(msg):
    print(f"打包失败：{msg}", file=sys.stderr)
    sys.exit(1)


def hash_file(path):
    sha1, sha512 = hashlib.sha1(), hashlib.sha512()
    size = 0
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            sha1.update(chunk)
            sha512.update(chunk)
            size += len(chunk)
    return sha1.hexdigest(), sha512.hexdigest(), size


def collect_sources():
    """打包前完整性检查，返回 (jars, override_files)。"""
    jars = sorted(MODS_DIR.glob("*.jar"), key=lambda p: p.name.lower())
    if len(jars) != EXPECTED_JAR_COUNT:
        fail(f"mods/ 里有 {len(jars)} 个 jar，期望 {EXPECTED_JAR_COUNT} 个，先核对再打包")
    for rel in REQUIRED_FTBQUESTS + REQUIRED_KUBEJS:
        if not (ROOT / rel).is_file():
            fail(f"关键文件缺失：{rel}")
    override_files = []
    for base in (CONFIG_DIR, KUBEJS_DIR):
        if not base.is_dir():
            fail(f"目录缺失：{base.name}/")
        for p in sorted(base.rglob("*")):
            if p.is_file():
                override_files.append(p)
    # 任务书章节数再核一遍（防章节文件被误删后只剩空壳）
    chapters = sorted((CONFIG_DIR / "ftbquests/quests/chapters").glob("*.snbt"))
    if len(chapters) != 5:
        fail(f"ftbquests 章节文件有 {len(chapters)} 个，期望 5 个（序章+三章+命格图鉴）")
    return jars, override_files


def query_modrinth(sha1_list):
    """按 sha1 批量查 Modrinth version_files，返回 {sha1: file记录}。

    API 失败时返回空 dict，全部 jar 改走 overrides 内置，不卡住打包。
    """
    body = json.dumps({"hashes": sha1_list, "algorithm": "sha1"}).encode()
    req = urllib.request.Request(
        "https://api.modrinth.com/v2/version_files",
        data=body,
        headers={
            "Content-Type": "application/json",
            "User-Agent": "east-west-tinkers-pack-builder/1.0 (mrpack packaging)",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            data = json.loads(resp.read().decode())
    except Exception as e:
        # 批量 POST 可能被出网策略拦（如后台环境 403），退回逐个 GET 查
        print(f"提示：Modrinth 批量查询失败（{e}），改逐个 GET 查询")
        data = {}
        from concurrent.futures import ThreadPoolExecutor

        def fetch(sha1):
            url = f"https://api.modrinth.com/v2/version_file/{sha1}?algorithm=sha1"
            req = urllib.request.Request(
                url,
                headers={"User-Agent": "east-west-tinkers-pack-builder/1.0 (mrpack packaging)"},
            )
            try:
                with urllib.request.urlopen(req, timeout=30) as resp:
                    return sha1, json.loads(resp.read().decode())
            except Exception:
                return sha1, None  # 404 = Modrinth 上没有这个文件，正常走内置

        with ThreadPoolExecutor(max_workers=6) as pool:
            for sha1, version in pool.map(fetch, sha1_list):
                if version:
                    data[sha1] = version
        if not data:
            print("警告：Modrinth API 完全查不到，全部 jar 改放 overrides 内置")
    result = {}
    for sha1, version in data.items():
        for f in version.get("files", []):
            if f.get("hashes", {}).get("sha1") == sha1:
                result[sha1] = f
                break
    # 本地缓存兜底：网络抖动时复用以往成功查到的引用，避免包体积失控
    cache_path = ROOT / "modrinth-cache.json"
    cache = {}
    if cache_path.is_file():
        try:
            cache = json.loads(cache_path.read_text())
        except Exception:
            cache = {}
    for sha1 in sha1_list:
        if sha1 not in result and sha1 in cache:
            result[sha1] = cache[sha1]
    cache.update(result)
    cache_path.write_text(json.dumps(cache, indent=1))
    return result


def build():
    jars, override_files = collect_sources()
    jar_info = {}
    for jar in jars:
        sha1, sha512, size = hash_file(jar)
        jar_info[jar.name] = {"path": jar, "sha1": sha1, "sha512": sha512, "size": size}

    remote = query_modrinth([info["sha1"] for info in jar_info.values()])

    files_entries = []
    bundled_jars = []  # 放 overrides/mods/ 的 jar 名
    for name in sorted(jar_info, key=str.lower):
        info = jar_info[name]
        f = remote.get(info["sha1"])
        if (
            f
            and f.get("hashes", {}).get("sha512") == info["sha512"]
            and f.get("size") == info["size"]
            and f.get("url")
        ):
            env = (
                {"client": "required", "server": "unsupported"}
                if name in CLIENT_ONLY
                else {"client": "required", "server": "required"}
            )
            files_entries.append(
                {
                    "path": f"mods/{name}",
                    "hashes": {"sha1": info["sha1"], "sha512": info["sha512"]},
                    "env": env,
                    "downloads": [f["url"]],
                    "fileSize": info["size"],
                }
            )
        else:
            if f:
                print(f"警告：{name} 在 Modrinth 查到但哈希/大小与本地不一致，改放 overrides")
            bundled_jars.append(name)

    if len(files_entries) + len(bundled_jars) != EXPECTED_JAR_COUNT:
        fail("jar 计数对不上：引用 + 内置 != 62")

    index = {
        "formatVersion": 1,
        "game": "minecraft",
        "versionId": VERSION_ID,
        "name": PACK_NAME,
        "summary": "东方道术（东方秘术）× 西方魔法（铁魔法）× 匠魂，"
        "含 FTB 任务书、命石系统与风后奇门·定盘。Minecraft 1.20.1 / Forge 47.4.29。",
        "files": files_entries,
        "dependencies": {"minecraft": MINECRAFT_VERSION, "forge": FORGE_VERSION},
    }

    with zipfile.ZipFile(OUTPUT, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as z:
        z.writestr("modrinth.index.json", json.dumps(index, ensure_ascii=False, indent=2))
        for name in bundled_jars:
            z.write(jar_info[name]["path"], f"overrides/mods/{name}")
        for p in override_files:
            z.write(p, "overrides/" + p.relative_to(ROOT).as_posix())

    return jar_info, files_entries, bundled_jars, override_files


def verify(jar_info, files_entries, bundled_jars, override_files):
    """验证成品本身：条目、哈希/大小、overrides 逐文件一致、全新解压结构。"""
    problems = []
    with zipfile.ZipFile(OUTPUT) as z:
        names = z.namelist()
        if "modrinth.index.json" not in names:
            problems.append("modrinth.index.json 不在包根目录")
        for n in names:
            if n.startswith(FORBIDDEN_PREFIXES) or "/saves/" in n or n.endswith(".log"):
                problems.append(f"包里混入不应有的条目：{n}")
        index = json.loads(z.read("modrinth.index.json").decode())

        # index 引用：每个文件哈希/大小与本地 jar 一致
        seen = []
        for entry in index["files"]:
            jar_name = entry["path"].removeprefix("mods/")
            seen.append(jar_name)
            local = jar_info.get(jar_name)
            if local is None:
                problems.append(f"index 引用了本地不存在的 jar：{jar_name}")
                continue
            if entry["hashes"]["sha1"] != local["sha1"]:
                problems.append(f"{jar_name} sha1 与本地不一致")
            if entry["hashes"]["sha512"] != local["sha512"]:
                problems.append(f"{jar_name} sha512 与本地不一致")
            if entry["fileSize"] != local["size"]:
                problems.append(f"{jar_name} fileSize 与本地不一致")
            if not entry["downloads"] or not entry["downloads"][0].startswith("https://"):
                problems.append(f"{jar_name} 缺少下载 URL")
        # overrides 内置 jar：与本地逐字节一致
        for name in bundled_jars:
            seen.append(name)
            arc = f"overrides/mods/{name}"
            if arc not in names:
                problems.append(f"overrides 缺少内置 jar：{name}")
            elif hashlib.sha256(z.read(arc)).hexdigest() != hashlib.sha256(
                jar_info[name]["path"].read_bytes()
            ).hexdigest():
                problems.append(f"overrides 内置 jar 与源文件不一致：{name}")
        if len(seen) != EXPECTED_JAR_COUNT or len(set(seen)) != EXPECTED_JAR_COUNT:
            problems.append(f"jar 总数/去重不对：共 {len(seen)} 条，去重后 {len(set(seen))}")
        if set(seen) != set(jar_info):
            problems.append("包内 jar 集合与 mods/ 不一致")

        # overrides 的 config/kubejs 与源目录逐文件一致、一个不少
        expected_overrides = {
            "overrides/" + p.relative_to(ROOT).as_posix() for p in override_files
        }
        actual_overrides = {
            n for n in names if n.startswith(("overrides/config/", "overrides/kubejs/"))
        }
        if actual_overrides != expected_overrides:
            problems.append(
                f"overrides config/kubejs 与源目录不一致："
                f"缺 {sorted(expected_overrides - actual_overrides)}，"
                f"多 {sorted(actual_overrides - expected_overrides)}"
            )
        for arc in sorted(expected_overrides & actual_overrides):
            src = ROOT / arc.removeprefix("overrides/")
            if z.read(arc) != src.read_bytes():
                problems.append(f"overrides 文件内容与源不一致：{arc}")

        deps = index.get("dependencies", {})
        if deps.get("minecraft") != MINECRAFT_VERSION or deps.get("forge") != FORGE_VERSION:
            problems.append(f"dependencies 不对：{deps}")
        for entry in index["files"]:
            want_server = "unsupported" if entry["path"].removeprefix("mods/") in CLIENT_ONLY else "required"
            if entry["env"]["client"] != "required" or entry["env"]["server"] != want_server:
                problems.append(f"{entry['path']} env 不对：{entry['env']}")

        # 模拟全新解压：结构完整性
        with tempfile.TemporaryDirectory() as td:
            z.extractall(td)
            td = Path(td)
            if not (td / "modrinth.index.json").is_file():
                problems.append("全新解压后根目录没有 modrinth.index.json")
            for rel in REQUIRED_FTBQUESTS + REQUIRED_KUBEJS:
                if not (td / "overrides" / rel).is_file():
                    problems.append(f"全新解压后 overrides 缺少：{rel}")
            extracted_mods = list((td / "overrides/mods").glob("*.jar"))
            if len(extracted_mods) != len(bundled_jars):
                problems.append("全新解压后 overrides/mods jar 数不对")

    if problems:
        for p in problems:
            print(f"验证不通过：{p}", file=sys.stderr)
        sys.exit(1)
    return len(names)


def update_manifest(entry_count, ref_count, bundled_jars):
    manifest = ROOT / "manifest.md"
    size = OUTPUT.stat().st_size
    sha256 = hashlib.sha256(OUTPUT.read_bytes()).hexdigest()
    bundled_list = "、".join(f"`{n}`" for n in bundled_jars)
    section = f"""<!-- mrpack-build:start -->
## PCL 导入包（.mrpack）打包记录（{date.today().isoformat()}）

- 产物：`{OUTPUT.name}`（项目根目录），{size} 字节（约 {size / 1024 / 1024:.1f} MB），sha256 `{sha256}`，包内共 {entry_count} 个条目。
- 结构：`modrinth.index.json` 在包根目录；dependencies 为 Minecraft {MINECRAFT_VERSION} / Forge {FORGE_VERSION}。
- 62 个 jar 分布：{ref_count} 个走 Modrinth 官方 CDN 引用（index 的 files，导入时启动器联网下载，哈希/大小已与本地逐一核对一致）；{len(bundled_jars)} 个查不到哈希或为自研、直接内置在 `overrides/mods/`：{bundled_list}。
- overrides 整套放入：`config/ftbquests/` 全部 7 个文件（序章+三章+命格图鉴）与 `kubejs/` 全部文件（命石系统、互锁、掉落平衡、贴图、武器动作数据），与源目录逐文件核对一致；server/、client-test/、存档、日志未进包。
- env：Oculus 客户端 required / 服务端 unsupported（纯客户端光影，服务器装了会崩）；其余全部双端 required。
- 验证：打包脚本 `build_mrpack.py` 内置完整性检查（62 jar 全 accounted、任务书章节与 kubejs 关键脚本齐全，缺了报错退出）并对成品本身复验——条目清单、index 哈希/大小、overrides 逐文件一致、模拟全新解压结构，全部通过。以后重打包跑 `python3 build_mrpack.py`。
- 导入注意：PCL 导入后会自动联网下载 Modrinth 引用的 {ref_count} 个模组，需要联网；Oculus 只进客户端。
<!-- mrpack-build:end -->
"""
    text = manifest.read_text(encoding="utf-8")
    start, end = "<!-- mrpack-build:start -->", "<!-- mrpack-build:end -->"
    if start in text and end in text:
        text = text[: text.index(start)] + section + text[text.index(end) + len(end):].lstrip("\n")
    else:
        text = text.rstrip("\n") + "\n\n---\n\n" + section
    manifest.write_text(text, encoding="utf-8")


def main():
    jar_info, files_entries, bundled_jars, override_files = build()
    entry_count = verify(jar_info, files_entries, bundled_jars, override_files)
    update_manifest(entry_count, len(files_entries), bundled_jars)
    size = OUTPUT.stat().st_size
    print(f"产物：{OUTPUT}")
    print(f"大小：{size} 字节（约 {size / 1024 / 1024:.1f} MB），包内条目 {entry_count} 个")
    print(f"62 个 jar：Modrinth 引用 {len(files_entries)} 个，overrides 内置 {len(bundled_jars)} 个")
    print("内置 jar：" + "、".join(bundled_jars))
    print(f"overrides config/kubejs 文件：{len(override_files)} 个（整套）")
    print("验证：全部通过（条目/哈希/大小/overrides 逐文件一致/全新解压结构）")
    print("manifest.md 打包记录已更新")


if __name__ == "__main__":
    main()
