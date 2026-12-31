package coin.coinzzickmock.domain.post;

/**
 * 본문 JSON을 읽는다. 허용한 서식인지는 도메인이 검사하므로, 모르는 종류와 속성도 버리지 않고 넘긴다.
 * JSON이 아니거나 {@link ContentNode}와 {@link ContentMark}에 담을 자리가 없는 이름이 있으면 IllegalArgumentException을 던진다.
 */
public interface PostContentReader {
    ContentNode read(String json);
}
