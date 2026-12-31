package coin.coinzzickmock.domain.comment;

import static coin.coinzzickmock.domain.post.PostFixture.WRITTEN_AT;
import static coin.coinzzickmock.domain.post.PostFixture.deletedPost;
import static coin.coinzzickmock.domain.post.PostFixture.post;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.member.MemberFixture;
import coin.coinzzickmock.domain.post.Post;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CommentTest {
    private static final Instant LATER = WRITTEN_AT.plusSeconds(60);

    private final Member postAuthor = MemberFixture.passwordMember("post-author");
    private final Member author = MemberFixture.passwordMember();
    private final Post post = post(postAuthor);

    @Test
    void 글에_댓글을_쓴다() {
        Comment comment = Comment.write(post, author, "좋은 글이네요", WRITTEN_AT);

        assertThat(comment.getPost()).isSameAs(post);
        assertThat(comment.getAuthor()).isSameAs(author);
        assertThat(comment.getContent()).isEqualTo("좋은 글이네요");
        assertThat(comment.getCreatedAt()).isEqualTo(WRITTEN_AT);
        assertThat(comment.getDeletedAt()).isNull();
        assertThat(comment.isDeleted()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 1_000})
    void 댓글은_앞뒤_공백을_떼고_1_000자까지_쓸_수_있다(int length) {
        assertThat(write("\u3000 " + "가".repeat(length) + " \n").getContent()).isEqualTo("가".repeat(length));
    }

    @Test
    void 댓글이_비었거나_공백뿐이거나_1_000자를_넘으면_거절한다() {
        for (String content : new String[] {"", " \n\u3000", "\u00A0", "가".repeat(1_001)}) {
            assertThatIllegalArgumentException().isThrownBy(() -> write(content)).withMessageContaining("댓글은");
        }
    }

    @Test
    void 지운_글에는_댓글을_쓸_수_없다() {
        Post deleted = deletedPost(postAuthor);

        assertThatIllegalStateException().isThrownBy(() -> Comment.write(deleted, author, "댓글", LATER))
                .withMessageContaining("지운 글");
    }

    @Test
    void 작성자나_작성_일시가_없으면_쓸_수_없다() {
        assertThatNullPointerException().isThrownBy(() -> Comment.write(post, null, "댓글", WRITTEN_AT));
        assertThatNullPointerException().isThrownBy(() -> Comment.write(post, author, "댓글", null));
    }

    @Test
    void 댓글을_쓴_회원과_관리자는_댓글을_지울_수_있다() {
        for (Member member : new Member[] {author, MemberFixture.admin()}) {
            Comment comment = write("댓글");

            comment.delete(member, LATER);

            assertThat(comment.isDeleted()).isTrue();
            assertThat(comment.getDeletedAt()).isEqualTo(LATER);
            assertThat(comment.getContent()).isEqualTo("댓글");
        }
    }

    @Test
    void 글_작성자라도_남의_댓글은_지울_수_없다() {
        Comment comment = write("댓글");

        assertThatIllegalStateException().isThrownBy(() -> comment.delete(postAuthor, LATER))
                .withMessageContaining("작성자와 관리자만");
        assertThat(comment.isDeleted()).isFalse();
    }

    @Test
    void 이미_지운_댓글을_다시_지우면_거절하고_처음_삭제_일시를_남긴다() {
        Comment comment = write("댓글");
        comment.delete(author, LATER);

        assertThatIllegalStateException().isThrownBy(() -> comment.delete(author, LATER.plusSeconds(1)))
                .withMessage("이미 지운 댓글입니다");
        assertThat(comment.getDeletedAt()).isEqualTo(LATER);
    }

    @Test
    void 삭제_일시가_없으면_지울_수_없다() {
        Comment comment = write("댓글");

        assertThatNullPointerException().isThrownBy(() -> comment.delete(author, null));
        assertThat(comment.isDeleted()).isFalse();
    }

    private Comment write(String content) {
        return Comment.write(post, author, content, WRITTEN_AT);
    }
}
