package coin.coinzzickmock.domain.post;

import coin.coinzzickmock.domain.shared.Whitespace;
import jakarta.persistence.Embeddable;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.springframework.util.Assert;

/** 에디터가 만든 JSON 문서. 허용하는 서식을 줄여도 옛 글을 읽을 수 있도록 생성자에서는 검사하지 않는다. */
@Embeddable
public record PostContent(String json) {
    private static final int MAX_BYTES = 256 * 1024;
    private static final int MAX_DEPTH = 20;
    private static final int MAX_TEXT_LENGTH = 10_000;
    private static final int MAX_IMAGES = 10;

    static PostContent of(String json, PostContentReader reader) {
        Assert.isTrue(json.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES, "본문이 너무 큽니다");

        ContentNode document = reader.read(json);
        document.requireDocument();
        document.requireDepth(MAX_DEPTH);

        List<ContentNode> nodes = document.descendants().toList();
        nodes.forEach(ContentNode::requireAllowed);
        requireSize(nodes);

        return new PostContent(json);
    }

    private static void requireSize(List<ContentNode> nodes) {
        List<String> texts = nodes.stream().map(ContentNode::text).filter(Objects::nonNull).toList();
        int textLength = texts.stream().mapToInt(String::length).sum();
        long imageCount = nodes.stream().filter(ContentNode::isImage).count();

        Assert.isTrue(textLength <= MAX_TEXT_LENGTH, "본문은 10,000자까지 쓸 수 있습니다");
        Assert.isTrue(imageCount <= MAX_IMAGES, "이미지는 10개까지 넣을 수 있습니다");
        Assert.isTrue(imageCount > 0 || !texts.stream().allMatch(Whitespace::isBlank), "본문을 입력해야 합니다");
    }

    List<ContentImage> images(PostContentReader reader) {
        return reader.read(json).descendants()
                .filter(ContentNode::isImage)
                .map(ContentNode::toImage)
                .distinct()
                .toList();
    }
}
