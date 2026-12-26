#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
dst=app/src/main/assets/model.gguf
sha=3d10b6ab8fc91a919534b9558e266255aca0bbc7f6d015963599aa9e74e05b1d
verify(){ printf '%s  %s\n' "$sha" "$1" | sha256sum --check -; }
if [[ -f "$dst" ]]; then verify "$dst"; exit; fi
curl --fail --location --retry 3 --continue-at - -o "$dst.part" 'https://huggingface.co/LiquidAI/LFM2.5-350M-GGUF/resolve/main/LFM2.5-350M-QAD-Q4_0.gguf'
verify "$dst.part"
mv "$dst.part" "$dst"
