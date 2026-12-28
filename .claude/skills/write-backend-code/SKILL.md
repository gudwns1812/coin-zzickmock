---
name: write-backend-code
description: 백엔드 Java 코드의 줄바꿈과 문단 규칙. backend/*/src의 Java 코드를 새로 쓰거나 고치기 전에 반드시 읽는다. 서브에이전트가 코드를 쓸 때도 적용한다.
---

# 백엔드 코드 작성

## 함께 읽히는 것은 붙이고, 단계가 바뀌면 빈 줄을 둔다

원문은 `backend/docs/code-quality/clean-code-responsibility.md`의 "Method Paragraphs And Blank Lines"이다. 코드가 한 덩어리로 붙어 있으면 맞는 코드라도 다시 쓴다.

```java
// 나쁨: 검증, 계산, 상태 변경, 반환이 한 덩어리다
public Usdt increase(CoinQuantity quantity, CoinPrice price, Usdt fee) {
    requireOpen();
    market.validateQuantity(quantity);
    fee.requireNotNegative();
    Usdt before = margin();
    CoinQuantity total = this.quantity.plus(quantity);
    Usdt value = entryPrice.multiply(this.quantity).plus(price.multiply(quantity));
    this.entryPrice = CoinPrice.average(value, total);
    this.quantity = total;
    history.addOpen(fee);
    return margin().minus(before);
}

// 좋음: 문단만 훑어도 검증 -> 계산 -> 변경 -> 반환이 보인다
public Usdt increase(CoinQuantity quantity, CoinPrice price, Usdt fee) {
    requireOpen();
    market.validateQuantity(quantity);
    fee.requireNotNegative();

    Usdt before = margin();
    CoinQuantity total = this.quantity.plus(quantity);
    Usdt value = entryPrice.multiply(this.quantity).plus(price.multiply(quantity));

    this.entryPrice = CoinPrice.average(value, total);
    this.quantity = total;
    history.addOpen(fee);

    return margin().minus(before);
}
```

### 메서드

- 검증, 조회와 계산, 상태 변경, 반환 사이에 빈 줄을 둔다.
- `if`, `for` 블록의 앞뒤에 빈 줄을 둔다. 블록이 바로 앞줄의 값만 검사하면 붙인다.
- 객체를 만들고 값을 채우는 줄들은 붙이고, `return` 앞에 빈 줄을 둔다.
- 두세 줄짜리 메서드는 단계가 하나면 나누지 않는다. 줄마다 빈 줄을 넣지 않는다.
- 문단이 다섯 개를 넘으면 빈 줄을 더 넣지 말고 메서드를 나눈다.

### 필드

- 뜻이 가까운 필드끼리 붙이고 묶음 사이에 빈 줄을 둔다.
- 어노테이션이나 주석이 달린 필드는 앞뒤에 빈 줄을 둔다.

### 긴 줄

- 스트림은 한 줄에 단계 하나씩 쓴다. 단계가 둘 이하이고 짧으면 한 줄로 둔다.
- 매개변수가 한 줄에 들어가지 않으면 한 줄에 하나씩 쓴다.
- 한 줄은 120자까지 쓴다.

## 끝내기 전에

바꾼 파일을 위에서 아래로 훑어, 다섯 줄 넘게 붙은 곳마다 정말 한 단계인지 확인한다.
