package coin.coinzzickmock.domain.shared;

/** 줄바꿈 없는 공백처럼 {@link String#strip()}이 남기는 공백까지 화면의 trim()과 같게 본다. */
public final class Whitespace {
    private static final char BYTE_ORDER_MARK = '\uFEFF';

    private Whitespace() {
    }

    public static String strip(String text) {
        int start = 0;
        int end = text.length();

        while (start < end && isWhitespace(text.charAt(start))) {
            start++;
        }

        while (end > start && isWhitespace(text.charAt(end - 1))) {
            end--;
        }

        return text.substring(start, end);
    }

    public static boolean isBlank(String text) {
        return strip(text).isEmpty();
    }

    private static boolean isWhitespace(char character) {
        return Character.isWhitespace(character) || Character.isSpaceChar(character) || character == BYTE_ORDER_MARK;
    }
}
