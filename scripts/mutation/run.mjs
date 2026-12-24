#!/usr/bin/env node
// 변경된 백엔드 테스트를 찾아 그 대상 클래스에 PIT를 실행한다. 사용법은 README.md.
import { execFileSync, spawnSync } from 'node:child_process';
import { cpSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { parseArgs } from 'node:util';
import { compare, isDetected, isIntegration, isTestName, parseMutations, parseSource, resolveTarget, score } from './resolve.mjs';

const root = execFileSync('git', ['-C', import.meta.dirname, 'rev-parse', '--show-toplevel'], { encoding: 'utf8' }).trim();
const git = (...args) => execFileSync('git', ['-C', root, ...args], { encoding: 'utf8' }).split('\n').filter(Boolean);
const die = (message) => { console.error(message); process.exit(2); };

const { values: opt, positionals } = parseArgs({
  allowPositionals: true,
  options: {
    class: { type: 'string', multiple: true, default: [] },
    base: { type: 'string', default: 'main' },
    seed: { type: 'string', default: '20260101' },
    examples: { type: 'string', default: '200' },
    baseline: { type: 'string' },
    'dry-run': { type: 'boolean', default: false },
  },
});

const read = (path) => readFileSync(join(root, path), 'utf8');
const javaFiles = git('ls-files', '--cached', '--others', '--exclude-standard', '--', 'backend/*.java')
  .filter((path) => existsSync(join(root, path))).map((path) => ({ ...parseSource(path), path })).filter((f) => f.fqcn);
const production = javaFiles.filter((f) => f.path.includes('/src/main/'));
const tests = javaFiles.filter((f) => f.path.includes('/src/test/') && isTestName(f.name) && /@(?:Test|ParameterizedTest|Property|Example)\b/.test(read(f.path)));
const byName = Map.groupBy(production, (f) => f.name);
const find = (list, name) => {
  const hits = list.filter((f) => f.name === name || f.fqcn === name);
  if (hits.length !== 1) die(`${name}: ${hits.length ? `여러 개가 맞는다. 전체 이름을 쓴다: ${hits.map((h) => h.fqcn).join(', ')}` : '찾을 수 없다'}`);
  return hits[0];
};

function changedTests() {
  const base = git('merge-base', opt.base, 'HEAD')[0];
  const paths = new Set([
    ...git('diff', '--name-only', '--diff-filter=d', base, '--', 'backend'),
    ...git('ls-files', '--others', '--exclude-standard', '--', 'backend'),
  ]);
  return tests.filter((t) => paths.has(t.path));
}

const selected = positionals.length ? positionals.map((name) => find(tests, name)) : changedTests();
if (!selected.length) die(`대상 테스트가 없다 (${opt.base} 대비 변경 없음). 테스트 클래스 이름을 인자로 줄 수 있다.`);

const explicit = opt.class.map((name) => find(production, name));
const targetOf = (test) => resolveTarget(test, read(test.path), byName);
const skipped = [];
const plan = new Map(); // module -> { classes, tests }
for (const test of selected) {
  if (isIntegration(read(test.path))) { skipped.push({ test: test.fqcn, reason: 'integration 태그 (PIT 제외)' }); continue; }
  const inferred = targetOf(test);
  const targets = explicit.length ? explicit : inferred ? [inferred] : [];
  if (!targets.length) { skipped.push({ test: test.fqcn, reason: '대상 클래스를 못 찾음. --class로 지정' }); continue; }
  const entry = plan.get(test.module) ?? { classes: new Set(), tests: new Set() };
  entry.tests.add(test.fqcn);
  targets.forEach((t) => entry.classes.add(t.fqcn));
  plan.set(test.module, entry);
}
// 같은 모듈에서 같은 클래스를 맡는 단위 테스트도 함께 돌려야 이미 잡힌 변이를 생존으로 세지 않는다.
for (const [module, entry] of plan) {
  for (const test of tests) {
    if (test.module !== module || entry.tests.has(test.fqcn) || isIntegration(read(test.path))) continue;
    if (entry.classes.has(targetOf(test)?.fqcn)) entry.tests.add(test.fqcn);
  }
}

for (const { test, reason } of skipped) console.log(`SKIP ${test}: ${reason}`);
for (const [module, e] of plan) console.log(`PLAN :${module}\n  classes ${[...e.classes].join(', ')}\n  tests   ${[...e.tests].join(', ')}`);
if (!plan.size) die('실행할 단위 테스트가 없다.');
if (opt['dry-run']) process.exit(0);

// 러너는 모듈의 build/reports/pitest를 지우고 다시 읽는다. 두 실행이 겹치면 결과가 섞인다.
const lock = join(root, '.mutation-evidence', '.lock');
mkdirSync(join(root, '.mutation-evidence'), { recursive: true });
try {
  writeFileSync(lock, String(process.pid), { flag: 'wx' });
} catch {
  const owner = Number(readFileSync(lock, 'utf8'));
  let alive = true;
  try { process.kill(owner, 0); } catch { alive = false; }
  if (alive) die(`다른 변이 테스트가 실행 중이다 (pid ${owner}). 끝난 뒤 다시 실행한다.`);
  writeFileSync(lock, String(process.pid));
}
process.on('exit', () => rmSync(lock, { force: true }));

const evidence = join(root, '.mutation-evidence', `${new Date().toISOString().replace(/[:.]/g, '-')}-${process.pid}`);
mkdirSync(evidence, { recursive: true });
const reportOf = (module) => join(root, 'backend', module, 'build/reports/pitest');
const gradleArgs = [`-Pproperty.seed=${opt.seed}`, `-Pproperty.examples=${opt.examples}`, '--continue', '--console=plain'];
for (const [module, e] of plan) {
  rmSync(reportOf(module), { recursive: true, force: true }); // 지난 실행의 결과를 새 결과로 읽지 않는다
  gradleArgs.unshift(`:${module}:mutationTest`,
    `-Pmutation.${module}.classes=${[...e.classes].flatMap((c) => [c, `${c}$*`]).join(',')}`,
    `-Pmutation.${module}.tests=${[...e.tests].join(',')}`);
}
const gradle = spawnSync('./gradlew', gradleArgs, { cwd: join(root, 'backend'), encoding: 'utf8', maxBuffer: 2 ** 28 });
const log = `${gradle.stdout ?? ''}${gradle.stderr ?? ''}${gradle.error ?? ''}`;
writeFileSync(join(evidence, 'gradle.log'), log);
if (gradle.status !== 0) {
  const broken = log.split('\n').filter((line) => line.includes('did not pass without mutation'));
  const cause = broken.length ? ['변이하기 전에 이미 실패하는 테스트가 있다:', ...broken] : log.split('\n').slice(-40);
  console.error(`${cause.join('\n')}\nFAIL gradle. 전체 로그: ${join(evidence, 'gradle.log')}`);
  process.exit(1);
}

const hashes = Object.fromEntries([...plan.values()].flatMap((e) => [...e.classes, ...e.tests])
  .map((fqcn) => javaFiles.find((f) => f.fqcn === fqcn).path).map((path) => [path, git('hash-object', path)[0]]));
const mutants = [];
for (const module of plan.keys()) {
  cpSync(reportOf(module), join(evidence, module), { recursive: true });
  mutants.push(...parseMutations(readFileSync(join(evidence, module, 'mutations.xml'), 'utf8')).map((m) => ({ module, ...m })));
}
const fileOf = (fqcn) => production.find((f) => f.fqcn === fqcn.split('$')[0])?.path;
const undetected = mutants.filter((m) => !isDetected(m)).map((m) => {
  const file = fileOf(m.class);
  return { ...m, file, source: file ? read(file).split('\n')[m.line - 1]?.trim() : undefined };
}).sort((a, b) => a.class.localeCompare(b.class) || a.line - b.line);
const classes = [...plan].flatMap(([module, e]) => [...e.classes].map((name) => ({
  module, class: name, ...score(mutants.filter((m) => m.module === module && m.class.split('$')[0] === name)),
})));

const summary = {
  createdAt: new Date().toISOString(), head: git('rev-parse', 'HEAD')[0], seed: opt.seed, examples: opt.examples,
  // 인자 없이 실행했어도 나중에 같은 범위를 재현하도록 대상을 모두 적는다.
  replay: ['npm run -s mutation --', ...selected.map((t) => t.fqcn), ...explicit.map((c) => `--class ${c.fqcn}`),
    `--seed ${opt.seed} --examples ${opt.examples}`].join(' '),
  tests: [...plan].flatMap(([module, e]) => [...e.tests].map((test) => ({ module, test }))),
  files: hashes, skipped, total: score(mutants), classes, undetected,
  timedOut: mutants.filter((m) => m.status === 'TIMED_OUT').map((m) => ({ ...m, file: fileOf(m.class) })),
};
if (opt.baseline) summary.comparison = { baseline: resolve(opt.baseline), ...compare(JSON.parse(readFileSync(resolve(opt.baseline), 'utf8')), summary) };
const summaryPath = join(evidence, 'summary.json');
writeFileSync(summaryPath, JSON.stringify(summary, null, 2));

for (const c of classes) {
  console.log(c.mutants ? `RESULT :${c.module} ${c.class} killed ${c.killed}/${c.mutants} (score ${c.score}%, strength ${c.strength ?? '-'}%) TIMED_OUT ${c.timedOut}`
    : `RESULT :${c.module} ${c.class} 변이 없음 (강도를 판단할 수 없음)`);
}
if (summary.timedOut.length) {
  console.log('\n주의: TIMED_OUT은 잡은 것으로 센다. 무한 루프가 아니라 테스트가 느린 것이면 점수가 부풀려진 것이다.');
  for (const m of summary.timedOut) console.log(`  ${m.file}:${m.line} ${m.method}: ${m.description.split(' for coin/')[0]}`);
}
let shown;
for (const m of undetected) {
  if (m.file !== shown) console.log(`\n${shown = m.file}`);
  console.log(`  ${m.line} ${m.status} ${m.method}: ${m.description.split(' for coin/')[0]} | ${(m.source ?? '').slice(0, 90)}`);
}
if (summary.comparison) {
  const { before, after, newlyDetected, newlyUndetected, notCompared } = summary.comparison;
  console.log(`\nCOMPARE ${before.killed}/${before.mutants} -> ${after.killed}/${after.mutants}, 새로 잡음 ${newlyDetected.length}, 새로 놓침 ${newlyUndetected.length}`);
  if (notCompared.length) console.log(`  한쪽 실행에만 있어 비교하지 않음: ${notCompared.join(', ')}`);
}
console.log(`EVIDENCE ${summaryPath}`);
