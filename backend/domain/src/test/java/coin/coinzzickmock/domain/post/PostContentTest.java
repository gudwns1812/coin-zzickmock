package coin.coinzzickmock.domain.post;

import static coin.coinzzickmock.domain.post.PostContentFixture.content;
import static coin.coinzzickmock.domain.post.PostContentFixture.contentImage;
import static coin.coinzzickmock.domain.post.PostContentFixture.document;
import static coin.coinzzickmock.domain.post.PostContentFixture.heading;
import static coin.coinzzickmock.domain.post.PostContentFixture.image;
import static coin.coinzzickmock.domain.post.PostContentFixture.images;
import static coin.coinzzickmock.domain.post.PostContentFixture.link;
import static coin.coinzzickmock.domain.post.PostContentFixture.mark;
import static coin.coinzzickmock.domain.post.PostContentFixture.node;
import static coin.coinzzickmock.domain.post.PostContentFixture.ofDocument;
import static coin.coinzzickmock.domain.post.PostContentFixture.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PostContentTest {
    private static final ContentNode TEXT = text("글");

    @Test
    void 허용한_서식을_모두_쓸_수_있고_받은_JSON을_그대로_남긴다() {
        PostContentFixture content = content(
                heading(1, TEXT), heading(4, TEXT),
                node("paragraph", text("a", mark("bold"), mark("italic")), node("hardBreak"), text("b", mark("code")),
                        text("c", link("http://example.com")), text("d", link("https://example.com/a?b=c#d")),
                        text("e", link("HTTPS://Example.com"))),
                node("bulletList", node("listItem", node("paragraph", TEXT))),
                node("orderedList", node("listItem", node("paragraph", TEXT))),
                node("blockquote", node("paragraph")),
                node("codeBlock", TEXT),
                image("a"));

        assertThat(of(content).json()).isEqualTo(content.json());
    }

    @ParameterizedTest
    @ValueSource(strings = {"table", "script", "horizontalRule", "Paragraph", "doc", ""})
    void 모르는_서식은_거절한다(String type) {
        assertRejected("쓸 수 없는 서식입니다", TEXT, node(type));
    }

    @Test
    void 글_본문이_아닌_JSON은_거절한다() {
        ContentNode withAttribute = new ContentNode("doc", Map.of("id", 1), null, List.of(), List.of(TEXT));
        ContentNode withText = new ContentNode("doc", Map.of(), "글", List.of(), List.of(TEXT));

        assertRejected("글 본문이 아닙니다", ofDocument("{}", node("paragraph", TEXT)));
        assertRejected("속성이 올바르지 않습니다", ofDocument("{}", withAttribute));
        assertRejected("글자를 넣을 수 없는 서식", ofDocument("{}", withText));
    }

    @ParameterizedTest
    @ValueSource(strings = {"paragraph", "bulletList", "orderedList", "listItem", "blockquote", "codeBlock",
            "hardBreak", "text"})
    void 속성이_없는_서식에_속성이_있으면_값이_없어도_거절한다(String type) {
        String text = type.equals("text") ? "글" : null;

        assertRejected("속성이 올바르지 않습니다", TEXT,
                new ContentNode(type, Collections.singletonMap("style", null), text, List.of(), List.of()));
    }

    @Test
    void 제목은_단계만_1부터_4까지_받는다() {
        for (Object level : new Object[] {0, 5, "2", 2.0}) {
            assertRejected("1~4단계만", heading(level, TEXT));
        }

        assertRejected("속성이 올바르지 않습니다", node("heading", TEXT));
        assertRejected("속성이 올바르지 않습니다", withAttributes("heading", Map.of("level", 1, "id", "a")));
    }

    @Test
    void 이미지는_이름과_주소만_받고_둘_다_글자여야_한다() {
        assertRejected("속성이 올바르지 않습니다", withAttributes("image", Map.of("src", "https://a.com")));
        assertRejected("속성이 올바르지 않습니다",
                withAttributes("image", Map.of("objectKey", "a", "src", "https://a.com", "onerror", "alert")));
        assertRejected("이미지의 이름과 주소", withAttributes("image", Map.of("objectKey", 1, "src", "https://a.com")));
        assertRejected("이미지의 이름과 주소", withAttributes("image", Map.of("objectKey", "a", "src", 1)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(1)", " https://example.com", "ftp://example.com", "//example.com",
            "https://", "https://a b", "data:text/html,https://example.com", ""})
    void http와_https가_아닌_링크는_거절한다(String href) {
        assertRejected("http와 https 주소만", text("글", link(href)));
    }

    @Test
    void 링크에는_주소_하나만_있어야_한다() {
        assertRejected("http와 https 주소만", text("글", link(1)));
        assertRejected("주소만 있어야", text("글", mark("link")));
        assertRejected("주소만 있어야",
                text("글", new ContentMark("link", Map.of("href", "https://a.com", "onclick", "alert"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"strike", "underline", "textStyle", ""})
    void 모르는_글자_서식은_거절한다(String type) {
        assertRejected("쓸 수 없는 글자 서식", text("글", mark("bold"), mark(type)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"bold", "italic", "code"})
    void 글자_서식에는_속성을_넣을_수_없다(String type) {
        assertRejected("글자 서식에 쓸 수 없는 속성", text("글", new ContentMark(type, Map.of("style", "color:red"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"paragraph", "bulletList", "orderedList", "listItem", "blockquote", "codeBlock",
            "hardBreak", "heading", "image"})
    void 글자는_글자_조각에만_넣을_수_있다(String type) {
        Map<String, Object> attributes = switch (type) {
            case "heading" -> Map.of("level", 1);
            case "image" -> Map.of("objectKey", "a", "src", "https://a.com");
            default -> Map.of();
        };

        assertRejected("글자를 넣을 수 없는 서식", TEXT, new ContentNode(type, attributes, "글", List.of(), List.of()));
        assertRejected("글자를 넣을 수 없는 서식", TEXT,
                new ContentNode(type, attributes, null, List.of(mark("bold")), List.of()));
    }

    @Test
    void 글자와_줄바꿈과_이미지_안에는_다른_내용을_넣을_수_없다() {
        List<ContentNode> children = List.of(TEXT);

        assertRejected("다른 내용을 넣을 수 없는", new ContentNode("text", Map.of(), "글", List.of(), children));
        assertRejected("다른 내용을 넣을 수 없는", node("hardBreak", TEXT));
        assertRejected("다른 내용을 넣을 수 없는",
                new ContentNode("image", image("a").attributes(), null, List.of(), children));
        assertRejected("글자가 없습니다", TEXT, node("text"));
    }

    @Test
    void 깊은_곳에_있는_잘못된_서식도_거절한다() {
        assertRejected("쓸 수 없는 서식입니다", TEXT, node("bulletList", node("listItem", node("paragraph", node("video")))));
    }

    @Test
    void 글자는_모두_더해_10_000자까지_쓸_수_있다() {
        of(content(text("가".repeat(9_999)), node("paragraph", text("가"))));

        assertRejected("10,000자까지", text("가".repeat(9_999)), node("paragraph", text("가나")));
    }

    @Test
    void 이미지는_같은_것도_따로_세어_10개까지_넣을_수_있다() {
        of(content(images(10)));

        assertRejected("이미지는 10개까지", images(11));
        assertRejected("이미지는 10개까지", node("blockquote", images(10)), image("image-0"));
    }

    @Test
    void 깊이는_20단계까지_쓸_수_있다() {
        of(ofDocument("{}", nested(20)));

        assertRejected("너무 깊습니다", ofDocument("{}", nested(21)));
    }

    @Test
    void JSON은_256KB까지_쓸_수_있다() {
        String largest = "가".repeat(87_381) + "a";

        assertThat(of(ofDocument(largest, document(TEXT))).json()).isEqualTo(largest);
        assertRejected("너무 큽니다", ofDocument(largest + "a", document(TEXT)));
    }

    @Test
    void 글자도_이미지도_없거나_공백뿐이면_거절한다() {
        assertRejected("본문을 입력해야 합니다");
        assertRejected("본문을 입력해야 합니다", node("paragraph"));
        assertRejected("본문을 입력해야 합니다", node("paragraph", text(" \n"), node("hardBreak"), text("\u3000"), text("\u00A0")));
    }

    @Test
    void 글자나_이미지_하나만_있어도_쓸_수_있다() {
        of(content(node("paragraph", text(" "), text("."))));
        of(content(image("a")));
        of(content(text(" "), image("a")));
    }

    @Test
    void 저장된_본문은_지금_허용하지_않는_서식이_있어도_이미지를_알려_준다() {
        PostContentFixture old = content(node("table", image("a")));

        assertThat(new PostContent(old.json()).images(old.reader())).containsExactly(contentImage("a"));
    }

    @Test
    void 이미지에는_이름과_주소가_모두_있어야_한다() {
        assertThatNullPointerException().isThrownBy(() -> new ContentImage(null, "https://a.com"));
        assertThatNullPointerException().isThrownBy(() -> new ContentImage("a", null));
    }

    private static PostContent of(PostContentFixture content) {
        return PostContent.of(content.json(), content.reader());
    }

    private static ContentNode withAttributes(String type, Map<String, @Nullable Object> attributes) {
        return new ContentNode(type, attributes, null, List.of(), List.of());
    }

    /** 문서부터 글자까지 모두 depth단계다. */
    private static ContentNode nested(int depth) {
        ContentNode node = TEXT;
        for (int i = 0; i < depth - 2; i++) {
            node = node("blockquote", node);
        }

        return document(node);
    }

    private static void assertRejected(String message, ContentNode... children) {
        assertRejected(message, content(children));
    }

    private static void assertRejected(String message, PostContentFixture content) {
        assertThatIllegalArgumentException().isThrownBy(() -> of(content)).withMessageContaining(message);
    }
}
