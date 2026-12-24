// shard 결과를 에이전트가 읽을 작은 summary.json과 화면 흐름도 flow.mmd로 합친다.
import { existsSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { join } from "node:path";

export default function mergeEvidence() {
  const out = process.env.FUZZ_OUT;
  if (!existsSync(out)) return;
  const dirs = readdirSync(out).filter((name) => name.startsWith("shard-"));
  const results = dirs.filter((name) => existsSync(join(out, name, "result.json"))).map((name) => JSON.parse(readFileSync(join(out, name, "result.json"), "utf8")));
  for (const name of dirs) rmSync(join(out, name, "current.png"), { force: true });
  const sum = (target, source) => { for (const [key, count] of Object.entries(source)) target[key] = (target[key] ?? 0) + count; return target; };
  const exercised = {}, transitions = {}, api = {}, seen = new Set();
  for (const { coverage } of results) {
    sum(exercised, coverage.exercised); sum(transitions, coverage.transitions);
    for (const [key, statuses] of Object.entries(coverage.api)) sum(api[key] ??= {}, statuses);
    coverage.seen.forEach((signature) => seen.add(signature));
  }
  const failures = results.filter((r) => r.error).map((r) => ({
    evidence: `shard-${r.shard}/failure*`, violations: r.minimal?.violations ?? [{ id: "environment", message: r.error }], minimalSteps: r.minimal?.steps.slice(-12), totalSteps: r.minimal?.steps.length, shrinks: r.shrinks, seed: r.seed, replay: r.minimal ? `FUZZ_REPLAY='${join(out, `shard-${r.shard}`, "failure-actions.json")}' npm run fuzz:ui` : null,
  }));
  const summary = {
    config: { route: process.env.FUZZ_ROUTE, focus: process.env.FUZZ_FOCUS, ignore: process.env.FUZZ_IGNORE },
    incompleteShards: dirs.length - results.length,
    sessions: results.reduce((total, r) => total + r.sessions, 0),
    interrupted: results.some((r) => r.interrupted),
    failures,
    low: results.flatMap((r) => r.low).map(({ id, message }) => ({ id, message: message.slice(0, 240) })).slice(0, 10),
    coverage: { seen: seen.size, exercised, notExercised: [...seen].filter((s) => !exercised[s]).slice(0, 25), api },
  };
  writeFileSync(join(out, "summary.json"), JSON.stringify(summary, null, 1));
  const ids = new Map();
  const node = (path) => { if (!ids.has(path)) ids.set(path, `n${ids.size}`); return `${ids.get(path)}["${path}"]`; };
  writeFileSync(join(out, "flow.mmd"), ["flowchart LR", ...Object.entries(transitions).map(([edge, count]) => { const [from, to] = edge.split(" --> "); return `  ${node(from)} -->|${count}| ${node(to)}`; })].join("\n") + "\n");
  console.log(`evidence: ${out}\nsessions=${summary.sessions} failures=${failures.length} exercised=${Object.keys(exercised).length}/${seen.size}`);
}
