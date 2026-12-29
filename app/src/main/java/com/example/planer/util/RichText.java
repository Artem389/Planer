package com.example.planer.util;

import android.text.Html;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;

/**
 * Оформленный текст хранится в обычном строковом поле с префиксом rt: и HTML.
 * Старые значения без префикса остаются обычным текстом.
 */
public final class RichText {
    private static final String PREFIX = "rt:";

    private RichText() {
    }

    public static boolean isRich(CharSequence value) {
        return value != null && value.toString().startsWith(PREFIX);
    }

    public static CharSequence fromStored(CharSequence stored) {
        if (stored == null) return "";
        String value = stored.toString();
        if (!value.startsWith(PREFIX)) return value;
        try {
            return Html.fromHtml(value.substring(PREFIX.length()), Html.FROM_HTML_MODE_LEGACY);
        } catch (Exception e) {
            return value.substring(PREFIX.length());
        }
    }

    public static String toStored(CharSequence text) {
        if (text == null) return "";
        if (text instanceof Spanned && hasFormatting((Spanned) text)) {
            return PREFIX + Html.toHtml((Spanned) text, Html.TO_HTML_PARAGRAPH_LINES_CONSECUTIVE);
        }
        return text.toString();
    }

    public static String toPlain(CharSequence stored) {
        if (stored == null) return "";
        return isRich(stored) ? fromStored(stored).toString() : stored.toString();
    }

    public static boolean hasFormatting(Spanned text) {
        if (text == null) return false;
        return text.getSpans(0, text.length(), StyleSpan.class).length > 0
                || text.getSpans(0, text.length(), RelativeSizeSpan.class).length > 0
                || text.getSpans(0, text.length(), UnderlineSpan.class).length > 0
                || text.getSpans(0, text.length(), StrikethroughSpan.class).length > 0
                || text.getSpans(0, text.length(), ForegroundColorSpan.class).length > 0
                || text.getSpans(0, text.length(), BackgroundColorSpan.class).length > 0;
    }
}
