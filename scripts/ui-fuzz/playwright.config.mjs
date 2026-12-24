import { defineConfig } from "@playwright/test";
import { fileURLToPath } from "node:url";

const repo = fileURLToPath(new URL("../..", import.meta.url));
const base = process.env.FUZZ_BASE ?? "http://localhost:3000";
const isSelftest = process.env.FUZZ_SELFTEST === "1";
// 동시에 실행해도 서로의 증거를 지우지 않도록 실행마다 폴더를 나눈다. worker 프로세스도 같은 증거 폴더를 쓰도록 env로 고정한다.
process.env.FUZZ_OUT ??= `${repo}.fuzz-evidence/${new Date().toISOString().replace(/\D/g, "").slice(0, 14)}-${isSelftest ? "selftest-" : ""}${process.pid}`;

export default defineConfig({
  testDir: ".",
  testMatch: isSelftest ? "selftest.spec.mjs" : "fuzz.spec.mjs",
  outputDir: `${process.env.FUZZ_OUT}/playwright`,
  fullyParallel: true,
  workers: Number(process.env.FUZZ_WORKERS ?? 4),
  timeout: 10 * 60 * 1000,
  reporter: isSelftest ? "list" : [["list"], ["html", { open: "never", outputFolder: `${process.env.FUZZ_OUT}/report` }]],
  globalTeardown: isSelftest ? undefined : "./merge-evidence.mjs",
  use: { channel: "chrome", viewport: { width: 1440, height: 900 } },
  webServer: isSelftest ? undefined : {
    command: "npm run dev",
    cwd: repo,
    url: base,
    reuseExistingServer: true,
    timeout: 120000,
    env: { FUTURES_API_BASE_URL: process.env.FUZZ_API ?? "http://localhost:18080" },
  },
});
