#!/usr/bin/env python3
"""Validate a locally exported CoreAI folder and write its integrity manifest. Never downloads code or models."""
import argparse
import hashlib
import json
from pathlib import Path


def prepare(folder: Path, model_id: str, license_name: str, languages: list[str], minimum_memory: int) -> None:
    folder = folder.resolve(strict=True)
    if not folder.is_dir() or minimum_memory < 4_294_967_296:
        raise ValueError("Invalid folder or memory bound")
    metadata = json.loads((folder / "metadata.json").read_text())
    language = metadata.get("language", {})
    if metadata.get("metadata_version") != "0.2" or not language.get("embedded_tokenizer"):
        raise ValueError("Requires CoreAI metadata 0.2 with embedded_tokenizer=true")
    if not 768 < language.get("max_context_length", 0) <= 4096:
        raise ValueError("Export with a max_context_length between 769 and 4096")
    if not (folder / "tokenizer/tokenizer.json").is_file():
        raise ValueError("Missing local tokenizer/tokenizer.json; remote tokenizer fallback is forbidden")
    configuration = folder / "tokenizer/tokenizer_config.json"
    if not configuration.is_file() or not 0 < configuration.stat().st_size <= 1_048_576:
        raise ValueError("Requires local tokenizer/tokenizer_config.json no larger than 1 MiB")
    template = json.loads(configuration.read_text()).get("chat_template")
    if not isinstance(template, str) or not template.strip():
        raise ValueError("Requires a nonempty string chat_template in tokenizer_config.json")
    hashes = {}
    total = 0
    for path in sorted(folder.rglob("*")):
        if path.is_symlink():
            raise ValueError("Symlinks are not allowed in model resources")
        if not path.is_file() or path.name == "tafakkur-model.json":
            continue
        total += path.stat().st_size
        if total > 2_147_483_648:
            raise ValueError("Model resources exceed the 2 GiB bound")
        with path.open("rb") as stream:
            digest = hashlib.sha256()
            for chunk in iter(lambda: stream.read(65_536), b""):
                digest.update(chunk)
            hashes[path.relative_to(folder).as_posix()] = digest.hexdigest()
    if not any(name.endswith(".aimodel") for name in hashes):
        raise ValueError("Missing exported .aimodel file")
    manifest = {
        "formatVersion": 1,
        "modelId": model_id,
        "license": license_name,
        "languages": languages,
        "minimumDeviceMemoryBytes": minimum_memory,
        "files": hashes,
    }
    (folder / "tafakkur-model.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--model-id", required=True)
    parser.add_argument("--license", required=True, dest="license_name")
    parser.add_argument("--languages", nargs="+", required=True, help="Only languages evaluated for this exact export")
    parser.add_argument("--minimum-memory", type=int, default=4_294_967_296)
    args = parser.parse_args()
    prepare(args.folder, args.model_id, args.license_name, args.languages, args.minimum_memory)
