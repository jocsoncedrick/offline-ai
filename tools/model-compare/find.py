"""Lists the official GGUF files for the models being compared, and whether any is gated."""
import json, urllib.request

def get(url):
    with urllib.request.urlopen(url, timeout=60) as r:
        return json.load(r)

for author, words in [("google", "gemma-4"), ("ggml-org", "gemma-4"), ("unsloth", "gemma-4-E"),
                      ("Qwen", "Qwen3.5"), ("ggml-org", "Qwen3.5"),
                      ("microsoft", "Phi-4-mini"), ("ggml-org", "phi-4-mini")]:
    try:
        models = get(f"https://huggingface.co/api/models?author={author}&search={words}&limit=40")
    except Exception as e:
        print("ERR", author, words, e); continue
    for m in models:
        mid = m["id"]
        try:
            info = get(f"https://huggingface.co/api/models/{mid}")
        except Exception as e:
            print("ERR", mid, e); continue
        files = [s["rfilename"] for s in info.get("siblings", [])]
        ggufs = [f for f in files if f.endswith(".gguf")]
        print(f"{mid} gated={info.get('gated')} license={info.get('cardData',{}).get('license') if info.get('cardData') else None} gguf={ggufs[:12]}")
