package coin.coinzzickmock.domain.post;

import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import coin.coinzzickmock.domain.shared.Whitespace;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Post extends AbstractEntity {
    @ManyToOne
    private Member author;

    private PostCategory category;
    private String title;
    private PostContent content;

    /** 동시에 보는 사람이 많아 저장소가 DB에서 바로 올린다. */
    private long viewCount;

    private Instant createdAt;
    private @Nullable Instant deletedAt;

    public static Post write(
            Member author, PostCategory category, String title, String json, PostContentReader reader, Instant now) {
        Post post = new Post();
        post.author = Objects.requireNonNull(author);
        post.createdAt = Objects.requireNonNull(now);
        post.fill(category, title, json, reader);

        return post;
    }

    public void edit(Member editor, PostCategory category, String title, String json, PostContentReader reader) {
        requireNotDeleted();
        Assert.state(author.equals(editor), "작성자만 글을 고칠 수 있습니다");
        requireNoticePermission(this.category);

        fill(category, title, json, reader);
    }

    /** 붙은 이미지는 그대로다. 부르는 쪽은 같은 트랜잭션에서 이미지를 모두 떼야 한다. */
    public void delete(Member member, Instant now) {
        requireNotDeleted();
        Assert.state(author.equals(member) || member.isAdmin(), "작성자와 관리자만 글을 지울 수 있습니다");

        this.deletedAt = Objects.requireNonNull(now);
    }

    /** 이미 눌렀는지는 부르는 쪽이 먼저 확인한다. */
    public PostLike like(Member member) {
        requireNotDeleted();

        return PostLike.of(this, member);
    }

    /** 같은 이미지를 여러 번 썼어도 하나만 돌려준다. */
    public List<ContentImage> images(PostContentReader reader) {
        return content.images(reader);
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    private void fill(PostCategory category, String title, String json, PostContentReader reader) {
        requireNoticePermission(category);
        String strippedTitle = Whitespace.strip(title);
        Assert.isTrue(!strippedTitle.isEmpty() && strippedTitle.length() <= 200, "제목은 1~200자여야 합니다");
        PostContent checkedContent = PostContent.of(json, reader);

        this.category = category;
        this.title = strippedTitle;
        this.content = checkedContent;
    }

    private void requireNoticePermission(PostCategory category) {
        Assert.state(!category.isNotice() || author.isAdmin(), "공지는 관리자만 쓰고 고칠 수 있습니다");
    }

    private void requireNotDeleted() {
        Assert.state(!isDeleted(), "지운 글입니다");
    }
}
