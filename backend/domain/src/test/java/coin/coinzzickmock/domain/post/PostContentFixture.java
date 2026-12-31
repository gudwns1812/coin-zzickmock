package coin.coinzzickmock.domain.post;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.springframework.util.Assert;

/** 도메인에는 JSON을 읽는 구현이 없어, 저장한 JSON을 넘기면 정해 둔 나무를 돌려준다. */
public record PostContentFixture(String json, PostContentReader reader) {
    public static PostContentFixture content(ContentNode... children) {
        return ofDocument("{\"id\":\"" + List.of(children).hashCode() + "\"}", document(children));
    }

    public static PostContentFixture ofDocument(String json, ContentNode document) {
        return new PostContentFixture(json, read -> {
            Assert.isTrue(read.equals(json), "저장한 JSON이 아닙니다");

            return document;
        });
    }

    public static ContentNode document(ContentNode... children) {
        return node("doc", children);
    }

    public static ContentNode node(String type, ContentNode... children) {
        return new ContentNode(type, Map.of(), null, List.of(), List.of(children));
    }

    public static ContentNode heading(Object level, ContentNode... children) {
        return new ContentNode("heading", Map.of("level", level), null, List.of(), List.of(children));
    }

    public static ContentNode text(String text, ContentMark... marks) {
        return new ContentNode("text", Map.of(), text, List.of(marks), List.of());
    }

    public static ContentNode image(String name) {
        ContentImage image = contentImage(name);

        return new ContentNode("image", Map.of("objectKey", image.objectKey(), "src", image.url()),
                null, List.of(), List.of());
    }

    public static ContentNode[] images(int count) {
        return IntStream.range(0, count).mapToObj(index -> image("image-" + index)).toArray(ContentNode[]::new);
    }

    public static ContentImage contentImage(String name) {
        return new ContentImage("community/" + name, "https://images.example.com/community/" + name);
    }

    public static ContentMark mark(String type) {
        return new ContentMark(type, Map.of());
    }

    public static ContentMark link(Object href) {
        return new ContentMark("link", Map.of("href", href));
    }
}
