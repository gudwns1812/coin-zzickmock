package coin.coinzzickmock.domain.postimage;

import static coin.coinzzickmock.domain.post.PostContentFixture.contentImage;
import static coin.coinzzickmock.domain.post.PostFixture.deletedPost;
import static coin.coinzzickmock.domain.post.PostFixture.post;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.member.MemberFixture;
import coin.coinzzickmock.domain.post.ContentImage;
import coin.coinzzickmock.domain.post.Post;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class PostImageTest {
    private static final ContentImage CHART = contentImage("chart");

    private final Member uploader = MemberFixture.passwordMember();
    private final Post post = post(uploader);
    private final PostImage image = PostImage.prepare(uploader, CHART.objectKey(), CHART.url());

    @Test
    void 처음에는_글에_붙지_않은_상태다() {
        assertThat(image.getUploader()).isSameAs(uploader);
        assertThat(image.getObjectKey()).isEqualTo(CHART.objectKey());
        assertThat(image.getUrl()).isEqualTo(CHART.url());
        assertState(PostImageStatus.PRESIGNED, null);
    }

    @Test
    void 올린_회원이나_이름이나_주소가_없으면_만들_수_없다() {
        assertThatNullPointerException().isThrownBy(() -> PostImage.prepare(null, "a", "https://a.com"));
        assertThatIllegalArgumentException().isThrownBy(() -> PostImage.prepare(uploader, " ", "https://a.com"))
                .withMessageContaining("이름");
        assertThatIllegalArgumentException().isThrownBy(() -> PostImage.prepare(uploader, "a", " "))
                .withMessageContaining("주소");
    }

    @Test
    void 자기_글에_붙이고_같은_글에_다시_붙여도_그대로다() {
        image.attachTo(post, CHART);
        assertState(PostImageStatus.ATTACHED, post);

        image.attachTo(post, CHART);
        assertState(PostImageStatus.ATTACHED, post);
    }

    @Test
    void 남의_글에는_붙일_수_없고_관리자도_같다() {
        for (Member other : new Member[] {MemberFixture.passwordMember("other"), MemberFixture.admin()}) {
            assertThatIllegalStateException().isThrownBy(() -> image.attachTo(post(other), CHART))
                    .withMessageContaining("자기가 올린 이미지만");
        }

        assertState(PostImageStatus.PRESIGNED, null);
    }

    @Test
    void 본문에_쓴_이름이나_주소가_올린_것과_다르면_붙일_수_없다() {
        ContentImage wrongKey = new ContentImage("community/other", CHART.url());
        ContentImage wrongUrl = new ContentImage(CHART.objectKey(), "https://evil.example.com/chart");

        for (ContentImage wrong : new ContentImage[] {wrongKey, wrongUrl}) {
            assertThatIllegalArgumentException().isThrownBy(() -> image.attachTo(post, wrong))
                    .withMessageContaining("이름이나 주소가 다릅니다");
        }

        assertState(PostImageStatus.PRESIGNED, null);
    }

    @Test
    void 자기_글이라도_다른_글에_붙은_이미지는_붙일_수_없다() {
        image.attachTo(post, CHART);

        assertThatIllegalStateException().isThrownBy(() -> image.attachTo(post(uploader), CHART))
                .withMessageContaining("다른 글에 붙어 있는");
        assertState(PostImageStatus.ATTACHED, post);
    }

    @Test
    void 지운_글에는_붙일_수_없다() {
        assertThatIllegalStateException().isThrownBy(() -> image.attachTo(deletedPost(uploader), CHART))
                .withMessageContaining("지운 글");
        assertState(PostImageStatus.PRESIGNED, null);
    }

    @Test
    void 글에서_뗀_이미지는_같은_글에도_다른_글에도_다시_붙일_수_있다() {
        for (Post next : new Post[] {post, post(uploader)}) {
            image.attachTo(post, CHART);

            image.detach();
            assertState(PostImageStatus.ORPHANED, null);

            image.attachTo(next, CHART);
            assertState(PostImageStatus.ATTACHED, next);
            image.detach();
        }
    }

    @Test
    void 지운_글에_붙어_있던_이미지도_뗄_수_있다() {
        image.attachTo(post, CHART);
        post.delete(uploader, post.getCreatedAt());

        image.detach();

        assertState(PostImageStatus.ORPHANED, null);
    }

    @Test
    void 붙어_있지_않은_이미지는_뗄_수_없다() {
        assertThatIllegalStateException().isThrownBy(image::detach).withMessageContaining("붙어 있지 않은");
        assertState(PostImageStatus.PRESIGNED, null);

        image.attachTo(post, CHART);
        image.detach();
        assertThatIllegalStateException().isThrownBy(image::detach);
        assertState(PostImageStatus.ORPHANED, null);
    }

    private void assertState(PostImageStatus status, @Nullable Post attachedPost) {
        assertThat(image.getStatus()).isEqualTo(status);
        assertThat(image.isAttached()).isEqualTo(attachedPost != null);
        assertThat(image.getPost()).isSameAs(attachedPost);
    }
}
