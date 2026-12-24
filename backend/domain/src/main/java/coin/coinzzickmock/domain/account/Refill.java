package coin.coinzzickmock.domain.account;

import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.KoreanTime;
import jakarta.persistence.Entity;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.util.Assert;

/** 매주 월요일 0시에 다시 1회가 된다. 남은 횟수는 다음 주로 넘어가지 않는다. */
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Refill extends AbstractEntity {
    private static final int WEEKLY_COUNT = 1;

    private LocalDate week;
    private int remainingCount;

    static Refill startingAt(Instant now) {
        Refill refill = new Refill();
        refill.week = mondayOf(now);
        refill.remainingCount = WEEKLY_COUNT;

        return refill;
    }

    int remainingCount(Instant now) {
        return mondayOf(now).isAfter(week) ? WEEKLY_COUNT : remainingCount;
    }

    void use(Instant now) {
        int remaining = remainingCount(now);
        Assert.state(remaining > 0, "이번 주 리필을 이미 사용했습니다");

        if (mondayOf(now).isAfter(week)) {
            this.week = mondayOf(now);
        }

        this.remainingCount = remaining - 1;
    }

    private static LocalDate mondayOf(Instant now) {
        return KoreanTime.dateOf(now).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
