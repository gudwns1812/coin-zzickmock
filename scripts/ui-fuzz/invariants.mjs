// 무작위 조작 중 항상 참이어야 하는 속성. 새 기능은 스크립트를 새로 만들지 말고 여기에 속성만 추가한다.
// check는 위반이면 설명 문자열을, 정상이면 null을 반환한다. spec에는 근거 문서를 적는다.
const SIM = "docs/product-specs/coin-futures-simulation-rules.md";
const FEE_RATE = { MAKER: 0.00015, TAKER: 0.0005 };

const near = (actual, expected) => Math.abs(actual - expected) <= 1e-4 + Math.abs(expected) * 1e-6;
const firstOf = (list, check) => {
  for (const item of Array.isArray(list) ? list : []) {
    const problem = check(item);
    if (problem) return problem;
  }
  return null;
};
const positionKey = (row) => [row.symbol, row.positionSide, row.marginMode].join("/");

/** 매 step 뒤 화면 상태를 검사한다. ctx: { path, badText, textLength, errorOverlay, xss } */
export const pageInvariants = [
  { id: "ui-no-broken-value", severity: "high", spec: "화면에 NaN/undefined/Infinity/[object Object]를 노출하지 않는다",
    check: (page) => page.badText.length ? `깨진 값 노출: ${page.badText.join(" | ")}` : null },
  { id: "ui-not-blank", severity: "critical", spec: "조작 후 화면이 비지 않는다",
    check: (page) => page.textLength < 10 ? "화면이 비어 있음" : null },
  { id: "ui-no-error-overlay", severity: "critical", spec: "Next.js 오류 화면이 뜨지 않는다",
    check: (page) => page.errorOverlay ? `오류 화면: ${page.errorOverlay}` : null },
  { id: "ui-no-xss", severity: "critical", spec: "입력한 HTML이 스크립트로 실행되지 않는다",
    check: (page) => page.xss ? "입력한 payload가 실행됨" : null },
];

/** API 응답마다 검사한다. ctx: { method, path, status, request, data } */
export const apiInvariants = [
  { id: "api-no-5xx", severity: "critical", spec: "사용자 입력이 서버 오류를 만들지 않는다", match: /./, anyStatus: true,
    check: ({ status, method, path }) => status >= 500 ? `${method} ${path} -> ${status}` : null },
  { id: "account-non-negative", severity: "critical", spec: `${SIM} 계정 non-negative invariant`, match: /^GET .*\/account\/me$/,
    check: ({ data }) => data.walletBalance < 0 || data.available < 0 ? `walletBalance=${data.walletBalance}, available=${data.available}` : null },
  { id: "account-equity", severity: "high", spec: "usdtBalance = walletBalance + totalUnrealizedPnl (AccountSummaryResult)", match: /^GET .*\/account\/me$/,
    check: ({ data }) => near(data.usdtBalance, data.walletBalance + data.totalUnrealizedPnl) ? null
      : `usdtBalance=${data.usdtBalance}, 기대=${data.walletBalance + data.totalUnrealizedPnl}` },
  { id: "position-range", severity: "critical", spec: `${SIM} 레버리지 1~50x, 열린 수량 > 0`, match: /^GET .*\/positions\/me$/,
    check: ({ data }) => firstOf(data, (p) => p.quantity > 0 && p.leverage >= 1 && p.leverage <= 50 ? null
      : `${positionKey(p)} quantity=${p.quantity}, leverage=${p.leverage}`) },
  { id: "position-unrealized-pnl", severity: "high", spec: `${SIM} 미실현 손익`, match: /^GET .*\/positions\/me$/,
    check: ({ data }) => firstOf(data, (p) => {
      const expected = (p.markPrice - p.entryPrice) * p.quantity * (p.positionSide === "LONG" ? 1 : -1);
      return near(p.unrealizedPnl, expected) ? null : `${positionKey(p)} unrealizedPnl=${p.unrealizedPnl}, 기대=${expected}`;
    }) },
  { id: "position-closeable", severity: "high", spec: `${SIM} closeableQuantity = max(0, quantity - pendingCloseQuantity), pending 합계는 보유 수량 이하`, match: /^GET .*\/positions\/me$/,
    check: ({ data }) => firstOf(data, (p) => {
      if (p.pendingCloseQuantity > p.quantity + 1e-9) return `${positionKey(p)} pendingClose=${p.pendingCloseQuantity} > quantity=${p.quantity}`;
      return near(p.closeableQuantity, Math.max(0, p.quantity - p.pendingCloseQuantity)) ? null : `${positionKey(p)} closeable=${p.closeableQuantity}`;
    }) },
  { id: "position-single-margin-mode", severity: "high", spec: `${SIM} 같은 심볼/방향의 마진 모드는 하나`, match: /^GET .*\/positions\/me$/,
    check: ({ data }) => {
      const keys = data.map((p) => `${p.symbol}/${p.positionSide}`);
      const duplicate = keys.find((key, index) => keys.indexOf(key) !== index);
      return duplicate ? `${duplicate} 포지션이 둘 이상` : null;
    } },
  { id: "tpsl-single-active", severity: "high", spec: `${SIM} 같은 포지션 scope의 활성 TP/SL은 종류별 하나`, match: /^GET .*\/orders\/open/,
    check: ({ data }) => {
      const keys = data.filter((o) => o.triggerType).map((o) => `${positionKey(o)}/${o.triggerType}`);
      const duplicate = keys.find((key, index) => keys.indexOf(key) !== index);
      return duplicate ? `${duplicate} 주문이 둘 이상` : null;
    } },
  { id: "order-rejects-invalid", severity: "critical", spec: `${SIM} 양수 수량/가격, 레버리지 1~50x만 접수`, match: /^POST .*\/orders$/,
    check: ({ request }) => {
      if (!request) return null;
      const invalid = !(request.quantity > 0) || !(request.leverage >= 1 && request.leverage <= 50)
        || (request.orderType === "LIMIT" && !(request.limitPrice > 0));
      return invalid ? `잘못된 주문이 접수됨: ${JSON.stringify(request)}` : null;
    } },
  { id: "order-fee", severity: "high", spec: `${SIM} fee = executedNotional * feeRate`, match: /^POST .*\/orders$/,
    check: ({ request, data }) => {
      if (!(request?.quantity > 0) || !(data.feeType in FEE_RATE)) return null;
      const expected = data.executionPrice * request.quantity * FEE_RATE[data.feeType];
      return near(data.estimatedFee, expected) ? null : `${data.feeType} fee=${data.estimatedFee}, 기대=${expected}`;
    } },
];
