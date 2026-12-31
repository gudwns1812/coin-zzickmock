package coin.coinzzickmock.domain.post;

import static coin.coinzzickmock.domain.post.PostContentFixture.content;
import static coin.coinzzickmock.domain.post.PostContentFixture.contentImage;
import static coin.coinzzickmock.domain.post.PostContentFixture.image;
import static coin.coinzzickmock.domain.post.PostContentFixture.node;
import static coin.coinzzickmock.domain.post.PostContentFixture.text;
import static coin.coinzzickmock.domain.post.PostFixture.CONTENT;
import static coin.coinzzickmock.domain.post.PostFixture.WRITTEN_AT;
import static coin.coinzzickmock.domain.post.PostFixture.deletedPost;
import static coin.coinzzickmock.domain.post.PostFixture.post;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.member.MemberFixture;
import coin.coinzzickmock.domain.member.MemberRole;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class PostTest {
    private static final Instant LATER = WRITTEN_AT.plusSeconds(60);
    private static final PostContentFixture NEW_CONTENT = content(node("paragraph", text("다시 내렸다")));

    private final Member member = MemberFixture.passwordMember();
    private final Member admin = MemberFixture.admin();

    @Test
    void 글을_쓰면_조회수는_0이고_지우지_않은_상태다() {
        Post post = Post.write(
                member, PostCategory.COIN_INFORMATION, "오늘의 시장", CONTENT.json(), CONTENT.reader(), WRITTEN_AT);

        assertThat(post.getAuthor()).isSameAs(member);
        assertThat(post.getCategory()).isEqualTo(PostCategory.COIN_INFORMATION);
        assertThat(post.getTitle()).isEqualTo("오늘의 시장");
        assertThat(post.getContent()).isEqualTo(new PostContent(CONTENT.json()));
        assertThat(post.getViewCount()).isZero();
        assertThat(post.getCreatedAt()).isEqualTo(WRITTEN_AT);
        assertThat(post.getDeletedAt()).isNull();
        assertThat(post.isDeleted()).isFalse();
    }

    @Test
    void 공지는_관리자만_쓸_수_있다() {
        assertThat(post(admin, PostCategory.NOTICE).getCategory()).isEqualTo(PostCategory.NOTICE);
        assertThatIllegalStateException().isThrownBy(() -> post(member, PostCategory.NOTICE))
                .withMessageContaining("공지는 관리자만");
    }

    @ParameterizedTest
    @EnumSource(value = PostCategory.class, names = "NOTICE", mode = EnumSource.Mode.EXCLUDE)
    void 공지가_아닌_글은_누구나_쓸_수_있다(PostCategory category) {
        assertThat(post(member, category).getCategory()).isEqualTo(category);
        assertThat(post(admin, category).getCategory()).isEqualTo(category);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 200})
    void 제목은_앞뒤_공백을_떼고_200자까지_쓸_수_있다(int length) {
        Post post = write("\u3000 " + "가".repeat(length) + " \n");

        assertThat(post.getTitle()).isEqualTo("가".repeat(length));
    }

    @Test
    void 제목이_비었거나_공백뿐이거나_200자를_넘으면_거절한다() {
        for (String title : new String[] {"", " \t\n\u3000", "\u00A0", "가".repeat(201)}) {
            assertThatIllegalArgumentException().isThrownBy(() -> write(title))
                    .withMessageContaining("제목은");
        }
    }

    @Test
    void 쓸_수_없는_본문으로는_글을_쓸_수_없다() {
        PostContentFixture script = content(node("script", text("alert")));

        assertThatIllegalArgumentException().isThrownBy(() -> Post.write(
                member, PostCategory.CHAT, "제목", script.json(), script.reader(), WRITTEN_AT))
                .withMessageContaining("쓸 수 없는 서식");
    }

    @Test
    void 작성자나_작성_일시가_없으면_쓸_수_없다() {
        assertThatNullPointerException().isThrownBy(() -> post(null));
        assertThatNullPointerException().isThrownBy(() -> Post.write(
                member, PostCategory.CHAT, "제목", CONTENT.json(), CONTENT.reader(), null));
    }

    @Test
    void 작성자가_글을_고치면_분류와_제목과_본문만_바뀐다() {
        Post post = post(member);

        edit(post, member, PostCategory.CHART_ANALYSIS, " 새 제목 ");

        assertThat(post.getCategory()).isEqualTo(PostCategory.CHART_ANALYSIS);
        assertThat(post.getTitle()).isEqualTo("새 제목");
        assertThat(post.getContent().json()).isEqualTo(NEW_CONTENT.json());
        assertThat(post.getAuthor()).isSameAs(member);
        assertThat(post.getCreatedAt()).isEqualTo(WRITTEN_AT);
        assertThat(post.getViewCount()).isZero();
    }

    @ParameterizedTest
    @EnumSource(PostCategory.class)
    void 관리자라도_남의_글은_고칠_수_없다(PostCategory category) {
        Post post = post(MemberFixture.changeRole(member, MemberRole.ADMIN), category);

        for (Member other : new Member[] {admin, MemberFixture.passwordMember("other")}) {
            assertThatIllegalStateException().isThrownBy(() -> edit(post, other, PostCategory.CHAT, "새 제목"))
                    .withMessageContaining("작성자만");
        }

        assertUnchanged(post, category);
    }

    @ParameterizedTest
    @CsvSource({"CHAT, NOTICE", "NOTICE, NOTICE", "NOTICE, CHAT"})
    void 공지를_고치거나_공지로_바꾸는_것은_관리자인_작성자만_할_수_있다(PostCategory from, PostCategory to) {
        Post post = post(admin, from);
        edit(post, admin, to, "새 제목");
        assertThat(post.getCategory()).isEqualTo(to);

        Post another = post(admin, from);
        MemberFixture.changeRole(admin, MemberRole.USER);
        assertThatIllegalStateException().isThrownBy(() -> edit(another, admin, to, "새 제목"))
                .withMessageContaining("공지는 관리자만");
        assertUnchanged(another, from);
    }

    @Test
    void 제목이나_본문이_잘못되면_아무것도_바뀌지_않는다() {
        Post post = post(member);
        PostContentFixture empty = content(node("paragraph"));

        assertThatIllegalArgumentException().isThrownBy(() -> edit(post, member, PostCategory.CHART_ANALYSIS, " "));
        assertThatIllegalArgumentException().isThrownBy(() -> post.edit(
                member, PostCategory.CHART_ANALYSIS, "새 제목", empty.json(), empty.reader()));

        assertUnchanged(post, PostCategory.CHAT);
    }

    @ParameterizedTest
    @EnumSource(PostCategory.class)
    void 작성자와_관리자는_글을_지울_수_있다(PostCategory category) {
        MemberFixture.changeRole(member, MemberRole.ADMIN);
        Post own = post(member, category);
        Post others = post(member, category);
        MemberFixture.changeRole(member, MemberRole.USER);

        own.delete(member, LATER);
        others.delete(admin, LATER);

        for (Post post : new Post[] {own, others}) {
            assertThat(post.isDeleted()).isTrue();
            assertThat(post.getDeletedAt()).isEqualTo(LATER);
            assertUnchanged(post, category);
        }
    }

    @ParameterizedTest
    @EnumSource(PostCategory.class)
    void 작성자도_관리자도_아니면_글을_지울_수_없다(PostCategory category) {
        Post post = post(MemberFixture.changeRole(member, MemberRole.ADMIN), category);

        assertThatIllegalStateException()
                .isThrownBy(() -> post.delete(MemberFixture.passwordMember("other"), LATER))
                .withMessageContaining("작성자와 관리자만");
        assertThat(post.isDeleted()).isFalse();
    }

    @Test
    void 삭제_일시가_없으면_지울_수_없다() {
        Post post = post(member);

        assertThatNullPointerException().isThrownBy(() -> post.delete(member, null));
        assertThat(post.isDeleted()).isFalse();
    }

    @Test
    void 지운_글은_고치거나_다시_지우거나_좋아요를_누를_수_없다() {
        Post post = deletedPost(member);
        Instant deletedAt = post.getDeletedAt();

        assertThatIllegalStateException().isThrownBy(() -> edit(post, member, PostCategory.CHAT, "새 제목"))
                .withMessage("지운 글입니다");
        assertThatIllegalStateException().isThrownBy(() -> post.delete(admin, LATER)).withMessage("지운 글입니다");
        assertThatIllegalStateException().isThrownBy(() -> post.like(member)).withMessage("지운 글입니다");

        assertUnchanged(post, PostCategory.CHAT);
        assertThat(post.getDeletedAt()).isEqualTo(deletedAt);
    }

    @Test
    void 자기_글에도_남의_글에도_좋아요를_누를_수_있다() {
        Post post = post(member);

        for (Member liker : new Member[] {member, admin}) {
            PostLike like = post.like(liker);

            assertThat(like.getPost()).isSameAs(post);
            assertThat(like.getMember()).isSameAs(liker);
        }
    }

    @Test
    void 회원이_없으면_좋아요를_누를_수_없다() {
        assertThatNullPointerException().isThrownBy(() -> post(member).like(null));
    }

    @Test
    void 본문에_쓴_이미지를_겹치지_않게_순서대로_알려_준다() {
        PostContentFixture content = content(image("b"), node("listItem", image("a")), image("b"), text("글"));
        Post post = Post.write(member, PostCategory.CHAT, "제목", content.json(), content.reader(), WRITTEN_AT);

        assertThat(post.images(content.reader())).containsExactly(contentImage("b"), contentImage("a"));
        assertThat(post(member).images(CONTENT.reader())).isEmpty();
    }

    private Post write(String title) {
        return Post.write(member, PostCategory.CHAT, title, CONTENT.json(), CONTENT.reader(), WRITTEN_AT);
    }

    private static void edit(Post post, Member editor, PostCategory category, String title) {
        post.edit(editor, category, title, NEW_CONTENT.json(), NEW_CONTENT.reader());
    }

    private static void assertUnchanged(Post post, PostCategory category) {
        assertThat(post.getCategory()).isEqualTo(category);
        assertThat(post.getTitle()).isEqualTo("오늘의 시장");
        assertThat(post.getContent().json()).isEqualTo(CONTENT.json());
    }
}
