package coin.coinzzickmock.domain.post;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

/** 글자에 입힌 서식. 읽은 그대로 담으므로 허용한 서식이 아닐 수 있다. */
public record ContentMark(String type, Map<String, @Nullable Object> attributes) {
    private static final Pattern WEB_LINK = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE);

    public ContentMark {
        Objects.requireNonNull(type);
        attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }

    void requireAllowed() {
        switch (type) {
            case "bold", "italic", "code" -> Assert.isTrue(attributes.isEmpty(), "글자 서식에 쓸 수 없는 속성이 있습니다");
            case "link" -> requireWebLink();
            default -> throw new IllegalArgumentException("쓸 수 없는 글자 서식입니다: " + type);
        }
    }

    private void requireWebLink() {
        Assert.isTrue(attributes.keySet().equals(Set.of("href")), "링크에는 주소만 있어야 합니다");
        Assert.isTrue(attributes.get("href") instanceof String href && WEB_LINK.matcher(href).matches(),
                "링크는 http와 https 주소만 쓸 수 있습니다");
    }
}
