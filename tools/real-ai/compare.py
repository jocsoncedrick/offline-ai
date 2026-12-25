"""Asks Gemma 4 the app's own prompts on this computer and counts the figures that come back right.

Usage: compare.py MODEL CASES OUT WAY [REPEATS] [TOKENS]

WAY is "half" (the graphics chip as the engine sets it up by itself), "full" (the graphics chip at
full precision, as the app asks for) or "cpu". Each answer is added to OUT as one line of JSON, so
the ways can be run one after another: compare.py summary OUT prints them side by side.
compare.py get E2B|E4B MODEL downloads the model file the app uses, and checks its fingerprint.
"""
import ast, collections, hashlib, json, operator, os, pathlib, re, subprocess, sys, time

MODELS = pathlib.Path(__file__).parents[2] / "app/src/main/java/com/offlineai/assistant/model/Models.kt"

SIGNS = {ast.Add: operator.add, ast.Sub: operator.sub, ast.Mult: operator.mul, ast.Div: operator.truediv,
         ast.Pow: operator.pow, ast.USub: operator.neg}


def work_out(text):
    """Plain sums only. The app's own calculator knows far more, but these questions don't need it."""
    text = text.replace("×", "*").replace("÷", "/").replace("^", "**").replace(",", "")
    text = re.sub(r"(\d+(?:\.\d+)?)\s*%\s*of\b", r"(\1/100)*", text)
    text = re.sub(r"(\d+(?:\.\d+)?)\s*%", r"(\1/100)", text)

    def value(node):
        if isinstance(node, ast.Constant) and isinstance(node.value, (int, float)):
            return node.value
        if isinstance(node, ast.BinOp) and type(node.op) in SIGNS:
            return SIGNS[type(node.op)](value(node.left), value(node.right))
        if isinstance(node, ast.UnaryOp) and type(node.op) in SIGNS:
            return SIGNS[type(node.op)](value(node.operand))
        if isinstance(node, ast.Call) and getattr(node.func, "id", "") == "sqrt":
            return value(node.args[0]) ** 0.5
        raise ValueError(text)

    return f"{value(ast.parse(text.strip(), mode='eval').body):.10g}"


def holds(answer, figure):
    """True when the answer holds the figure on its own, and not as part of a longer number."""
    plain = answer.translate({0x660 + d: str(d) for d in range(10)} | {0x66B: ".", 0x66C: ","})
    plain = re.sub(r"(?<=\d),(?=\d{3}(?!\d))", "", plain)
    whole, _, part = figure.partition(".")
    part = part.rstrip("0")
    end = rf"\.{part}0*" if part else r"(?:\.0+)?"
    return re.search(rf"(?<![\d.]){whole}{end}(?!\.?\d)", plain) is not None


def get(name, path):
    spec = re.search(rf"val {name} =\s*ModelSpec\((.*?)\n    \)", MODELS.read_text(), re.S).group(1)
    told = dict(re.findall(r'(\w+) = "([^"]+)"', spec))
    address = f"https://huggingface.co/{told['repo']}/resolve/{told['commit']}/{told['fileName']}"
    subprocess.run(["curl", "-sSfL", "--retry", "5", "-o", path, address], check=True)
    with open(path, "rb") as f:
        found = hashlib.file_digest(f, "sha256").hexdigest()
    if found != told["sha256"]:
        sys.exit(f"{address} has the fingerprint {found}, not {told['sha256']}")
    print(f"{told['displayName']}: {os.path.getsize(path) / 1e9:.2f} GB, fingerprint right")


def ask_all(model, cases, out, way, repeats, tokens):
    import litert_lm

    class Calculator(litert_lm.Tool):
        def __init__(self, description):
            self.description, self.used = description, []

        def get_tool_description(self):
            return self.description

        def execute(self, param):
            expression = str(param.get("expression", ""))
            try:
                result = {"result": work_out(expression)}
            except Exception:
                result = {"error": "That cannot be calculated"}
            self.used.append(f"{expression} -> {next(iter(result.values()))}")
            return result

    litert_lm.set_min_log_severity(litert_lm.LogSeverity.INFO)
    began = time.time()
    folder = f"cache-{way}"
    os.makedirs(folder, exist_ok=True)
    engine = litert_lm.Engine(
        model,
        backend=litert_lm.Backend.CPU() if way == "cpu" else litert_lm.Backend.GPU(),
        max_num_tokens=tokens,
        cache_dir=folder,
        activation_data_type=litert_lm.ActivationDataType.FLOAT32 if way == "full" else None,
    )
    print(f"## {way}: started in {time.time() - began:.0f} s", flush=True)
    litert_lm.set_min_log_severity(litert_lm.LogSeverity.ERROR)
    with open(out, "a", encoding="utf-8") as saved:
        for case in cases:
            for think in (False, True):
                if think and case["id"] == "digits-invoices":
                    continue  # copying a long list needs the room that the reasoning would take
                for seed in range(1, repeats + 1):
                    tools = [Calculator(t) for t in case.get("tools", [])]
                    began = time.time()
                    row = {"way": way, "id": case["id"], "think": think, "seed": seed, "of": len(case["want"])}
                    try:
                        with engine.create_conversation(
                            system_message=case["system"],
                            tools=tools or None,
                            extra_context={"enable_thinking": think},
                            sampler_config=litert_lm.SamplerConfig(top_k=64, top_p=0.95, temperature=case["temperature"], seed=seed),
                            max_output_tokens=2048 if think else 1024,
                        ) as chat:
                            reply = chat.send_message(case["user"])
                            row["tokens"] = chat.token_count
                        content = reply.get("content") or ""
                        if not isinstance(content, str):
                            content = "".join(part.get("text", "") for part in content)
                        row["answer"] = content
                        row["thought"] = (reply.get("channels") or {}).get("thought", "")
                    except Exception as e:
                        row["answer"], row["error"] = "", f"{type(e).__name__}: {e}"
                    row["seconds"] = round(time.time() - began, 1)
                    row["calculator"] = [use for tool in tools for use in tool.used]
                    row["missing"] = [w[0] for w in case["want"] if not any(holds(row["answer"], f) for f in w)]
                    row["right"] = row["of"] - len(row["missing"])
                    saved.write(json.dumps(row, ensure_ascii=False) + "\n")
                    saved.flush()
                    print(f"{way} {row['id']} think={think} seed={seed}: {row['right']} of {row['of']} right, "
                          f"{row.get('tokens')} tokens, {row['seconds']} s, calculator {row['calculator']}, "
                          f"missing {row['missing'][:8]}, {row.get('error', '')} answer: "
                          f"{row['answer'][:700]!r}", flush=True)
    engine.close()


def summary(out):
    rows = [json.loads(line) for line in open(out, encoding="utf-8")]
    ways = list(dict.fromkeys(r["way"] for r in rows))
    table = collections.defaultdict(list)
    for r in rows:
        table[r["id"], r["think"], r["way"]].append(r)
    print(f"{'question':<22}{'think':<7}" + "".join(f"{w + ' (figures right, all right, s)':<40}" for w in ways))
    for name, think in dict.fromkeys((r["id"], r["think"]) for r in rows):
        line = f"{name:<22}{'on' if think else 'off':<7}"
        for w in ways:
            rs = table[name, think, w]
            if rs:
                line += f"{sum(r['right'] for r in rs)}/{sum(r['of'] for r in rs)}, {sum(not r['missing'] for r in rs)}/{len(rs)} answers, {sum(r['seconds'] for r in rs) / len(rs):.1f} s".ljust(40)
        print(line)
    for w in ways:
        rs = [r for r in rows if r["way"] == w]
        print(f"{w}: {sum(r['right'] for r in rs)} of {sum(r['of'] for r in rs)} figures right, "
              f"{sum(not r['missing'] for r in rs)} of {len(rs)} answers fully right, {sum('error' in r for r in rs)} errors")


if __name__ == "__main__":
    if sys.argv[1] == "summary":
        summary(sys.argv[2])
    elif sys.argv[1] == "get":
        get(sys.argv[2], sys.argv[3])
    else:
        model, cases, out, way = sys.argv[1:5]
        chosen = [c for c in json.load(open(cases, encoding="utf-8")) if "want" in c]
        ask_all(model, chosen, out, way, int(sys.argv[5]) if len(sys.argv) > 5 else 3, int(sys.argv[6]) if len(sys.argv) > 6 else 8192)
