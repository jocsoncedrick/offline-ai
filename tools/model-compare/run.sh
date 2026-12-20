#!/usr/bin/env bash
# Downloads each model from its maker's official page (or llama.cpp's own ggml-org conversion),
# runs the prompts, then deletes the model to keep disk space.
set -uo pipefail
cd "$(dirname "$0")"
OUT=$PWD/out; mkdir -p "$OUT"
BIN=$HOME/llama.cpp/build/bin
WORK=/mnt/models; sudo mkdir -p $WORK; sudo chown $USER $WORK

serve_and_bench () {  # name file
  $BIN/llama-server -m "$2" -c 4096 -t $(nproc) --jinja --port 8080 > "$OUT/$1.server.log" 2>&1 &
  local pid=$!
  for i in $(seq 1 180); do curl -sf http://127.0.0.1:8080/health >/dev/null && break; sleep 2; done
  python3 bench.py "$1" "$2" $pid "$OUT/$1.json" || echo "bench failed for $1"
  kill $pid; wait $pid 2>/dev/null
}

convert () {  # repo name -> prints path of Q4_K_M file
  local dir=$WORK/$2-hf
  hf download "$1" --local-dir "$dir" --exclude "*.bin" "*.pth" "*.onnx*" >/dev/null 2>&1 || { echo "download failed $1" >&2; return 1; }
  python3 $HOME/llama.cpp/convert_hf_to_gguf.py "$dir" --outtype bf16 --outfile $WORK/$2-bf16.gguf > "$OUT/$2.convert.log" 2>&1 || { tail -20 "$OUT/$2.convert.log" >&2; return 1; }
  rm -rf "$dir"
  $BIN/llama-quantize $WORK/$2-bf16.gguf $WORK/$2-Q4_K_M.gguf Q4_K_M > "$OUT/$2.quant.log" 2>&1 || return 1
  rm -f $WORK/$2-bf16.gguf
  echo $WORK/$2-Q4_K_M.gguf
}

# Gemma 4: Google's own 4-bit (QAT Q4_0) files.
for m in E2B E4B; do
  hf download google/gemma-4-$m-it-qat-q4_0-gguf gemma-4-${m}_q4_0-it.gguf --local-dir $WORK >/dev/null 2>&1 \
    && serve_and_bench "Gemma 4 $m" $WORK/gemma-4-${m}_q4_0-it.gguf
  rm -f $WORK/gemma-4-${m}_q4_0-it.gguf
done
# Qwen 3.5 and Phi-4 Mini: the makers' own weights, turned into Q4_K_M here.
for pair in "Qwen/Qwen3.5-2B|Qwen 3.5 2B" "Qwen/Qwen3.5-4B|Qwen 3.5 4B" "microsoft/Phi-4-mini-instruct|Phi-4 Mini"; do
  repo=${pair%%|*}; name=${pair##*|}; slug=$(echo "$name" | tr ' .' '__')
  f=$(convert "$repo" "$slug") && serve_and_bench "$name" "$f"
  rm -f $WORK/$slug-*.gguf
done
ls -la "$OUT"
