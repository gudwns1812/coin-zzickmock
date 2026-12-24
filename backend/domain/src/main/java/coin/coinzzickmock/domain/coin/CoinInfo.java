package coin.coinzzickmock.domain.coin;

import org.springframework.util.Assert;

/** 관리자가 등록하고 고칠 수 있는 코인 정보. 심볼은 바꿀 수 없으므로 여기에 없다. */
public record CoinInfo(String name, String englishName, String description, String logoUrl) {
    public CoinInfo {
        Assert.hasText(name, "코인 이름은 필수입니다");
        Assert.hasText(englishName, "코인 영어 이름은 필수입니다");
        Assert.hasText(description, "코인 설명은 필수입니다");
        Assert.hasText(logoUrl, "코인 로고 주소는 필수입니다");
    }
}
