package coin.coinzzickmock.domain.market;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;

class FundingSchedulePropertyTest {
    /** 2000년부터 2100년까지 어느 순간에도 다음 정산은 8시간 안의 미래이고 한국 시각 01, 09, 17시 정각이다. */
    @Property
    void 다음_정산은_항상_8시간_안의_정해진_시각이다(
            @ForAll @LongRange(min = 946_684_800L, max = 4_102_444_800L) long epochSecond) {
        Instant now = Instant.ofEpochSecond(epochSecond);

        Instant next = FundingSchedule.everyEightHours().nextFundingAt(now);

        assertThat(next).isAfter(now).isBeforeOrEqualTo(now.plus(Duration.ofHours(8)));
        assertThat(next.atZone(ZoneId.of("Asia/Seoul")).getHour()).isIn(1, 9, 17);
        assertThat(next.getEpochSecond() % 3600).isZero();
    }
}
