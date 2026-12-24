// 테스트 클래스 이름과 import로 변이 대상 production 클래스를 찾는다.
const words = (name) => name.match(/[A-Z][a-z0-9]*|[A-Z]+(?![a-z])/g) ?? [];

/** `backend/app/src/test/java/a/b/XTest.java` -> { module, name, fqcn, pkg } */
export function parseSource(path) {
  const m = path.match(/^backend\/([^/]+)\/src\/(?:main|test)\/java\/(.+)\.java$/);
  if (!m) return null;
  const fqcn = m[2].replaceAll('/', '.');
  const name = fqcn.slice(fqcn.lastIndexOf('.') + 1);
  return { module: m[1], path, fqcn, name, pkg: fqcn.slice(0, -name.length - 1) };
}

export const isTestName = (name) => /Tests?$/.test(name);

/** PIT에서 제외되는 `integration` 태그 테스트인지 본다. */
export const isIntegration = (source) =>
  /@Tag\(\s*"integration"\s*\)|@(?:MySql)?IntegrationTest\b/.test(source);

/**
 * 이름에서 Test를 떼고, 맞는 클래스가 나올 때까지 뒤 단어를 하나씩 줄인다.
 * (LiquidationPolicyPropertyTest -> LiquidationPolicy). 같은 패키지이거나 import한 클래스만 인정한다.
 * 줄인 이름이 한 단어면 우연히 맞을 수 있어 버린다.
 */
export function resolveTarget(test, source, productionByName) {
  const parts = words(test.name.replace(/Tests?$/, ''));
  for (let n = parts.length; n > 0; n--) {
    if (n === 1 && parts.length > 1) break;
    const hit = (productionByName.get(parts.slice(0, n).join('')) ?? [])
      .find((c) => c.pkg === test.pkg || source.includes(`import ${c.fqcn};`));
    if (hit) return hit;
  }
  return null;
}

const DETECTED = new Set(['KILLED', 'TIMED_OUT', 'MEMORY_ERROR']);
const unescape = (s) => s.replaceAll('&lt;', '<').replaceAll('&gt;', '>').replaceAll('&quot;', '"')
  .replaceAll('&apos;', "'").replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(d)).replaceAll('&amp;', '&');

export function parseMutations(xml) {
  return [...xml.matchAll(/<mutation [^>]*?status='(\w+)'[^>]*>([\s\S]*?)<\/mutation>/g)].map(([, status, body]) => {
    const get = (tag) => unescape(body.match(new RegExp(`<${tag}>([\\s\\S]*?)</${tag}>`))?.[1] ?? '');
    return {
      status, class: get('mutatedClass'), method: get('mutatedMethod'), descriptor: get('methodDescription'),
      line: Number(get('lineNumber')), mutator: get('mutator').split('.').pop(), index: get('index'),
      description: get('description'),
    };
  });
}

export const isDetected = (m) => DETECTED.has(m.status);
export const mutantKey = (m) => [m.class, m.method, m.descriptor, m.mutator, m.index].join('|');

/** killed에는 timedOut도 들어 있다. strength = 테스트가 실행한 변이 중 잡은 비율, score = 전체 변이 중 잡은 비율 */
export function score(mutants) {
  const killed = mutants.filter(isDetected).length;
  const noCoverage = mutants.filter((m) => m.status === 'NO_COVERAGE').length;
  const timedOut = mutants.filter((m) => m.status === 'TIMED_OUT').length;
  const pct = (n, d) => (d ? Math.round((n / d) * 1000) / 10 : null);
  return {
    mutants: mutants.length, killed, timedOut, noCoverage, survived: mutants.length - killed - noCoverage,
    score: pct(killed, mutants.length), strength: pct(killed, mutants.length - noCoverage),
  };
}

/** 두 실행에 모두 있는 클래스만 비교한다. 범위가 다르면 빠진 클래스가 "새로 잡음"으로 보인다. */
export function compare(before, after) {
  const id = (c) => `${c.module}|${c.class.split('$')[0]}`;
  const ids = (summary) => new Set(summary.classes.map(id));
  const [a, b] = [ids(before), ids(after)];
  const shared = a.intersection(b);
  const total = (summary) => summary.classes.filter((c) => shared.has(id(c)))
    .reduce((sum, c) => ({ mutants: sum.mutants + c.mutants, killed: sum.killed + c.killed }), { mutants: 0, killed: 0 });
  const missed = (summary) => new Set(summary.undetected.filter((m) => shared.has(id(m))).map((m) => `${m.module}|${mutantKey(m)}`));
  const [old, now] = [missed(before), missed(after)];
  return {
    before: total(before), after: total(after), newlyDetected: [...old.difference(now)],
    newlyUndetected: [...now.difference(old)], notCompared: [...a.symmetricDifference(b)],
  };
}
