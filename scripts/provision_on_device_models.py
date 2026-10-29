#!/usr/bin/env python3
"""Explicit, checksum-pinned artifact provisioning; never invoked by a build hook."""
import argparse
import hashlib
from pathlib import Path
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
ARTIFACTS = {
    "ios-quality-model": (
        "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/e87f176479d0855a907a41277aca2f8ee7a09523/Qwen3.5-4B-Q4_K_M.gguf",
        ".build/ai-provider/quality-model/Qwen3.5-4B-Q4_K_M.gguf",
        "00fe7986ff5f6b463e62455821146049db6f9313603938a70800d1fb69ef11a4",
        2740937888,
    ),
    "ios-runtime": (
        "https://github.com/ggml-org/llama.cpp/releases/download/b11425/llama-b11425-xcframework.zip",
        ".build/ai-provider/llama-b11425-xcframework.zip",
        "7f62c587764bc1da1dc8b891c0a9c7a5a2d0e8bd9e10b34e80492ceaddc15a9f",
        61992499,
    ),
    "ios-model": (
        "https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/f6d5376be1edb4d416d56da11e5397a961aca8ae/Qwen3.5-2B-Q4_K_M.gguf",
        "iosApp/iosApp/TafakkurGGUFModels/Qwen3.5-2B-Q4_K_M.gguf",
        "aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223",
        1280835840,
    ),
    "android-model": (
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1/gemma-4-E2B-it.litertlm",
        ".build/ai-provider/android-model/model.litertlm",
        "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c",
        2588147712,
    ),
    "ios-light-model": (
        "https://huggingface.co/ggml-org/Qwen3.5-0.8B-GGUF/resolve/8fea620810c4afa23dd6443f999a48574c1611a3/Qwen3.5-0.8B-Q8_0.gguf",
        "iosApp/iosApp/TafakkurGGUFModels/Qwen3.5-0.8B-Q8_0.gguf",
        "37ae482d336108d23516fa35e8e0c4126688d81018b87178a18d752a1357814f",
        833592096,
    ),
}


def digest(path):
    value = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            value.update(chunk)
    return value.hexdigest()


def provision(name):
    url, relative, expected, size = ARTIFACTS[name]
    destination = ROOT / relative
    destination.parent.mkdir(parents=True, exist_ok=True)
    if destination.is_file() and destination.stat().st_size == size and digest(destination) == expected:
        print(f"{name}: verified existing {relative}", flush=True)
        return
    partial = destination.with_suffix(destination.suffix + ".part")
    request = urllib.request.Request(url, headers={"User-Agent": "TafakkurAI-artifact-provisioner/1"})
    hashed = hashlib.sha256()
    received = 0
    progress = 0
    try:
        with urllib.request.urlopen(request, timeout=120) as response, partial.open("wb") as output:
            for chunk in iter(lambda: response.read(1024 * 1024), b""):
                received += len(chunk)
                if received > size:
                    raise ValueError("Artifact exceeds pinned size")
                output.write(chunk)
                hashed.update(chunk)
                if received - progress >= 256 * 1024 * 1024:
                    progress = received
                    print(f"{name}: {received}/{size} bytes", flush=True)
        if received != size or hashed.hexdigest() != expected:
            raise ValueError("Artifact integrity mismatch")
        partial.replace(destination)
        print(f"{name}: verified {relative} SHA256={expected}", flush=True)
    except BaseException:
        partial.unlink(missing_ok=True)
        raise


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("artifact", choices=ARTIFACTS)
    provision(parser.parse_args().artifact)
