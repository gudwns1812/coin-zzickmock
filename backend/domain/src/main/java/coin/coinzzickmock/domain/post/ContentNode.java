package coin.coinzzickmock.domain.post;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

/** 본문을 이루는 조각. 읽은 그대로 담으므로 허용한 서식이 아닐 수 있다. */
public record ContentNode(
        String type,
        Map<String, @Nullable Object> attributes,
        @Nullable String text,
        List<ContentMark> marks,
        List<ContentNode> children) {
    private static final String DOCUMENT = "doc";
    private static final String TEXT = "text";
    private static final String IMAGE = "image";

    public ContentNode {
        Objects.requireNonNull(type);
        attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
        marks = List.copyOf(marks);
        children = List.copyOf(children);
    }

    void requireDocument() {
        Assert.isTrue(type.equals(DOCUMENT), "글 본문이 아닙니다");
        requireAttributes(Set.of());
        requireNoText();
    }

    /** 끝까지 내려가지 않고 넘는 곳에서 바로 멈춘다. */
    void requireDepth(int max) {
        Assert.isTrue(max > 0, "본문이 너무 깊습니다");

        children.forEach(child -> child.requireDepth(max - 1));
    }

    void requireAllowed() {
        switch (type) {
            case "paragraph", "bulletList", "orderedList", "listItem", "blockquote", "codeBlock" -> {
                requireAttributes(Set.of());
                requireNoText();
            }
            case "heading" -> {
                requireAttributes(Set.of("level"));
                requireHeadingLevel();
                requireNoText();
            }
            case "hardBreak" -> {
                requireAttributes(Set.of());
                requireNoText();
                requireNoChildren();
            }
            case IMAGE -> {
                requireAttributes(Set.of("objectKey", "src"));
                requireImageSource();
                requireNoText();
                requireNoChildren();
            }
            case TEXT -> {
                requireAttributes(Set.of());
                requireText();
                requireNoChildren();
            }
            default -> throw new IllegalArgumentException("쓸 수 없는 서식입니다: " + type);
        }
    }

    Stream<ContentNode> descendants() {
        return children.stream().flatMap(child -> Stream.concat(Stream.of(child), child.descendants()));
    }

    boolean isImage() {
        return type.equals(IMAGE);
    }

    ContentImage toImage() {
        return new ContentImage((String) attributes.get("objectKey"), (String) attributes.get("src"));
    }

    private void requireAttributes(Set<String> names) {
        Assert.isTrue(attributes.keySet().equals(names), "본문의 속성이 올바르지 않습니다: " + type);
    }

    private void requireHeadingLevel() {
        Assert.isTrue(attributes.get("level") instanceof Integer level && level >= 1 && level <= 4,
                "제목은 1~4단계만 쓸 수 있습니다");
    }

    private void requireImageSource() {
        Assert.isTrue(attributes.values().stream().allMatch(String.class::isInstance), "이미지의 이름과 주소가 필요합니다");
    }

    private void requireText() {
        Assert.isTrue(text != null, "글자가 없습니다");
        marks.forEach(ContentMark::requireAllowed);
    }

    private void requireNoText() {
        Assert.isTrue(text == null && marks.isEmpty(), "글자를 넣을 수 없는 서식입니다: " + type);
    }

    private void requireNoChildren() {
        Assert.isTrue(children.isEmpty(), "다른 내용을 넣을 수 없는 서식입니다: " + type);
    }
}
