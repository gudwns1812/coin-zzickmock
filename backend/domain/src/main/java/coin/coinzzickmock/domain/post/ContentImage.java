package coin.coinzzickmock.domain.post;

import java.util.Objects;

/** 본문에 쓴 이미지. 이 서비스에 올린 것인지는 글 이미지가 확인한다. */
public record ContentImage(String objectKey, String url) {
    public ContentImage {
        Objects.requireNonNull(objectKey);
        Objects.requireNonNull(url);
    }
}
