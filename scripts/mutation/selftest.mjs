import assert from 'node:assert/strict';
import { test } from 'node:test';
import { compare, isIntegration, mutantKey, parseMutations, parseSource, resolveTarget, score } from './resolve.mjs';

const src = (path) => parseSource(`backend/${path}`);
const policy = src('core/src/main/java/a/position/domain/LiquidationPolicy.java');
const feed = src('core/src/main/java/a/market/service/MarketRealtimeFeed.java');
const market = src('core/src/main/java/a/market/service/Market.java');
const byName = new Map([policy, feed, market].map((c) => [c.name, [c]]));
const resolved = (path, source = '') => resolveTarget(src(path), source, byName)?.name;

test('테스트 이름에서 대상 클래스를 찾는다', () => {
  assert.equal(resolved('app/src/test/java/a/position/domain/LiquidationPolicyTest.java'), 'LiquidationPolicy');
  assert.equal(resolved('app/src/test/java/a/position/domain/LiquidationPolicyPropertyTest.java'), 'LiquidationPolicy');
  assert.equal(resolved('app/src/test/java/a/market/service/MarketRealtimeFeedCacheTest.java'), 'MarketRealtimeFeed');
});

test('다른 패키지는 import했을 때만 인정하고, 한 단어까지 줄여 추측하지 않는다', () => {
  assert.equal(resolved('app/src/test/java/b/LiquidationPolicyTest.java'), undefined);
  assert.equal(resolved('app/src/test/java/b/LiquidationPolicyTest.java', 'import a.position.domain.LiquidationPolicy;'), 'LiquidationPolicy');
  assert.equal(resolved('app/src/test/java/a/market/service/MarketClosingRulesTest.java'), undefined);
});

test('통합 테스트를 구분한다', () => {
  assert.ok(isIntegration('@MySqlIntegrationTest\nclass A {}'));
  assert.ok(isIntegration('@Tag("integration")'));
  assert.ok(!isIntegration('class RegisterMemberTest {}'));
});

test('PIT XML을 읽고 점수를 계산한다', () => {
  const m = (status, line) => `<mutation detected='x' status='${status}' numberOfTestsRun='1'><mutatedClass>a.B</mutatedClass><mutatedMethod>&lt;init&gt;</mutatedMethod><methodDescription>()V</methodDescription><lineNumber>${line}</lineNumber><mutator>x.y.MathMutator</mutator><indexes><index>${line}</index></indexes><killingTest/><description>d</description></mutation>`;
  const parsed = parseMutations(`<mutations>${m('KILLED', 1)}\n${m('TIMED_OUT', 2)}${m('SURVIVED', 3)}${m('NO_COVERAGE', 4)}</mutations>`);
  assert.equal(parsed[0].method, '<init>');
  assert.equal(parsed[0].mutator, 'MathMutator');
  assert.notEqual(mutantKey(parsed[0]), mutantKey(parsed[1]));
  assert.deepEqual(score(parsed), { mutants: 4, killed: 2, timedOut: 1, noCoverage: 1, survived: 1, score: 50, strength: 66.7 });
  assert.equal(score([]).score, null);
});

test('두 실행에 모두 있는 클래스만 비교한다', () => {
  const m = (cls, index) => ({ module: 'app', class: cls, method: 'f', descriptor: '()V', mutator: 'M', index });
  const c = (cls, killed) => ({ module: 'app', class: cls, mutants: 3, killed });
  const result = compare(
    { classes: [c('a.B', 1), c('a.Other', 0)], undetected: [m('a.B', 1), m('a.B$In', 2), m('a.Other', 1)] },
    { classes: [c('a.B', 2)], undetected: [m('a.B', 1)] },
  );
  assert.deepEqual([result.before, result.after], [{ mutants: 3, killed: 1 }, { mutants: 3, killed: 2 }]);
  assert.equal(result.newlyDetected.length, 1);
  assert.equal(result.newlyUndetected.length, 0);
  assert.deepEqual(result.notCompared, ['app|a.Other']);
});
