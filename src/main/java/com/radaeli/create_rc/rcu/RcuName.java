package com.radaeli.create_rc.rcu;

/** The name an owner gives an RCU: short, on one line, and empty for one without a name. Pure. */
public final class RcuName {
    public static final int MAX_LENGTH = 24;

    private RcuName() {
    }

    /** What is kept of {@code typed}: no control or formatting characters, single spaces, at most {@link #MAX_LENGTH}. */
    public static String clean(String typed) {
        return clean(typed, MAX_LENGTH);
    }

    /** {@link #clean(String)} for another text with the same rules, at most {@code maxLength} long. */
    public static String clean(String typed, int maxLength) {
        if (typed == null) {
            return "";
        }
        StringBuilder kept = new StringBuilder();
        for (int at = 0; at < typed.length(); ) {
            int point = typed.codePointAt(at);
            at += Character.charCount(point);
            if (Character.isWhitespace(point) || Character.isSpaceChar(point)) {
                if (!kept.isEmpty() && kept.charAt(kept.length() - 1) != ' ') {
                    kept.append(' ');
                }
            } else if (!Character.isISOControl(point) && point != '\u00a7'
                    && Character.getType(point) != Character.SURROGATE && Character.getType(point) != Character.FORMAT) {
                if (kept.length() + Character.charCount(point) > maxLength) {
                    break;
                }
                kept.appendCodePoint(point);
            }
        }
        return kept.toString().strip();
    }
}
