package coin.coinzzickmock.domain.post;

public enum PostCategory {
    NOTICE,
    CHART_ANALYSIS,
    COIN_INFORMATION,
    CHAT;

    public boolean isNotice() {
        return this == NOTICE;
    }
}
