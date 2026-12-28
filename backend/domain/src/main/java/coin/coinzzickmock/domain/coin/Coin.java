package coin.coinzzickmock.domain.coin;

import coin.coinzzickmock.domain.shared.AbstractEntity;
import jakarta.persistence.Entity;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.NaturalId;
import org.springframework.util.Assert;

/** 코인 그 자체. 거래하는 곳은 Market이다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Coin extends AbstractEntity {
    private static final Pattern SYMBOL_FORMAT = Pattern.compile("[A-Z0-9]+");

    @NaturalId
    private String symbol;

    private String name;
    private String englishName;
    private String description;
    private String logoUrl;

    public static Coin register(String symbol, CoinInfo info) {
        Assert.isTrue(SYMBOL_FORMAT.matcher(symbol).matches(), "코인 심볼은 영어 대문자와 숫자만 쓸 수 있습니다");

        Coin coin = new Coin();
        coin.symbol = symbol;
        coin.updateInfo(info);

        return coin;
    }

    public void updateInfo(CoinInfo info) {
        this.name = info.name();
        this.englishName = info.englishName();
        this.description = info.description();
        this.logoUrl = info.logoUrl();
    }
}
