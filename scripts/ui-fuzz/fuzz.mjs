// 무작위 조작 한 세션을 실행하고 불변식 위반을 모은다. fuzz.spec.mjs와 selftest.spec.mjs가 함께 쓴다.
import * as fc from "fast-check";
import { apiInvariants, pageInvariants } from "./invariants.mjs";

export const isLocal = (url) => ["localhost", "127.0.0.1", "[::1]"].includes(new URL(url).hostname);
const AVOID = /로그아웃|탈퇴|logout|withdraw/i;
const VIEWPORTS = [[1440, 900], [1920, 1080], [1280, 720], [1024, 768]];

const numberText = fc.oneof(
  { weight: 6, arbitrary: fc.constantFrom("0.001", "0.01", "0.1", "1", "5", "10") },
  { weight: 3, arbitrary: fc.constantFrom("0", "-1", "", "1e309", "1e-12", "999999999999999", "0.123456789012345", "00012", "1,000", "51") },
  { weight: 1, arbitrary: fc.double({ noNaN: true }).map(String) },
);
const freeText = fc.oneof(
  fc.string({ unit: "grapheme", maxLength: 40 }),
  fc.constantFrom("", "   ", "한글 입력", "a".repeat(3000), "<img src=x onerror=\"window.__fuzzXss=1\">", "' OR 1=1 --", "\u202Eabc"),
);
// 요소는 실행 시점의 화면에서 고른다. choice를 후보 수로 나눈 나머지가 대상이다.
const onElement = fc.record({
  kind: fc.constant("element"), choice: fc.nat(9999), inFocus: fc.integer({ min: 0, max: 9 }).map((n) => n < 8),
  number: numberText, text: freeText, ratio: fc.double({ min: 0, max: 0.999, noNaN: true }),
  nearPrice: fc.option(fc.double({ min: 0.95, max: 1.05, noNaN: true })), clicks: fc.constantFrom(1, 1, 1, 1, 1, 1, 1, 3),
});
export const actionArbitrary = fc.oneof(
  { weight: 90, arbitrary: onElement },
  { weight: 4, arbitrary: fc.record({ kind: fc.constant("key"), key: fc.constantFrom("Enter", "Escape", "Tab", "ArrowUp", "ArrowDown") }) },
  { weight: 2, arbitrary: fc.record({ kind: fc.constant("scroll"), y: fc.integer({ min: -800, max: 1200 }) }) },
  { weight: 1, arbitrary: fc.record({ kind: fc.constant("viewport"), size: fc.constantFrom(...VIEWPORTS) }) },
  { weight: 1, arbitrary: fc.record({ kind: fc.constantFrom("back", "reload", "offline") }) },
);

function collectElements() {
  window.__fuzzElements = [];
  // 화면 전체를 덮는 layer(모달)가 있으면 그 안의 요소만 조작할 수 있다.
  let layer = document.elementFromPoint(innerWidth / 2, innerHeight / 2);
  while (layer && !(getComputedStyle(layer).position === "fixed" && layer.offsetWidth >= innerWidth * 0.9 && layer.offsetHeight >= innerHeight * 0.9)) layer = layer.parentElement;
  return [...document.querySelectorAll("a[href],button,input,select,textarea,summary,[role=button],[role=tab],[role=switch],[role=menuitem],[contenteditable=true]")]
    .filter((node) => (!layer || layer.contains(node)) && !node.closest("nextjs-portal") && !node.disabled && node.checkVisibility({ visibilityProperty: true }) && node.getBoundingClientRect().width > 1)
    .map((node) => {
      window.__fuzzElements.push(node);
      const tag = node.tagName.toLowerCase();
      const isField = ["input", "select", "textarea"].includes(tag);
      const label = node.getAttribute("aria-label") || (isField ? node.placeholder || node.name || node.closest("label")?.innerText || node.parentElement?.innerText : node.innerText) || node.title || "";
      const scope = node.closest("[role=dialog],form,section,aside")?.innerText ?? "";
      const squash = (text) => text.replace(/\s+/g, " ").trim();
      return {
        tag, type: node.isContentEditable ? "editable" : node.getAttribute("type") ?? "", label: squash(label).slice(0, 50), scope: squash(scope).slice(0, 120),
        value: String(node.value ?? ""), href: node.getAttribute("href") ?? "", min: Number(node.min || 0), max: Number(node.max || 100), options: node.options?.length ?? 0,
      };
    });
}
function inspectPage() {
  const text = document.body?.innerText ?? "";
  const overlay = document.querySelector("nextjs-portal")?.shadowRoot?.querySelector("[data-nextjs-dialog]");
  return {
    path: location.pathname, xss: Boolean(window.__fuzzXss), textLength: text.trim().length,
    badText: text.split("\n").filter((line) => /(^|[^\w])(NaN|undefined|-?Infinity)([^\w]|$)|\[object Object\]/.test(line)).slice(0, 3).map((line) => line.slice(0, 120)),
    errorOverlay: overlay ? overlay.innerText.replace(/\s+/g, " ").slice(0, 300) : null,
  };
}
const signatureOf = (e) => `${e.tag}[${e.type}]${e.label.replace(/fuzz_\w+/g, "<account>").replace(/[\d.,]+/g, "#")}`;

/** 세션을 넘어 누적되는 커버리지. */
export const createCoverage = () => ({ exercised: {}, seen: new Set(), api: {}, transitions: {} });

export async function runSession(context, { actions, route, base, focus, ignore = [], coverage, settleMs = 200, screenshot }) {
  const page = await context.newPage();
  const violations = [], steps = [], performed = [], network = [], consoleRows = [], pendingReads = new Set();
  let step = 0, isOffline = false;

  const violate = ({ id, severity, spec }, message) => {
    if (ignore.includes(id) || violations.some((v) => v.id === id)) return;
    violations.push({ id, severity, spec, message: message.slice(0, 600), step });
  };
  const runInvariant = (invariant, input) => {
    try {
      const problem = invariant.check(input);
      if (problem) violate(invariant, problem);
    } catch (error) {
      violate({ id: `${invariant.id}:shape`, severity: "medium", spec: invariant.spec }, `형태가 예상과 다름: ${error.message}`);
    }
  };

  // 운영 서버, OAuth, S3로 나가는 쓰기 요청과 페이지 이동을 막는다.
  await context.route((url) => !isLocal(url.href), (handler) => {
    const request = handler.request();
    const isSafe = request.method() === "GET" && !request.isNavigationRequest() && !/coin-zzickmock/.test(request.url());
    if (!isSafe) network.push({ step, method: request.method(), path: request.url().slice(0, 200), blocked: true });
    return isSafe ? handler.continue() : handler.abort();
  });
  context.on("page", (popup) => { if (popup !== page) popup.close().catch(() => {}); });
  page.on("dialog", (dialog) => (step % 2 ? dialog.dismiss() : dialog.accept()).catch(() => {}));
  page.on("pageerror", (error) => {
    consoleRows.push({ step, level: "exception", message: String(error.stack ?? error).slice(0, 1200) });
    if (!isOffline) violate({ id: "js-no-uncaught", severity: "high", spec: "처리되지 않은 JS 예외가 없다" }, String(error));
  });
  page.on("console", (message) => {
    if (!["error", "warning"].includes(message.type())) return;
    consoleRows.push({ step, level: message.type(), message: message.text().slice(0, 1200) });
    // 4xx/연결 실패를 브라우저가 스스로 남긴 로그는 network 증거로 충분하다.
    if (message.type() === "error" && !isOffline && !message.text().startsWith("Failed to load resource")) {
      violate({ id: "console-no-error", severity: "low", spec: "console.error가 없다" }, message.text());
    }
  });
  page.on("response", (response) => {
    const request = response.request();
    const { pathname, search } = new URL(response.url());
    if (!pathname.startsWith("/api/futures/") || request.method() === "OPTIONS" || (response.headers()["content-type"] ?? "").includes("event-stream")) return;
    const atStep = step;
    const read = (async () => {
      const text = await response.text().catch(() => "");
      const parse = (value) => { try { return JSON.parse(value); } catch { return null; } };
      const json = parse(text), sent = parse(request.postData());
      const status = response.status(), key = `${request.method()} ${pathname}`;
      const isAuth = pathname.includes("/auth/");
      network.push({ step: atStep, method: request.method(), path: pathname + search, status, request: isAuth ? "[redacted]" : sent, response: isAuth ? "[redacted]" : text.slice(0, 1500) });
      const statuses = coverage.api[key.replace(/\/(\d+|[0-9a-f-]{16,})(?=\/|$)/gi, "/{id}")] ??= {};
      statuses[status] = (statuses[status] ?? 0) + 1;
      for (const invariant of apiInvariants) {
        if (invariant.match.test(key) && (invariant.anyStatus || (status < 300 && json?.success))) {
          runInvariant(invariant, { method: request.method(), path: pathname, status, request: sent, data: json?.data });
        }
      }
    })().finally(() => pendingReads.delete(read));
    pendingReads.add(read);
  });

  const open = async () => {
    await page.goto(new URL(route, base).href, { waitUntil: "domcontentloaded" });
    await page.waitForFunction(() => document.body.innerText.trim().length > 10, null, { timeout: 30000 });
    // 로그인 확인과 데이터 로딩이 끝나 조작 요소 수가 멈출 때까지 기다린다(최대 8초).
    let previous = -1, stable = 0;
    for (let i = 0; i < 20 && stable < 3; i++) {
      await page.waitForTimeout(400);
      const count = (await page.evaluate(collectElements)).length;
      stable = count === previous ? stable + 1 : 0;
      previous = count;
    }
  };
  const perform = async (action) => {
    if (action.kind === "key") { await page.keyboard.press(action.key); return action.key; }
    if (action.kind === "scroll") { await page.mouse.wheel(0, action.y); return `${action.y}px`; }
    if (action.kind === "viewport") { await page.setViewportSize({ width: action.size[0], height: action.size[1] }); return action.size.join("x"); }
    if (action.kind === "back") { 
      await page.goBack({ waitUntil: "domcontentloaded" });
      // 첫 화면에서 뒤로 가면 앱 밖의 빈 탭이므로 다시 들어온다.
      if (page.url() === "about:blank") await open();
      return "";
    }
    if (action.kind === "reload") { await page.reload({ waitUntil: "domcontentloaded" }); return ""; }
    if (action.kind === "offline") {
      isOffline = true;
      await context.setOffline(true); await page.waitForTimeout(1000);
      await context.setOffline(false); await page.waitForTimeout(1000);
      isOffline = false;
      return "1s";
    }
    const collect = async () => (await page.evaluate(collectElements)).map((e, index) => ({ ...e, index }));
    let all = await collect();
    for (let i = 0; action.target && i < 20 && !all.some((e) => signatureOf(e) === action.target.signature); i++) {
      await page.waitForTimeout(400);
      all = await collect();
    }
    all.forEach((e) => coverage.seen.add(signatureOf(e)));
    const usable = all.filter((e) => !AVOID.test(e.label) && !/^(https?:|mailto:)/.test(e.href) && e.type !== "file");
    const focused = focus ? usable.filter((e) => focus.test(e.label) || focus.test(e.scope)) : [];
    // 재생할 때는 탐색 당시 실제로 고른 요소를 그대로 쓴다.
    const candidates = action.target ? usable.filter((e) => signatureOf(e) === action.target.signature) : action.inFocus && focused.length ? focused : usable;
    if (!candidates.length) return "대상 없음";
    // 호가 버튼처럼 반복되는 요소가 선택을 독점하지 않도록 종류를 먼저 고르고 그 안에서 하나를 고른다.
    const signatures = [...new Set(candidates.map(signatureOf))];
    const signature = signatures[action.choice % signatures.length];
    const siblings = candidates.filter((e) => signatureOf(e) === signature);
    const nth = action.target ? Math.min(action.target.nth, siblings.length - 1) : Math.floor(action.choice / signatures.length) % siblings.length;
    const element = siblings[nth];
    performed.at(-1).target = { signature, nth };
    const handle = (await page.evaluateHandle((i) => window.__fuzzElements[i], element.index)).asElement();
    if (!handle) return `${signature} 사라짐`;
    const options = { timeout: 800 };
    let detail = "";
    if (element.tag === "select") await handle.selectOption({ index: Math.floor(action.ratio * element.options) }, options);
    else if (element.type === "range") await handle.fill(detail = String(Math.round(element.min + action.ratio * (element.max - element.min))), options);
    else if (element.tag === "textarea" || element.type === "editable" || (element.tag === "input" && !["checkbox", "radio", "button", "submit"].includes(element.type))) {
      const isNumeric = element.type === "number" || /^[\d.,]+$/.test(element.value) || /price|amount|quantity|가격|수량/i.test(element.label);
      const current = Number(element.value.replace(/,/g, ""));
      detail = !isNumeric ? action.text : current > 100 && action.nearPrice ? (current * action.nearPrice).toFixed(1) : action.number;
      // fill은 number input의 비정상 문자열을 거부하므로 그때는 실제 키 입력으로 넣는다.
      await handle.fill(detail, options).catch(async () => { await handle.selectText(options); await page.keyboard.type(detail); });
    } else await handle.click({ ...options, clickCount: action.clicks });
    coverage.exercised[signature] = (coverage.exercised[signature] ?? 0) + 1;
    return `${signature} ${detail.slice(0, 60)}`.trim();
  };

  await open();
  let path = new URL(page.url()).pathname;
  for (const action of actions) {
    step++;
    performed.push({ ...action });
    const row = { step, kind: action.kind, from: path };
    // 가려진 요소나 이동 중 context 소멸은 제품 결함이 아니므로 기록만 한다.
    try { row.did = await perform(action); } catch (error) { row.skipped = error.message.split("\n")[0].slice(0, 160); }
    await page.waitForTimeout(settleMs);
    let state = await page.evaluate(inspectPage).catch(() => null);
    if (!state || state.textLength < 10) { await page.waitForTimeout(3000); state = await page.evaluate(inspectPage).catch(() => state); }
    if (state) {
      for (const invariant of pageInvariants) runInvariant(invariant, state);
      row.to = state.path;
      if (state.path !== path) { const edge = `${path} --> ${state.path}`; coverage.transitions[edge] = (coverage.transitions[edge] ?? 0) + 1; }
      path = state.path;
    }
    steps.push(row);
    if (violations.some((v) => v.severity !== "low")) break;
    // --focus가 있으면 대상 화면을 벗어났을 때 되돌아온다.
    if (focus && path !== new URL(route, base).pathname) { await open(); path = new URL(page.url()).pathname; }
  }
  await Promise.all(pendingReads);
  if (screenshot) await page.screenshot({ path: screenshot }).catch(() => {});
  return { violations, steps, actions: performed, network, console: consoleRows };
}
