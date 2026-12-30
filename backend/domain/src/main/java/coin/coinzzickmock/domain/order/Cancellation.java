package coin.coinzzickmock.domain.order;

import jakarta.persistence.Embeddable;
import java.time.Instant;
import java.util.Objects;

@Embeddable
public record Cancellation(CancelReason reason, Instant cancelledAt) {
    public Cancellation {
        Objects.requireNonNull(reason);
        Objects.requireNonNull(cancelledAt);
    }
}
