// 퍼저의 탐지력 검사: 버그를 심은 페이지에서 해당 불변식이 실제로 걸리는지 확인한다.
import { expect, test } from "@playwright/test";
import { createCoverage, runSession } from "./fuzz.mjs";

const base = "http://localhost:3999";
const press = { kind: "element", choice: 0, inFocus: false, number: "-1", text: "<img src=x onerror=\"window.__fuzzXss=1\">", ratio: 0, nearPrice: null, clicks: 1 };
const callApi = (method, path, body) => `fetch("/api/futures${path}",{method:"${method}"${body ? `,body:'${JSON.stringify(body)}'` : ""}})`;
const account = { walletBalance: 100, available: 100, totalUnrealizedPnl: 0, usdtBalance: 100 };
const position = { symbol: "BTCUSDT", positionSide: "SHORT", marginMode: "CROSS", leverage: 10, quantity: 1, entryPrice: 100, markPrice: 90, unrealizedPnl: 10, pendingCloseQuantity: 0, closeableQuantity: 1 };
const order = { orderType: "MARKET", leverage: 10, quantity: 1 };
const filled = { feeType: "TAKER", executionPrice: 1000, estimatedFee: 0.5 };

const cases = [
  ["정상 화면과 응답", null, callApi("GET", "/positions/me"), [position]],
  ["정상 주문", null, callApi("POST", "/orders", order), filled],
  ["NaN 노출", "ui-no-broken-value", "document.body.append(' PnL: NaN USDT')"],
  ["빈 화면", "ui-not-blank", "document.body.innerHTML=''"],
  ["JS 예외", "js-no-uncaught", "setTimeout(()=>{throw new Error('boom')})"],
  ["console.error", "console-no-error", "console.error('bad')"],
  ["서버 오류", "api-no-5xx", callApi("GET", "/boom"), {}, 500],
  ["음수 잔고", "account-non-negative", callApi("GET", "/account/me"), { ...account, available: -1 }],
  ["평가액 불일치", "account-equity", callApi("GET", "/account/me"), { ...account, usdtBalance: 101 }],
  ["레버리지 초과", "position-range", callApi("GET", "/positions/me"), [{ ...position, leverage: 51 }]],
  ["손익 부호 오류", "position-unrealized-pnl", callApi("GET", "/positions/me"), [{ ...position, unrealizedPnl: -10 }]],
  ["종료 예약 초과", "position-closeable", callApi("GET", "/positions/me"), [{ ...position, pendingCloseQuantity: 2, closeableQuantity: 0 }]],
  ["마진 모드 혼재", "position-single-margin-mode", callApi("GET", "/positions/me"), [position, { ...position, marginMode: "ISOLATED" }]],
  ["TP 중복", "tpsl-single-active", callApi("GET", "/orders/open"), [{ ...position, triggerType: "TAKE_PROFIT" }, { ...position, triggerType: "TAKE_PROFIT" }]],
  ["음수 수량 접수", "order-rejects-invalid", callApi("POST", "/orders", { ...order, quantity: -1 }), filled],
  ["수수료 오류", "order-fee", callApi("POST", "/orders", order), { ...filled, estimatedFee: 0.15 }],
];

for (const [name, expected, script, data = {}, status = 200] of cases) {
  test(`${name} -> ${expected ?? "위반 없음"}`, async ({ context }) => {
    await context.route(`${base}/**`, (route) => route.request().url().includes("/api/")
      ? route.fulfill({ status, json: { success: status < 300, data } })
      : route.fulfill({ contentType: "text/html; charset=utf-8", body: `<p>fixture page text</p><button onclick="${script.replace(/"/g, "&quot;")}">go</button>` }));
    const { violations } = await runSession(context, { actions: [press], route: "/", base, coverage: createCoverage() });
    expect(violations.map((v) => v.id)).toEqual(expected ? [expected] : []);
  });
}

test("입력한 HTML 실행 -> ui-no-xss", async ({ context }) => {
  await context.route(`${base}/**`, (route) => route.fulfill({ contentType: "text/html", body: "<p>fixture page text</p><textarea oninput=\"o.innerHTML=this.value\"></textarea><div id=o></div>" }));
  const { violations } = await runSession(context, { actions: [press], route: "/", base, coverage: createCoverage() });
  expect(violations.map((v) => v.id)).toContain("ui-no-xss");
});

test("첫 화면에서 뒤로가기 -> 위반 없음", async ({ context }) => {
  await context.route(`${base}/**`, (route) => route.fulfill({ contentType: "text/html", body: "<p>fixture page text</p>" }));
  const { violations } = await runSession(context, { actions: [{ kind: "back" }], route: "/", base, coverage: createCoverage() });
  expect(violations).toEqual([]);
});
