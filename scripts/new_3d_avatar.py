#!/usr/bin/env python3
"""
「爱情拾记」全自动 3D 二次元形象（VRM / GLB）生成与接入脚本 (scripts/new_3d_avatar.py)

支持四种模型来源：
1. --source-url <url>    ：直接下载开源 .vrm / .glb 模型并验证 glTF 魔数后接入
2. --local-file <path>   ：导入本地 .vrm / .glb 文件到项目内置资源并注册
3. --provider colab      ：调用远程 Colab 3D 生成节点（自动兼容自定义 /api/generate_3d JSON 与 Gradio 6 SSE）
4. --provider tripo/meshy：调用 Tripo3D / Meshy 官方 Text-to-3D API（通过 TRIPO_API_KEY / MESHY_API_KEY 环境变量鉴权）

产出：
- 保存校验后的 .vrm / .glb 到 app/src/main/assets/avatars_3d/<id>.<ext>
- 更新 app/src/main/assets/avatars_3d/avatars_3d.json 清单
- 自动同步注册到 app/src/main/java/com/example/ui/components/AvatarHost.kt
  （CompanionKernel 与设置页形象列表自动识别，零手动改动）
"""

from __future__ import annotations

import argparse
import base64
import datetime
import hashlib
import json
import os
import re
import shutil
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

DEFAULT_COLAB_3D_ENDPOINT = os.environ.get("AVATAR_3D_API_URL", "")
REPO_ROOT = Path(__file__).resolve().parent.parent
AVATARS_3D_DIR = REPO_ROOT / "app" / "src" / "main" / "assets" / "avatars_3d"
MANIFEST_PATH = AVATARS_3D_DIR / "avatars_3d.json"
AVATAR_HOST_PATH = (
    REPO_ROOT
    / "app"
    / "src"
    / "main"
    / "java"
    / "com"
    / "example"
    / "ui"
    / "components"
    / "AvatarHost.kt"
)

BEGIN_MARKER = "// BEGIN AUTO-REGISTERED 3D AVATARS"
END_MARKER = "// END AUTO-REGISTERED 3D AVATARS"

GLB_MAGIC = b"glTF"


def slugify_id(name: str, explicit_id: str | None) -> str:
    if explicit_id:
        cleaned = re.sub(r"[^a-z0-9_]+", "_", explicit_id.strip().lower()).strip("_")
        if cleaned:
            return cleaned
    ascii_part = re.sub(r"[^a-z0-9]+", "_", name.strip().lower()).strip("_")
    digest = hashlib.sha1(name.encode("utf-8")).hexdigest()[:6]
    if ascii_part:
        return f"vrm3d_{ascii_part}_{digest}"
    return f"vrm3d_shiyue_{digest}"


def validate_3d_binary(raw_bytes: bytes, label: str = "model") -> None:
    if len(raw_bytes) < 512:
        raise RuntimeError(f"{label} 文件过小 ({len(raw_bytes)} bytes)，不是有效的 3D 模型")
    if raw_bytes[:4] != GLB_MAGIC:
        raise RuntimeError(
            f"{label} 魔数校验失败（期望二进制 glTF/VRM 头 'glTF'，实际 {raw_bytes[:8]!r}）"
        )


def infer_ext(url_or_path: str, explicit_format: str | None) -> str:
    if explicit_format:
        ext = explicit_format.strip().lower().lstrip(".")
        if ext in ("vrm", "glb"):
            return ext
    lower = url_or_path.lower().split("?", 1)[0]
    if lower.endswith(".vrm"):
        return "vrm"
    return "glb"


def download_url_bytes(url: str, timeout: int = 240, headers: dict | None = None) -> bytes:
    req_headers = {"User-Agent": "AiqingShiji-3DAvatarBuilder/1.0"}
    if headers:
        req_headers.update(headers)
    print(f"[new_3d_avatar] 正在下载 3D 模型: {url}")
    req = urllib.request.Request(url, headers=req_headers)
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        data = resp.read()
    print(f"[new_3d_avatar] 下载完成 ({len(data):,} bytes)")
    return data


def _call_gradio_3d_sse(origin: str, prompt: str, timeout: int = 300) -> tuple[bytes, str]:
    headers = {"Accept": "application/json", "User-Agent": "AiqingShiji-3DAvatarBuilder/1.0"}
    info_url = f"{origin}/gradio_api/info"
    print(f"[new_3d_avatar] 检测到 Gradio 3D 节点，读取接口定义: {info_url}")
    with urllib.request.urlopen(urllib.request.Request(info_url, headers=headers), timeout=20) as r:
        info = json.loads(r.read().decode("utf-8", errors="replace"))

    named = info.get("named_endpoints") or {}
    if not named:
        raise RuntimeError("Gradio /gradio_api/info 未暴露任何 named_endpoints")

    api_key = next(
        (k for k in named if any(w in k.lower() for w in ("3d", "mesh", "glb", "vrm", "generate", "run"))),
        next(iter(named.keys())),
    )
    api_name = api_key.lstrip("/")
    params = named[api_key].get("parameters") or []
    payload: dict = {}
    for idx, p in enumerate(params):
        pname = p.get("parameter_name")
        if not pname:
            continue
        if pname == "prompt" or idx == 0:
            payload[pname] = prompt
        elif p.get("parameter_has_default"):
            payload[pname] = p.get("parameter_default")
    if not payload:
        payload = {"prompt": prompt}

    call_url = f"{origin}/gradio_api/call/v2/{api_name}"
    req = urllib.request.Request(
        call_url,
        data=json.dumps(payload, ensure_ascii=False).encode("utf-8"),
        headers={**headers, "Content-Type": "application/json; charset=utf-8"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        event_id = json.loads(resp.read().decode("utf-8")).get("event_id")
    if not event_id:
        raise RuntimeError("Gradio 3D 节点未返回 event_id")

    stream_url = f"{origin}/gradio_api/call/{api_name}/{event_id}"
    print(f"[new_3d_avatar] 等待远程 3D 推理完成 (event_id={event_id})...")
    current_event = None
    result_data = None
    with urllib.request.urlopen(
        urllib.request.Request(stream_url, headers={"Accept": "text/event-stream"}), timeout=timeout
    ) as resp:
        for raw_line in resp:
            line = raw_line.decode("utf-8", errors="replace").strip()
            if line.startswith("event:"):
                current_event = line.split(":", 1)[1].strip()
            elif line.startswith("data:"):
                data_str = line.split(":", 1)[1].strip()
                if current_event == "error":
                    raise RuntimeError(f"Gradio 3D 推理失败: {data_str}")
                if current_event == "complete":
                    result_data = json.loads(data_str)
                    break

    if not result_data:
        raise RuntimeError("Gradio 3D 事件流未返回结果")

    items = result_data if isinstance(result_data, list) else [result_data]
    file_url = None
    for item in items:
        if isinstance(item, dict) and (item.get("url") or item.get("path")):
            file_url = item.get("url") or f"{origin}/gradio_api/file={urllib.parse.quote(item['path'], safe='/')}"
            break
        if isinstance(item, str) and (item.endswith(".glb") or item.endswith(".vrm")):
            file_url = item if item.startswith("http") else f"{origin}/gradio_api/file={urllib.parse.quote(item, safe='/')}"
            break

    if not file_url:
        raise RuntimeError(f"Gradio 3D 返回结果未包含 .glb/.vrm 路径: {items}")

    return download_url_bytes(file_url, timeout=timeout), infer_ext(file_url, None)


def call_colab_3d_api(endpoint: str, prompt: str, timeout: int = 300) -> tuple[bytes, str]:
    if not endpoint:
        raise RuntimeError("未提供 Colab 3D 节点地址，请传 --endpoint 或设置环境变量 AVATAR_3D_API_URL")
    parsed = urllib.parse.urlparse(endpoint)
    origin = f"{parsed.scheme}://{parsed.netloc}"
    if parsed.path in ("", "/"):
        return _call_gradio_3d_sse(origin, prompt, timeout=timeout)

    req = urllib.request.Request(
        endpoint,
        data=json.dumps({"prompt": prompt, "format": "glb"}, ensure_ascii=False).encode("utf-8"),
        headers={"Content-Type": "application/json; charset=utf-8", "Accept": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            data = json.loads(resp.read().decode("utf-8", errors="replace"))
    except urllib.error.HTTPError as e:
        if e.code == 404 and "gradio.live" in parsed.netloc.lower():
            return _call_gradio_3d_sse(origin, prompt, timeout=timeout)
        raise RuntimeError(f"Colab 3D 接口返回 HTTP {e.code}") from e

    if data.get("model_base64"):
        raw = base64.b64decode(data["model_base64"])
        ext = infer_ext(data.get("filename", "model.glb"), data.get("format"))
        return raw, ext
    if data.get("model_url"):
        url = data["model_url"]
        return download_url_bytes(url, timeout=timeout), infer_ext(url, data.get("format"))
    raise RuntimeError(f"Colab 3D 接口返回缺少 model_base64/model_url 字段: {list(data.keys())}")


def call_tripo_3d_api(prompt: str, timeout: int = 300) -> tuple[bytes, str]:
    api_key = os.environ.get("TRIPO_API_KEY", "").strip()
    if not api_key:
        raise RuntimeError("使用 --provider tripo 需要先设置环境变量 TRIPO_API_KEY")
    headers = {"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"}
    create_req = urllib.request.Request(
        "https://api.tripo3d.ai/v2/openapi/task",
        data=json.dumps({"type": "text_to_model", "prompt": prompt}).encode("utf-8"),
        headers=headers,
        method="POST",
    )
    with urllib.request.urlopen(create_req, timeout=30) as r:
        task_id = json.loads(r.read().decode())["data"]["task_id"]
    print(f"[new_3d_avatar] Tripo 任务已提交 (task_id={task_id})，等待生成...")

    deadline = time.time() + timeout
    while time.time() < deadline:
        time.sleep(5)
        poll_req = urllib.request.Request(
            f"https://api.tripo3d.ai/v2/openapi/task/{task_id}", headers={"Authorization": f"Bearer {api_key}"}
        )
        with urllib.request.urlopen(poll_req, timeout=20) as r:
            task = json.loads(r.read().decode())["data"]
        status = task.get("status")
        if status == "success":
            out = task.get("output") or {}
            model_url = out.get("pbr_model") or out.get("model")
            if not model_url:
                raise RuntimeError(f"Tripo 任务成功但缺少模型链接: {out}")
            return download_url_bytes(model_url, timeout=120), "glb"
        if status in ("failed", "cancelled", "unknown"):
            raise RuntimeError(f"Tripo 生成失败: {task}")
    raise RuntimeError("Tripo 3D 生成超时")


def call_meshy_3d_api(prompt: str, timeout: int = 300) -> tuple[bytes, str]:
    api_key = os.environ.get("MESHY_API_KEY", "").strip()
    if not api_key:
        raise RuntimeError("使用 --provider meshy 需要先设置环境变量 MESHY_API_KEY")
    headers = {"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"}
    create_req = urllib.request.Request(
        "https://api.meshy.ai/openapi/v2/text-to-3d",
        data=json.dumps({"mode": "preview", "prompt": prompt, "art_style": "sculpture"}).encode("utf-8"),
        headers=headers,
        method="POST",
    )
    with urllib.request.urlopen(create_req, timeout=30) as r:
        task_id = json.loads(r.read().decode())["result"]
    print(f"[new_3d_avatar] Meshy 任务已提交 (task_id={task_id})，等待生成...")

    deadline = time.time() + timeout
    while time.time() < deadline:
        time.sleep(5)
        poll_req = urllib.request.Request(
            f"https://api.meshy.ai/openapi/v2/text-to-3d/{task_id}",
            headers={"Authorization": f"Bearer {api_key}"},
        )
        with urllib.request.urlopen(poll_req, timeout=20) as r:
            task = json.loads(r.read().decode())
        status = task.get("status")
        if status == "SUCCEEDED":
            model_url = (task.get("model_urls") or {}).get("glb")
            if not model_url:
                raise RuntimeError(f"Meshy 任务成功但缺少 glb 链接: {task}")
            return download_url_bytes(model_url, timeout=120), "glb"
        if status in ("FAILED", "EXPIRED"):
            raise RuntimeError(f"Meshy 生成失败: {task}")
    raise RuntimeError("Meshy 3D 生成超时")


def load_manifest() -> list[dict]:
    if not MANIFEST_PATH.exists():
        return []
    try:
        data = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
        return data if isinstance(data, list) else []
    except Exception:
        return []


def save_manifest(entries: list[dict]) -> None:
    AVATARS_3D_DIR.mkdir(parents=True, exist_ok=True)
    MANIFEST_PATH.write_text(
        json.dumps(entries, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )


def kotlin_escape(value: str) -> str:
    return (
        value.replace("\\", "\\\\")
        .replace('"', '\\"')
        .replace("\n", " ")
        .replace("\r", " ")
        .strip()
    )


def sync_avatar_host_kotlin(entries: list[dict]) -> None:
    if not AVATAR_HOST_PATH.exists():
        raise RuntimeError(f"未找到 AvatarHost.kt: {AVATAR_HOST_PATH}")
    content = AVATAR_HOST_PATH.read_text(encoding="utf-8")
    start_idx = content.find(BEGIN_MARKER)
    end_idx = content.find(END_MARKER)
    if start_idx == -1 or end_idx == -1 or end_idx < start_idx:
        raise RuntimeError("AvatarHost.kt 缺少自动注册标记块 (BEGIN/END AUTO-REGISTERED 3D AVATARS)")

    lines = [BEGIN_MARKER, "val autoRegistered3DAvatars: List<AvatarRenderer> = listOf("]
    for idx, entry in enumerate(entries):
        comma = "," if idx < len(entries) - 1 else ""
        lines.append("    ThreeVrm3DAvatarRenderer(")
        lines.append(f'        id = "{kotlin_escape(entry["id"])}",')
        lines.append(f'        displayName = "{kotlin_escape(entry["displayName"])}",')
        lines.append(f'        tagline = "{kotlin_escape(entry["tagline"])}",')
        lines.append(f'        modelFileName = "{kotlin_escape(entry["assetFile"])}",')
        lines.append("        isUserImported = false")
        lines.append(f"    ){comma}")
    lines.append(")")
    lines.append(END_MARKER)

    new_block = "\n".join(lines)
    updated = content[:start_idx] + new_block + content[end_idx + len(END_MARKER):]
    AVATAR_HOST_PATH.write_text(updated, encoding="utf-8")
    print(f"[new_3d_avatar] 已自动同步注册 {len(entries)} 个 3D 形象到 AvatarHost.kt")


def register_3d_avatar(
    avatar_id: str,
    display_name: str,
    tagline: str,
    asset_file: str,
    ext: str,
    source_desc: str,
) -> None:
    entries = load_manifest()
    record = {
        "id": avatar_id,
        "displayName": display_name,
        "tagline": tagline,
        "assetFile": asset_file,
        "format": ext.upper(),
        "source": source_desc,
        "updatedAt": datetime.datetime.now(datetime.timezone.utc).isoformat(),
    }
    replaced = False
    for i, existing in enumerate(entries):
        if existing.get("id") == avatar_id:
            entries[i] = record
            replaced = True
            break
    if not replaced:
        entries.append(record)
    save_manifest(entries)
    sync_avatar_host_kotlin(entries)


def main() -> int:
    parser = argparse.ArgumentParser(description="全自动生成/拉取 3D (VRM/GLB) 形象并注册到爱情拾记")
    parser.add_argument("--name", required=True, help="形象展示名称（如：拾月·3D原身）")
    parser.add_argument("--id", default=None, help="可选形象 ID（英文小写下划线）")
    parser.add_argument("--tagline", default="3D 二次元实时骨骼形象，眨眼发丝物理可互动", help="形象简介")
    parser.add_argument("--prompt", default="", help="3D 生成提示词（配合 --provider colab/tripo/meshy）")
    parser.add_argument("--provider", choices=["url", "local", "colab", "tripo", "meshy"], default="url")
    parser.add_argument("--source-url", default="", help="开源 .vrm/.glb 下载直链")
    parser.add_argument("--local-file", default="", help="本地 .vrm/.glb 文件路径")
    parser.add_argument("--endpoint", default=DEFAULT_COLAB_3D_ENDPOINT, help="Colab 3D 生成节点地址")
    parser.add_argument("--format", default=None, help="强制指定格式 vrm 或 glb")
    parser.add_argument("--timeout", type=int, default=300, help="网络与推理超时秒数")
    args = parser.parse_args()

    avatar_id = slugify_id(args.name, args.id)
    if args.provider == "url":
        if not args.source_url:
            raise RuntimeError("--provider url 必须提供 --source-url")
        raw_bytes = download_url_bytes(args.source_url, timeout=args.timeout)
        ext = infer_ext(args.source_url, args.format)
        source_desc = args.source_url
    elif args.provider == "local":
        src = Path(args.local_file)
        if not src.exists():
            raise RuntimeError(f"本地模型文件不存在: {src}")
        raw_bytes = src.read_bytes()
        ext = infer_ext(str(src), args.format)
        source_desc = f"local:{src.name}"
    elif args.provider == "colab":
        if not args.prompt:
            raise RuntimeError("--provider colab 必须提供 --prompt")
        raw_bytes, ext = call_colab_3d_api(args.endpoint, args.prompt, timeout=args.timeout)
        source_desc = f"colab:{args.prompt[:80]}"
    elif args.provider == "tripo":
        if not args.prompt:
            raise RuntimeError("--provider tripo 必须提供 --prompt")
        raw_bytes, ext = call_tripo_3d_api(args.prompt, timeout=args.timeout)
        source_desc = f"tripo:{args.prompt[:80]}"
    else:
        if not args.prompt:
            raise RuntimeError("--provider meshy 必须提供 --prompt")
        raw_bytes, ext = call_meshy_3d_api(args.prompt, timeout=args.timeout)
        source_desc = f"meshy:{args.prompt[:80]}"

    validate_3d_binary(raw_bytes, label=f"{avatar_id}.{ext}")
    AVATARS_3D_DIR.mkdir(parents=True, exist_ok=True)
    asset_file = f"{avatar_id}.{ext}"
    target_path = AVATARS_3D_DIR / asset_file
    target_path.write_bytes(raw_bytes)
    print(f"[new_3d_avatar] 已保存校验通过的 {ext.upper()} 模型 ({len(raw_bytes):,} bytes) -> {target_path}")

    register_3d_avatar(
        avatar_id=avatar_id,
        display_name=args.name.strip(),
        tagline=args.tagline.strip(),
        asset_file=asset_file,
        ext=ext,
        source_desc=source_desc,
    )
    print(f"[new_3d_avatar] 完成！3D 形象「{args.name}」(id={avatar_id}) 已接入应用。")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:
        print(f"[new_3d_avatar] ERROR: {exc}", file=sys.stderr)
        raise SystemExit(1)
