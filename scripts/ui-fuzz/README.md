# UI 퍼징

실제 Chrome에서 화면을 무작위로 조작하며 항상 참이어야 하는 속성을 검사한다. Playwright가 브라우저를 구동하고, fast-check가 조작열을 만들고 실패를 짧은 재현 절차로 축소한다.

```bash
npm run fuzz:stack -- up      # 격리된 backend(18080), MySQL, Redis. 개발용 volume과 분리됨
npm run fuzz:ui               # frontend(3000)가 꺼져 있으면 자동으로 띄운다
npm run fuzz:selftest         # 심어둔 버그를 불변식이 잡는지 검사 (스택 불필요)
npm run fuzz:stack -- down    # 퍼징용 컨테이너와 데이터 삭제
```

3000 포트에 이미 떠 있는 frontend는 그대로 재사용한다. 그 서버의 `FUTURES_API_BASE_URL`이 18080이어야 한다.

`fuzz:ui`를 동시에 여러 개 실행할 때는 `FUTURES_API_BASE_URL=http://localhost:18080 npm run dev`를 먼저 따로 띄운다. 자동으로 띄운 frontend는 그 실행이 끝날 때 함께 내려간다.

| 변수 | 기본값 | 의미 |
|---|---|---|
| `FUZZ_ROUTE` | `/markets/BTCUSDT` | 시작 화면. 쉼표로 여러 개면 shard마다 나눠 맡는다 |
| `FUZZ_FOCUS` | 없음 | 라벨이나 주변 문구에 맞는 요소를 80% 확률로 고르는 정규식 |
| `FUZZ_IGNORE` | 없음 | 이미 아는 위반 id. 그 뒤를 계속 탐색할 때 쓴다 |
| `FUZZ_REPLAY` | 없음 | `failure-actions.json` 경로. 축소된 조작열만 그대로 한 번 실행한다. `summary.json`에 명령이 적혀 있다 |
| `FUZZ_SEED` | 무작위 | 조작열 생성 seed |
| `FUZZ_SHARDS` / `FUZZ_WORKERS` | 4 / 4 | 병렬 shard와 브라우저 수 |
| `FUZZ_TIME_MS` / `FUZZ_SHRINK_MS` | 60000 / 40000 | shard별 탐색, 축소 시간 |
| `FUZZ_ACTIONS` / `FUZZ_RUNS` | 35 / 20 | 세션당 최대 조작 수, shard당 최대 세션 수 |
| `FUZZ_ANON` | 없음 | `1`이면 로그인하지 않는다 |

## 증거: `.fuzz-evidence/<시각>-<pid>/`

- `summary.json`: 위반, 최소 재현 단계, 커버리지. 가장 먼저 읽는다.
- `flow.mmd`: 화면 이동 Mermaid 다이어그램
- `shard-N/failure*`: 축소된 실패의 스크린샷, trace, 단계/네트워크/콘솔 로그
- `shard-N/sample*`: 위반이 없던 세션의 같은 증거
- `report/`: Playwright HTML 리포트. trace는 `npx playwright show-trace <trace.zip>`으로 본다.

## 확장

기능을 추가해도 스크립트를 새로 만들지 않는다. `invariants.mjs`에 속성을 추가하고, `selftest.spec.mjs`의 `cases`에 그 속성을 위반하는 응답을 한 줄 추가한다.

## 제약

- 로컬 주소만 대상으로 한다. 외부로 나가는 쓰기 요청과 페이지 이동은 차단한다.
- 시세가 실시간이라 재생해도 가격까지 같지는 않다. 재생이 어긋나면 trace를 본다.
- 관리자 화면과 이미지 업로드(S3)는 퍼징 계정으로 도달할 수 없다.
