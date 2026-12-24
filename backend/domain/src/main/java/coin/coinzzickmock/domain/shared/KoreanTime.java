package coin.coinzzickmock.domain.shared;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** 날짜와 정산 시각은 모두 한국 시각을 기준으로 한다. */
public final class KoreanTime {
    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private KoreanTime() {
    }

    public static LocalDate dateOf(Instant instant) {
        return LocalDate.ofInstant(instant, ZONE);
    }
}
