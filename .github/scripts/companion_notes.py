"""Prepare the same Markdown preview for CI and for tagged Companion releases."""
import hashlib
import os
from pathlib import Path
import re
import subprocess

env = os.environ
tag = env["VERSION_TAG"]
version = tag[1:]
file = f"bingoreloadedcompanion-{version}-mc1.21.11.jar"
digest = hashlib.sha256((Path("build/libs") / file).read_bytes()).hexdigest()
repo = f"{env['GITHUB_SERVER_URL']}/{env['GITHUB_REPOSITORY']}"
root = Path(env["GITHUB_WORKSPACE"])
notes = root / ".github" / "companion-notes" / f"{tag}.md"


def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


# Only consider reachable numeric releases older than the version being built.
tags = git("tag", "--merged", "HEAD", "--sort=-version:refname").splitlines()
previous = next((t for t in tags if re.fullmatch(r"v\d+\.\d+(?:\.\d+)?", t)
                 and tuple(map(int, t[1:].split("."))) < tuple(map(int, version.split(".")))), None)
end = tag if env["GITHUB_REF"] == f"refs/tags/{tag}" else env["GITHUB_SHA"]
details = f"{repo}/compare/{previous}...{end}" if previous else f"{repo}/commit/{end}"
changes = notes.read_text(encoding="utf-8").strip() if notes.exists() else ""
if not changes:
    revision = f"{previous}..HEAD" if previous else "HEAD"
    subjects = git("log", "--no-merges", "--format=%s", "-30", revision).splitlines()
    changes = "\n".join(f"- {subject}" for subject in subjects) or f"- [查看变更详情]({details})"

body = f"""## 安装

**[下载 Companion {version} 客户端 JAR]({repo}/releases/download/{tag}/{file})**

适用于 Minecraft Java 版 1.21.11、Java 21、Fabric Loader {env['LOADER_VERSION']} 或更高版本及对应的 Fabric API。将下载的 JAR 放入客户端的 `mods` 文件夹，替换旧版 Companion，仅安装到客户端。沿用 Companion 1.4 任务卡同步协议，已兼容的服务器无需更新。

首次安装时辅助功能默认关闭，升级保留已有设置。在 Mod Menu → BingoReloadedCompanion → 配置中按需开启，点击「完成」保存。

## 本版变化

{changes}

JAR SHA-256

`{digest}`

[构建与测试记录]({repo}/actions/runs/{env['GITHUB_RUN_ID']}) · [变更详情]({details})
"""
Path("build/release.md").write_text(body, encoding="utf-8")
with open(env["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as summary:
    summary.write("# Companion 发布说明预览\n\n" + body)
