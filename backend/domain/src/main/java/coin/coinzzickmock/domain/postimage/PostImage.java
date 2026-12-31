package coin.coinzzickmock.domain.postimage;

import coin.coinzzickmock.domain.member.Member;
import coin.coinzzickmock.domain.post.ContentImage;
import coin.coinzzickmock.domain.post.Post;
import coin.coinzzickmock.domain.shared.AbstractEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.NaturalId;
import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

/** 글을 쓰는 도중에 올리므로 글보다 먼저 만들어진다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PostImage extends AbstractEntity {
    @ManyToOne
    private Member uploader;

    @ManyToOne
    private @Nullable Post post;

    @NaturalId
    private String objectKey;

    private String url;
    private PostImageStatus status;

    public static PostImage prepare(Member uploader, String objectKey, String url) {
        Assert.hasText(objectKey, "이미지 이름은 필수입니다");
        Assert.hasText(url, "이미지 주소는 필수입니다");

        PostImage image = new PostImage();
        image.uploader = Objects.requireNonNull(uploader);
        image.objectKey = objectKey;
        image.url = url;
        image.status = PostImageStatus.PRESIGNED;

        return image;
    }

    /** 이미 붙어 있는 글에 다시 붙이는 것은 오류가 아니다. */
    public void attachTo(Post post, ContentImage image) {
        Assert.state(!post.isDeleted(), "지운 글에는 이미지를 붙일 수 없습니다");
        Assert.isTrue(objectKey.equals(image.objectKey()) && url.equals(image.url()), "올린 이미지와 이름이나 주소가 다릅니다");
        Assert.state(uploader.equals(post.getAuthor()), "자기가 올린 이미지만 글에 붙일 수 있습니다");
        Assert.state(!isAttached() || post.equals(this.post), "다른 글에 붙어 있는 이미지입니다");

        this.post = post;
        this.status = PostImageStatus.ATTACHED;
    }

    public void detach() {
        Assert.state(isAttached(), "글에 붙어 있지 않은 이미지입니다");

        this.post = null;
        this.status = PostImageStatus.ORPHANED;
    }

    public boolean isAttached() {
        return status == PostImageStatus.ATTACHED;
    }
}
