"""Runs each prompt against a llama-server and records speed, memory and the answers.

Usage: bench.py NAME MODEL_FILE PID OUT_JSON
"""
import json, os, sys, time, urllib.request

name, model_file, pid, out = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4]
here = os.path.dirname(os.path.abspath(__file__))
prompts = json.load(open(os.path.join(here, "prompts.json")))
SYSTEM = ("You are Offline AI, a helpful assistant that runs privately on the user's phone. "
          "Keep your answers short, clear and polite. If you are not sure about something, say so plainly "
          "instead of guessing. Reply in the same language the user writes in. Write plain text only: never use "
          "LaTeX or dollar signs for maths, write 3 x 4 or 3 * 4 instead.")
URL = "http://127.0.0.1:8080/v1/chat/completions"

def ask(body):
    req = urllib.request.Request(URL, json.dumps(body).encode(), {"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=1800) as r:
        return json.load(r)

def peak_mb():
    for line in open(f"/proc/{pid}/status"):
        if line.startswith("VmHWM:"):
            return int(line.split()[1]) // 1024
    return None

base = {"temperature": 0.3, "top_p": 0.95, "max_tokens": 600,
        "chat_template_kwargs": {"enable_thinking": False}}
results = []
for p in prompts:
    t = time.time()
    r = ask(dict(base, messages=[{"role": "system", "content": SYSTEM}, {"role": "user", "content": p["text"]}]))
    tm = r.get("timings", {})
    msg = r["choices"][0]["message"]
    results.append({"id": p["id"], "kind": p["kind"], "answer": msg.get("content") or "",
                    "tokens": tm.get("predicted_n"), "gen_tps": tm.get("predicted_per_second"),
                    "prompt_tps": tm.get("prompt_per_second"), "seconds": round(time.time() - t, 1)})
    print(name, p["id"], tm.get("predicted_n"), round(tm.get("predicted_per_second") or 0, 1), flush=True)

# The app's calculator: does the model call a tool instead of guessing?
tool = {"type": "function", "function": {
    "name": "calculate", "description": "Works out arithmetic exactly. Use it for any calculation.",
    "parameters": {"type": "object", "properties": {"expression": {"type": "string", "description": "For example 2350 * 0.17"}},
                   "required": ["expression"]}}}
tool_result = {}
try:
    r = ask(dict(base, tools=[tool], messages=[
        {"role": "system", "content": SYSTEM + " For any arithmetic, always call the calculate tool and use its result."},
        {"role": "user", "content": "What is 17% of 2,350?"}]))
    m = r["choices"][0]["message"]
    calls = m.get("tool_calls") or []
    tool_result = {"called": bool(calls), "call": calls[0]["function"] if calls else None, "content": m.get("content")}
except Exception as e:
    tool_result = {"called": False, "error": str(e)[:300]}

json.dump({"name": name, "file": os.path.basename(model_file), "file_mb": os.path.getsize(model_file) // (1024 * 1024),
           "peak_mb": peak_mb(), "results": results, "tool": tool_result}, open(out, "w"), ensure_ascii=False, indent=1)
