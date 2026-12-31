package coin.coinzzickmock.domain.post;

import static coin.coinzzickmock.domain.post.PostContentFixture.content;
import static coin.coinzzickmock.domain.post.PostContentFixture.node;
import static coin.coinzzickmock.domain.post.PostContentFixture.text;

import coin.coinzzickmock.domain.member.Member;
import java.time.Instant;

public final class PostFixture {
    public static final Instant WRITTEN_AT = Instant.parse("2026-01-07T03:00:00Z");
    public static final PostContentFixture CONTENT = content(node("paragraph", text("비트코인이 올랐다")));

    private PostFixture() {
    }

    public static Post post(Member author) {
        return post(author, PostCategory.CHAT);
    }

    public static Post post(Member author, PostCategory category) {
        return Post.write(author, category, "오늘의 시장", CONTENT.json(), CONTENT.reader(), WRITTEN_AT);
    }

    public static Post deletedPost(Member author) {
        Post post = post(author);
        post.delete(author, WRITTEN_AT.plusSeconds(1));

        return post;
    }
}
