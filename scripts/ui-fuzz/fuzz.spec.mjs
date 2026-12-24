import { test } from "@playwright/test";
import * as fc from "fast-check";
import { randomUUID } from "node:crypto";
import { copyFileSync, existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { actionArbitrary, createCoverage, isLocal, runSession } from "./fuzz.mjs";

const env = process.env;
// FUZZ_REPLAY=<증거>/shard-N/failure-actions.json: 저장된 조작열을 그대로 한 번 실행한다.
const replay = env.FUZZ_REPLAY ? JSON.parse(readFileSync(env.FUZZ_REPLAY, "utf8")) : null;
const base = env.FUZZ_BASE ?? "http://localhost:3000";
const api = env.FUZZ_API ?? "http://localhost:18080";
const routes = (replay?.route ?? env.FUZZ_ROUTE ?? "/markets/BTCUSDT").split(",");
const focusSource = replay ? replay.focus : env.FUZZ_FOCUS;
const focus = focusSource ? new RegExp(focusSource, "i") : null;
const ignore = (env.FUZZ_IGNORE ?? "").split(",").filter(Boolean);
const numRuns = Number(env.FUZZ_RUNS ?? 20);
const maxLength = Number(env.FUZZ_ACTIONS ?? 35);
const seed = Number(env.FUZZ_SEED ?? Date.now() % 1e9);
const exploreMs = Number(env.FUZZ_TIME_MS ?? 60000);
const shrinkMs = Number(env.FUZZ_SHRINK_MS ?? 40000);
const shards = replay ? 1 : Number(env.FUZZ_SHARDS ?? 4);
const isAnonymous = replay ? replay.isAnonymous : env.FUZZ_ANON === "1";
if (!isLocal(base) || !isLocal(api)) throw new Error("로컬 주소만 퍼징할 수 있습니다.");

/** 세션마다 새 계정을 만든다. cookie는 context에 자동 저장된다. */
async function signIn(context) {
  const account = `fuzz_${randomUUID().slice(0, 13).replace("-", "")}`;
  const password = "FuzzPass123!";
  const post = async (name, data) => {
    const response = await context.request.post(`${api}/api/futures/auth/${name}`, { data, headers: { Origin: base } });
    if (!response.ok()) throw new Error(`[env] auth/${name} ${response.status()}: npm run fuzz:stack -- up 으로 띄운 backend인지 확인하세요.`);
  };
  await post("register", { account, password, name: "Fuzz User", nickname: account, phoneNumber: "010-0000-0000", email: `${account}@fuzz.local` });
  await post("login", { account, password });
}

for (let shard = 0; shard < shards; shard++) {
  const route = routes[shard % routes.length];
  test(`shard ${shard} ${route}`, async ({ browser }) => {
    const dir = join(env.FUZZ_OUT, `shard-${shard}`);
    mkdirSync(dir, { recursive: true });
    const coverage = createCoverage();
    const lowViolations = new Map();
    const shardSeed = seed + shard;
    let sessions = 0, minimal = null, targetId = null, details = null, isInterrupted = false;
    let deadline = Date.now() + exploreMs;

    const property = fc.asyncProperty(replay ? fc.constant(replay.actions) : fc.array(actionArbitrary, { minLength: 1, maxLength, size: "max" }), async (actions) => {
      // 시간이 다 되면 남은 탐색/축소를 건너뛴다. 이미 찾은 가장 짧은 실패는 유지된다.
      if (Date.now() > deadline) { isInterrupted = true; return; }
      sessions++;
      const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      try {
        await context.tracing.start({ screenshots: true, snapshots: true });
        if (!isAnonymous) await signIn(context);
        const result = await runSession(context, { actions, route, base, focus, ignore, coverage, screenshot: join(dir, "current.png") });
        // 축소 중에는 처음 찾은 위반만 좇아 다른 결함으로 옮겨가지 않게 한다.
        const failed = result.violations.filter((v) => v.severity !== "low" && (!targetId || v.id === targetId));
        for (const v of result.violations) if (v.severity === "low") lowViolations.set(v.message.slice(0, 120), v);
        // 실패할 때만 failure-*를 덮어쓰므로 축소가 끝나면 최소 재현 증거가 남는다.
        const isEvidence = failed.length > 0 || !minimal; // 실패가 없으면 마지막 정상 세션을 표본으로 남긴다
        const name = failed.length ? "failure" : "sample";
        await context.tracing.stop(isEvidence ? { path: join(dir, `${name}-trace.zip`) } : {});
        if (isEvidence) {
          for (const key of ["steps", "network", "console"]) writeFileSync(join(dir, `${name}-${key}.jsonl`), result[key].map((row) => JSON.stringify(row)).join("\n") + "\n");
          writeFileSync(join(dir, `${name}-actions.json`), JSON.stringify({ route, focus: focusSource, isAnonymous, actions: result.actions }));
          if (existsSync(join(dir, "current.png"))) copyFileSync(join(dir, "current.png"), join(dir, `${name}.png`));
        }
        if (!failed.length) return;
        if (!targetId) { targetId = failed[0].id; deadline = Date.now() + shrinkMs; }
        minimal = { violations: failed, steps: result.steps.map((s) => `${s.step}. ${s.kind} ${s.did ?? `(건너뜀: ${s.skipped})`}`) };
        throw new Error(failed.map((v) => `${v.id}: ${v.message}`).join("\n"));
      } catch (error) {
        if (!targetId) deadline = 0; // 불변식 위반이 아닌 환경 오류는 축소할 의미가 없다.
        throw error;
      } finally {
        await context.close();
      }
    });

    const captureDetails = () => ({ onAllRunsComplete: (runDetails) => { details = runDetails; } });
    await fc.assert(property, { seed: shardSeed, numRuns: replay ? 1 : numRuns, noDefaultPlugins: true, plugins: [captureDetails] });
    const error = details.errorInstance ? String(details.errorInstance.message ?? details.errorInstance) : null;
    writeFileSync(join(dir, "result.json"), JSON.stringify({
      shard, route, sessions, seed: shardSeed, shrinks: details.numShrinks, interrupted: isInterrupted, error,
      minimal, low: [...lowViolations.values()], coverage: { ...coverage, seen: [...coverage.seen] },
    }));
    if (details.failed && error) throw new Error(`${error}\n재현: FUZZ_REPLAY='${join(dir, "failure-actions.json")}' npm run fuzz:ui`);
  });
}
