"""Sends each prompt case to a llama-server and saves the answers. Usage: ask.py CASES OUT [ONLY]

ONLY, when given, is a comma-separated list of id prefixes: other cases are skipped.
A case with "tools" offers them to the model; the tool calls it makes are saved with the answer
(ToolCallCheck then works each calculator call out with the app's own code).
"""
import json, sys, urllib.request

cases = json.load(open(sys.argv[1]))
only = [p for p in (sys.argv[3] if len(sys.argv) > 3 else "").split(",") if p.strip()]
if only:
    cases = [c for c in cases if any(c["id"].startswith(p.strip()) for p in only)]
out = []
for c in cases:
  for n in range(c.get("repeat", 1)):
      body = {"temperature": c.get("temperature", 1.0), "top_p": 0.95, "max_tokens": 700,
              "chat_template_kwargs": {"enable_thinking": False},
              "messages": [{"role": "system", "content": c["system"]}, {"role": "user", "content": c["user"]}]}
      if c.get("tools"):
          body["tools"] = c["tools"]
      req = urllib.request.Request("http://127.0.0.1:8080/v1/chat/completions", json.dumps(body).encode(),
                                   {"Content-Type": "application/json"})
      with urllib.request.urlopen(req, timeout=900) as r:
          message = json.load(r)["choices"][0]["message"]
      answer = message.get("content") or ""
      calls = [{"name": t["function"]["name"], "arguments": t["function"].get("arguments", "")}
               for t in (message.get("tool_calls") or [])]
      out.append({"id": c["id"], "answer": answer, "tool_calls": calls})
      shown = "".join(f"\nTOOL {t['name']} {t['arguments']}" for t in calls)
      print("==", c["id"] + (f"-{n+1}" if c.get("repeat", 1) > 1 else ""), "==\n", answer + shown, "\n", flush=True)
json.dump(out, open(sys.argv[2], "w"), ensure_ascii=False, indent=1)
