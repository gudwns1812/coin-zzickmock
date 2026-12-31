package coin.coinzzickmock.domain.comment;

import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.post.Post;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.Whitespace;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Comment extends AbstractEntity {
    @ManyToOne
    private Post post;

    @ManyToOne
    private Member author;

    private String content;

    private Instant createdAt;
    private @Nullable Instant deletedAt;

    public static Comment write(Post post, Member author, String content, Instant now) {
        Assert.state(!post.isDeleted(), "지운 글에는 댓글을 쓸 수 없습니다");
        String strippedContent = Whitespace.strip(content);
        Assert.isTrue(!strippedContent.isEmpty() && strippedContent.length() <= 1_000, "댓글은 1~1,000자여야 합니다");

        Comment comment = new Comment();
        comment.post = post;
        comment.author = Objects.requireNonNull(author);
        comment.content = strippedContent;
        comment.createdAt = Objects.requireNonNull(now);

        return comment;
    }

    public void delete(Member member, Instant now) {
        Assert.state(!isDeleted(), "이미 지운 댓글입니다");
        Assert.state(author.equals(member) || member.isAdmin(), "작성자와 관리자만 댓글을 지울 수 있습니다");

        this.deletedAt = Objects.requireNonNull(now);
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
