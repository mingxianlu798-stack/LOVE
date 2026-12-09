#!/usr/bin/env python3
"""
「爱情拾记」全自动 Live2D 动态立绘生图与接入脚本 (scripts/new_avatar.py)

功能：
1. 调用远程 Colab 生图接口 POST <endpoint> {"prompt": "..."} -> {"image_base64": "..."}
2. 解码 PNG 并保存到 app/src/main/assets/avatars/<id>.png
3. 更新 app/src/main/assets/avatars/avatars.json 清单
4. 自动向 app/src/main/java/com/example/ui/components/AvatarHost.kt 注册新形象
   （CompanionKernel 与设置页形象切换列表会自动识别，零手动改动）

示例：
  python3 scripts/new_avatar.py \
    --name "樱雪拾月" \
    --id "shiyue_sakura_live2d" \
    --tagline "樱花粉白系日系 Live2D 动态立绘，温柔治愈" \
    --prompt "日系二次元Live2D角色立绘..."
"""

from __future__ import annotations

import argparse
import base64
import datetime
import hashlib
import json
import os
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

DEFAULT_ENDPOINT = os.environ.get("AVATAR_DRAW_API_URL", "").strip()

DEFAULT_NEGATIVE_PROMPT = "低画质, 模糊, 畸形手指, 断肢, 复杂背景, 水印, 裁切, 多余肢体"

REPO_ROOT = Path(__file__).resolve().parent.parent
AVATARS_DIR = REPO_ROOT / "app" / "src" / "main" / "assets" / "avatars"
MANIFEST_PATH = AVATARS_DIR / "avatars.json"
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

BEGIN_MARKER = "// BEGIN AUTO-REGISTERED LIVE2D AVATARS"
END_MARKER = "// END AUTO-REGISTERED LIVE2D AVATARS"


def slugify_id(name: str, explicit_id: str | None) -> str:
    if explicit_id:
        cleaned = re.sub(r"[^a-z0-9_]+", "_", explicit_id.strip().lower()).strip("_")
        if cleaned:
            return cleaned
    ascii_part = re.sub(r"[^a-z0-9]+", "_", name.strip().lower()).strip("_")
    digest = hashlib.sha1(name.encode("utf-8")).hexdigest()[:6]
    if ascii_part:
        return f"live2d_{ascii_part}_{digest}"
    return f"live2d_shiyue_{digest}"


def build_default_live2d_prompt(name: str, raw_prompt: str) -> str:
    prompt = raw_prompt.strip()
    must_have = ["正面全身", "双手自然下垂", "纯白背景"]
    missing = [item for item in must_have if item not in prompt]
    if missing:
        prompt = f"{prompt}，{'，'.join(missing)}"
    return prompt


def _decode_base64_image(img_b64: str) -> bytes:
    if "," in img_b64 and img_b64.strip().lower().startswith("data:"):
        img_b64 = img_b64.split(",", 1)[1]
    try:
        raw_bytes = base64.b64decode(img_b64)
    except Exception as e:
        raise RuntimeError(f"Base64 解码失败: {e}") from e
    if len(raw_bytes) < 128:
        raise RuntimeError(f"解码后的图片数据过小 ({len(raw_bytes)} bytes)，可能生图失败")
    return raw_bytes


def _call_gradio_sse_api(
    origin: str,
    prompt: str,
    negative_prompt: str = DEFAULT_NEGATIVE_PROMPT,
    width: int = 768,
    height: int = 1280,
    steps: int = 28,
    cfg_scale: float = 4.0,
    seed: int = -1,
    timeout: int = 240,
) -> bytes:
    headers = {
        "Accept": "application/json",
        "User-Agent": "AiqingShiji-AvatarBuilder/1.0",
    }
    info_url = f"{origin}/gradio_api/info"
    print(f"[new_avatar] 检测到 Gradio 节点，读取接口定义: {info_url}")
    with urllib.request.urlopen(urllib.request.Request(info_url, headers=headers), timeout=20) as resp:
        info = json.loads(resp.read().decode("utf-8", errors="replace"))

    named = info.get("named_endpoints") or {}
    if not named:
        raise RuntimeError("Gradio /gradio_api/info 未暴露任何 named_endpoints")

    api_key = "/run_inference" if "/run_inference" in named else next(iter(named.keys()))
    api_name = api_key.lstrip("/")
    endpoint_meta = named[api_key]
    params_meta = endpoint_meta.get("parameters") or []

    # Build payload matching Gradio named parameter defaults
    override_values = {
        "prompt": prompt,
        "negative_prompt": negative_prompt,
        "width": width,
        "height": height,
        "steps": steps,
        "cfg_scale": cfg_scale,
        "seed": seed,
    }
    payload_obj: dict = {}
    for idx, p in enumerate(params_meta):
        pname = p.get("parameter_name")
        if not pname:
            continue
        if pname in override_values:
            payload_obj[pname] = override_values[pname]
        elif idx == 0:
            payload_obj[pname] = prompt
        elif p.get("parameter_has_default"):
            payload_obj[pname] = p.get("parameter_default")

    if not payload_obj:
        payload_obj = {"prompt": prompt}

    call_url = f"{origin}/gradio_api/call/v2/{api_name}"
    print(f"[new_avatar] 提交 Gradio 生图任务: {call_url}")
    req = urllib.request.Request(
        call_url,
        data=json.dumps(payload_obj, ensure_ascii=False).encode("utf-8"),
        headers={
            **headers,
            "Content-Type": "application/json; charset=utf-8",
        },
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        submit_data = json.loads(resp.read().decode("utf-8", errors="replace"))

    event_id = submit_data.get("event_id")
    if not event_id:
        raise RuntimeError(f"Gradio 未返回 event_id: {submit_data}")

    stream_url = f"{origin}/gradio_api/call/{api_name}/{event_id}"
    print(f"[new_avatar] 等待远程推理完成 (event_id={event_id})...")
    stream_req = urllib.request.Request(
        stream_url,
        headers={"Accept": "text/event-stream", "User-Agent": "AiqingShiji-AvatarBuilder/1.0"},
        method="GET",
    )
    current_event = None
    result_data = None
    with urllib.request.urlopen(stream_req, timeout=timeout) as resp:
        for raw_line in resp:
            line = raw_line.decode("utf-8", errors="replace").strip()
            if not line:
                continue
            if line.startswith("event:"):
                current_event = line.split(":", 1)[1].strip()
            elif line.startswith("data:"):
                payload_str = line.split(":", 1)[1].strip()
                if current_event == "error":
                    raise RuntimeError(f"Gradio 推理失败: {payload_str}")
                if current_event == "complete":
                    result_data = json.loads(payload_str)
                    break

    if not result_data:
        raise RuntimeError("Gradio 事件流结束但未收到 complete 结果")

    first = result_data[0] if isinstance(result_data, list) and result_data else result_data
    if isinstance(first, str):
        if first.startswith("http://") or first.startswith("https://"):
            img_url = first
        elif first.startswith("data:image/"):
            return _decode_base64_image(first)
        else:
            img_url = f"{origin}/gradio_api/file={urllib.parse.quote(first, safe='/')}"
    elif isinstance(first, dict):
        img_url = first.get("url")
        if not img_url and first.get("path"):
            img_url = f"{origin}/gradio_api/file={urllib.parse.quote(first['path'], safe='/')}"
        if img_url and img_url.startswith("data:image/"):
            return _decode_base64_image(img_url)
    else:
        raise RuntimeError(f"无法解析 Gradio 返回的图片对象: {first}")

    if not img_url:
        raise RuntimeError(f"Gradio 返回结果缺少图片 URL/path: {first}")

    print(f"[new_avatar] 正在下载生成立绘: {img_url}")
    with urllib.request.urlopen(urllib.request.Request(img_url, headers=headers), timeout=60) as img_resp:
        raw_bytes = img_resp.read()

    if len(raw_bytes) < 128:
        raise RuntimeError(f"下载的图片数据过小 ({len(raw_bytes)} bytes)")
    return raw_bytes


def call_draw_api(
    endpoint: str,
    prompt: str,
    negative_prompt: str = DEFAULT_NEGATIVE_PROMPT,
    width: int = 768,
    height: int = 1280,
    steps: int = 28,
    cfg_scale: float = 4.0,
    seed: int = -1,
    timeout: int = 240,
) -> bytes:
    parsed = urllib.parse.urlparse(endpoint)
    origin = f"{parsed.scheme}://{parsed.netloc}"

    print(f"[new_avatar] 正在调用远程生图接口: {endpoint}")
    print(f"[new_avatar] 提示词: {prompt}")

    # 如果用户只传了 Gradio 根地址，直接走 Gradio SSE
    if parsed.path in ("", "/"):
        return _call_gradio_sse_api(
            origin=origin,
            prompt=prompt,
            negative_prompt=negative_prompt,
            width=width,
            height=height,
            steps=steps,
            cfg_scale=cfg_scale,
            seed=seed,
            timeout=timeout,
        )

    payload = json.dumps({"prompt": prompt}, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(
        endpoint,
        data=payload,
        headers={
            "Content-Type": "application/json; charset=utf-8",
            "Accept": "application/json",
            "User-Agent": "AiqingShiji-AvatarBuilder/1.0",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            status = resp.getcode()
            body = resp.read().decode("utf-8", errors="replace")
    except urllib.error.HTTPError as e:
        err_body = e.read().decode("utf-8", errors="replace")[:500]
        if e.code == 404 and "gradio.live" in parsed.netloc.lower():
            print(f"[new_avatar] {endpoint} 返回 404，自动切换到 Gradio 6 API 协议...")
            return _call_gradio_sse_api(
                origin=origin,
                prompt=prompt,
                negative_prompt=negative_prompt,
                width=width,
                height=height,
                steps=steps,
                cfg_scale=cfg_scale,
                seed=seed,
                timeout=timeout,
            )
        raise RuntimeError(f"远程接口返回 HTTP {e.code}: {err_body}") from e
    except urllib.error.URLError as e:
        raise RuntimeError(f"无法连接远程生图接口 ({endpoint}): {e.reason}") from e

    if status < 200 or status >= 300:
        raise RuntimeError(f"远程接口返回非成功状态码 {status}: {body[:500]}")

    try:
        data = json.loads(body)
    except json.JSONDecodeError as e:
        raise RuntimeError(f"接口返回不是合法 JSON: {body[:300]}") from e

    img_b64 = data.get("image_base64")
    if not img_b64 or not isinstance(img_b64, str):
        raise RuntimeError(f"返回 JSON 缺少 image_base64 字段，实际键: {list(data.keys())}")

    return _decode_base64_image(img_b64)


def load_manifest() -> list[dict]:
    if not MANIFEST_PATH.exists():
        return []
    try:
        data = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
        return data if isinstance(data, list) else []
    except Exception:
        return []


def save_manifest(entries: list[dict]) -> None:
    AVATARS_DIR.mkdir(parents=True, exist_ok=True)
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
        raise RuntimeError("AvatarHost.kt 缺少自动注册标记块 (BEGIN/END AUTO-REGISTERED LIVE2D AVATARS)")

    lines = [BEGIN_MARKER, "val autoRegisteredLive2DAvatars: List<AvatarRenderer> = listOf("]
    for idx, entry in enumerate(entries):
        comma = "," if idx < len(entries) - 1 else ""
        lines.append("    AssetLive2DAvatarRenderer(")
        lines.append(f'        id = "{kotlin_escape(entry["id"])}",')
        lines.append(f'        displayName = "{kotlin_escape(entry["displayName"])}",')
        lines.append(f'        tagline = "{kotlin_escape(entry["tagline"])}",')
        lines.append(f'        assetFileName = "{kotlin_escape(entry["assetFile"])}"')
        lines.append(f"    ){comma}")
    lines.append(")")
    lines.append(END_MARKER)

    new_block = "\n".join(lines)
    updated = content[:start_idx] + new_block + content[end_idx + len(END_MARKER):]
    AVATAR_HOST_PATH.write_text(updated, encoding="utf-8")
    print(f"[new_avatar] 已自动同步注册 {len(entries)} 个 Live2D 立绘形象到 AvatarHost.kt")


def register_avatar(
    avatar_id: str,
    display_name: str,
    tagline: str,
    asset_file: str,
    prompt: str,
) -> None:
    entries = load_manifest()
    now_iso = datetime.datetime.now(datetime.timezone.utc).isoformat()
    record = {
        "id": avatar_id,
        "displayName": display_name,
        "tagline": tagline,
        "assetFile": asset_file,
        "prompt": prompt,
        "updatedAt": now_iso,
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


def ensure_png_bytes(raw_bytes: bytes) -> bytes:
    """如果远程返回的是 WebP/JPEG 等非 PNG 格式，自动用 convert/ffmpeg 转为标准 PNG。"""
    if raw_bytes.startswith(b"\x89PNG\r\n\x1a\n"):
        return raw_bytes
    import shutil
    import subprocess
    import tempfile

    converter = shutil.which("convert")
    ffmpeg = shutil.which("ffmpeg")
    if not converter and not ffmpeg:
        return raw_bytes

    src_ext = ".webp" if raw_bytes[:4] == b"RIFF" and raw_bytes[8:12] == b"WEBP" else ".img"
    with tempfile.TemporaryDirectory() as tmpdir:
        src_path = Path(tmpdir) / f"in{src_ext}"
        dst_path = Path(tmpdir) / "out.png"
        src_path.write_bytes(raw_bytes)
        try:
            if converter:
                subprocess.run([converter, str(src_path), f"png:{dst_path}"], check=True, capture_output=True)
            else:
                subprocess.run([ffmpeg, "-y", "-i", str(src_path), str(dst_path)], check=True, capture_output=True)
            if dst_path.exists() and dst_path.stat().st_size > 128:
                return dst_path.read_bytes()
        except Exception as exc:
            print(f"[new_avatar] WARN: 自动转标准 PNG 失败（保留原格式，Android 原生可解码）: {exc}")
    return raw_bytes


def main() -> int:
    parser = argparse.ArgumentParser(description="全自动远程生图并注册 Live2D 风格动态立绘形象")
    parser.add_argument("--name", required=True, help="形象展示名称（如：樱雪拾月）")
    parser.add_argument("--prompt", required=True, help="中文生图提示词")
    parser.add_argument("--id", default=None, help="可选形象 ID（英文小写下划线）")
    parser.add_argument("--tagline", default="Live2D 动态呼吸立绘，轻触互动", help="形象简介")
    parser.add_argument("--endpoint", default=DEFAULT_ENDPOINT, help="远程生图接口地址")
    parser.add_argument("--timeout", type=int, default=240, help="请求超时秒数")
    args = parser.parse_args()

    endpoint = (args.endpoint or "").strip()
    if not endpoint:
        raise RuntimeError(
            "未配置生图接口地址，请通过 --endpoint <url> 参数或 AVATAR_DRAW_API_URL 环境变量指定。"
        )

    avatar_id = slugify_id(args.name, args.id)
    final_prompt = build_default_live2d_prompt(args.name, args.prompt)
    raw_bytes = call_draw_api(endpoint, final_prompt, timeout=args.timeout)
    png_bytes = ensure_png_bytes(raw_bytes)

    AVATARS_DIR.mkdir(parents=True, exist_ok=True)
    asset_file = f"{avatar_id}.png"
    target_png = AVATARS_DIR / asset_file
    target_png.write_bytes(png_bytes)
    print(f"[new_avatar] 已保存立绘 PNG ({len(png_bytes)} bytes) -> {target_png}")

    register_avatar(
        avatar_id=avatar_id,
        display_name=args.name.strip(),
        tagline=args.tagline.strip(),
        asset_file=asset_file,
        prompt=final_prompt,
    )
    print(f"[new_avatar] 完成！新形象「{args.name}」(id={avatar_id}) 已接入应用。")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:
        print(f"[new_avatar] ERROR: {exc}", file=sys.stderr)
        raise SystemExit(1)
