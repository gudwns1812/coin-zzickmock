package coin.coinzzickmock.domain.post;

import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.NaturalId;

/** 계속 쌓이므로 글은 좋아요를 참조하지 않는다. 취소하면 행을 지운다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PostLike extends AbstractEntity {
    @NaturalId
    @ManyToOne
    private Post post;

    @NaturalId
    @ManyToOne
    private Member member;

    static PostLike of(Post post, Member member) {
        PostLike like = new PostLike();
        like.post = post;
        like.member = Objects.requireNonNull(member);

        return like;
    }
}
