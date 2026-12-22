"""Sends each prompt case to a llama-server and saves the answers. Usage: ask.py CASES OUT"""
import json, sys, urllib.request

cases = json.load(open(sys.argv[1]))
out = []
for c in cases:
  for n in range(c.get("repeat", 1)):
      body = {"temperature": c.get("temperature", 1.0), "top_p": 0.95, "max_tokens": 700,
              "chat_template_kwargs": {"enable_thinking": False},
              "messages": [{"role": "system", "content": c["system"]}, {"role": "user", "content": c["user"]}]}
      req = urllib.request.Request("http://127.0.0.1:8080/v1/chat/completions", json.dumps(body).encode(),
                                   {"Content-Type": "application/json"})
      with urllib.request.urlopen(req, timeout=900) as r:
          answer = json.load(r)["choices"][0]["message"].get("content") or ""
      out.append({"id": c["id"], "answer": answer})
      print("==", c["id"] + (f"-{n+1}" if c.get("repeat", 1) > 1 else ""), "==\n", answer, "\n", flush=True)
json.dump(out, open(sys.argv[2], "w"), ensure_ascii=False, indent=1)
