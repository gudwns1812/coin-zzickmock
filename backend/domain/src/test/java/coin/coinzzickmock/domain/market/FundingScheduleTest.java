package coin.coinzzickmock.domain.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FundingScheduleTest {
    @ParameterizedTest
    @CsvSource({
            "2026-01-01T00:59:59, 2026-01-01T01:00:00",
            "2026-01-01T01:00:00, 2026-01-01T09:00:00",
            "2026-01-01T08:59:59, 2026-01-01T09:00:00",
            "2026-01-01T09:00:00, 2026-01-01T17:00:00",
            "2026-01-01T17:00:00, 2026-01-02T01:00:00",
            "2026-12-31T23:00:00, 2027-01-01T01:00:00"
    })
    void 한국_시각_1시와_9시와_17시에_정산한다(String now, String next) {
        assertThat(FundingSchedule.everyEightHours().nextFundingAt(Instant.parse(now + "+09:00")))
                .isEqualTo(Instant.parse(next + "+09:00"));
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "-8, 0", "5, 1", "48, 1", "8, -1", "8, 8"})
    void 날마다_정산_시각이_달라지는_일정은_거절한다(int intervalHours, int firstHour) {
        assertThatIllegalArgumentException().isThrownBy(() -> new FundingSchedule(intervalHours, firstHour));
    }

    @Test
    void 자정에_하루_한_번_정산할_수_있다() {
        assertThat(new FundingSchedule(24, 0).nextFundingAt(Instant.parse("2026-01-01T00:00:00+09:00")))
                .isEqualTo(Instant.parse("2026-01-02T00:00:00+09:00"));
    }
}
