package coin.coinzzickmock.domain.post;

import static coin.coinzzickmock.domain.post.PostContentFixture.document;
import static coin.coinzzickmock.domain.post.PostContentFixture.link;
import static coin.coinzzickmock.domain.post.PostContentFixture.mark;
import static coin.coinzzickmock.domain.post.PostContentFixture.node;
import static coin.coinzzickmock.domain.post.PostContentFixture.ofDocument;
import static coin.coinzzickmock.domain.post.PostContentFixture.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import org.jspecify.annotations.Nullable;

class PostContentPropertyTest {
    @Property
    void 허용한_서식만_쓴_본문은_받는다(@ForAll("documents") ContentNode document) {
        assertThat(of(document).json()).isEqualTo("{}");
    }

    @Property
    void 어디든_모르는_서식이_하나라도_있으면_거절한다(
            @ForAll("documents") ContentNode document,
            @ForAll("corruptions") Corruption corruption,
            @ForAll @IntRange(max = 1_000) int position) {
        int count = (int) document.descendants().count();
        ContentNode corrupted = replace(document, new AtomicInteger(position % count + 1), corruption::apply);

        assertThatIllegalArgumentException().isThrownBy(() -> of(corrupted));
    }

    @Provide
    Arbitrary<ContentNode> documents() {
        return blocks(3).list().ofMaxSize(4).map(blocks -> {
            List<ContentNode> children = new ArrayList<>(blocks);
            children.add(node("paragraph", text("글")));

            return document(children.toArray(ContentNode[]::new));
        });
    }

    @Provide
    Arbitrary<Corruption> corruptions() {
        return Arbitraries.of(Corruption.class);
    }

    private static Arbitrary<ContentNode> blocks(int depth) {
        Arbitrary<ContentNode> leaves = Arbitraries.oneOf(texts(), Arbitraries.of(node("hardBreak")));
        if (depth == 0) {
            return leaves;
        }

        Arbitrary<Integer> levels = Arbitraries.integers().between(1, 4);
        Arbitrary<ContentNode[]> children = blocks(depth - 1).array(ContentNode[].class).ofMaxSize(3);
        Arbitrary<ContentNode> containers = Arbitraries
                .of("paragraph", "bulletList", "orderedList", "listItem", "blockquote", "codeBlock")
                .flatMap(type -> children.map(nodes -> node(type, nodes)));
        Arbitrary<ContentNode> headings =
                levels.flatMap(level -> children.map(nodes -> PostContentFixture.heading(level, nodes)));

        return Arbitraries.oneOf(leaves, containers, headings);
    }

    private static Arbitrary<ContentNode> texts() {
        Arbitrary<ContentMark[]> marks = Arbitraries
                .of(mark("bold"), mark("italic"), mark("code"), link("https://example.com"))
                .array(ContentMark[].class).ofMaxSize(3);

        return Arbitraries.strings().ofMaxLength(20).flatMap(value -> marks.map(applied -> text(value, applied)));
    }

    /** 문서를 0번으로 두고 앞에서부터 센 자리의 조각 하나를 바꾼다. */
    private static ContentNode replace(ContentNode node, AtomicInteger left, UnaryOperator<ContentNode> change) {
        if (left.getAndDecrement() == 0) {
            return change.apply(node);
        }

        List<ContentNode> children = node.children().stream().map(child -> replace(child, left, change)).toList();

        return new ContentNode(node.type(), node.attributes(), node.text(), node.marks(), children);
    }

    private static PostContent of(ContentNode document) {
        PostContentFixture content = ofDocument("{}", document);

        return PostContent.of(content.json(), content.reader());
    }

    enum Corruption {
        TYPE,
        ATTRIBUTE,
        MARK;

        ContentNode apply(ContentNode node) {
            return switch (this) {
                case TYPE -> new ContentNode(
                        "x-" + node.type(), node.attributes(), node.text(), node.marks(), node.children());
                case ATTRIBUTE -> new ContentNode(
                        node.type(), withUnknown(node.attributes()), node.text(), node.marks(), node.children());
                case MARK -> new ContentNode(
                        node.type(), node.attributes(), node.text(), List.of(mark("strike")), node.children());
            };
        }

        private static Map<String, @Nullable Object> withUnknown(Map<String, @Nullable Object> attributes) {
            Map<String, @Nullable Object> changed = new LinkedHashMap<>(attributes);
            changed.put("onclick", "alert(1)");

            return changed;
        }
    }
}
