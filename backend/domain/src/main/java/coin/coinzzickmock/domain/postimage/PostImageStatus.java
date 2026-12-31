package coin.coinzzickmock.domain.postimage;

public enum PostImageStatus {
    /** 올릴 주소를 준 상태. 실제로 올렸는지는 알 수 없다. */
    PRESIGNED,
    ATTACHED,
    ORPHANED
}
