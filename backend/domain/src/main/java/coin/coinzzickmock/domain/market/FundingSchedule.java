package coin.coinzzickmock.domain.market;

import jakarta.persistence.Embeddable;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.springframework.util.Assert;

/** 한국 시각 firstHour시부터 intervalHours시간마다 정산한다. 정산 시각은 매일 같다. */
@Embeddable
public record FundingSchedule(int intervalHours, int firstHour) {
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    public FundingSchedule {
        Assert.isTrue(intervalHours > 0 && 24 % intervalHours == 0, "정산 간격은 하루를 나누어떨어지게 해야 합니다");
        Assert.isTrue(firstHour >= 0 && firstHour < intervalHours, "첫 정산 시각은 0시부터 정산 간격 안에 있어야 합니다");
    }

    /** 01시, 09시, 17시 */
    public static FundingSchedule everyEightHours() {
        return new FundingSchedule(8, 1);
    }

    /** now보다 뒤인 가장 가까운 정산 시각. now가 정산 시각이면 그다음 시각이다. */
    public Instant nextFundingAt(Instant now) {
        ZonedDateTime next = now.atZone(KOREA).toLocalDate().atTime(firstHour, 0).atZone(KOREA);
        while (!next.toInstant().isAfter(now)) {
            next = next.plusHours(intervalHours);
        }
        return next.toInstant();
    }
}
