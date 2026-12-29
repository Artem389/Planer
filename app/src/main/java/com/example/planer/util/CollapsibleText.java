package com.example.planer.util;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Editable;
import android.text.Layout;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.style.LeadingMarginSpan;
import android.text.style.MetricAffectingSpan;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Разделитель "────────────" становится сворачиваемой секцией: текст до следующего
 * разделителя скрывается, сам разделитель получает стрелку. Свернутое состояние
 * не хранится в тексте и не попадает в rich-разметку.
 */
public final class CollapsibleText {
    private static final String ARROW_RIGHT = "▸ ";
    private static final String ARROW_DOWN = "▾ ";

    private CollapsibleText() {
    }

    public static void attach(EditText input) {
        final Set<Integer> collapsed = new HashSet<>();
        final int[] lastCount = {-1};
        final float[] downX = {0f};
        final float[] downY = {0f};
        final boolean[] separatorTap = {false};
        final boolean[] cancelled = {false};
        final int touchSlop = ViewConfiguration.get(input.getContext()).getScaledTouchSlop();

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                int count = separators(s).size();
                if (count != lastCount[0]) {
                    collapsed.clear();
                    lastCount[0] = count;
                }
                render(input, collapsed);
            }
        });

        input.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    separatorTap[0] = false;
                    cancelled[0] = false;
                    if (input.getSelectionStart() != input.getSelectionEnd()) return false;
                    int line = separatorLineAt(input, event.getX(), event.getY());
                    if (line < 0) return false;
                    separatorTap[0] = true;
                    downX[0] = event.getX();
                    downY[0] = event.getY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!separatorTap[0]) return false;
                    if (Math.abs(event.getX() - downX[0]) > touchSlop
                            || Math.abs(event.getY() - downY[0]) > touchSlop) {
                        cancelled[0] = true;
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!separatorTap[0]) return false;
                    if (!cancelled[0]) toggle(input, collapsed, event.getX(), event.getY());
                    separatorTap[0] = false;
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (!separatorTap[0]) return false;
                    separatorTap[0] = false;
                    return true;
                default:
                    return separatorTap[0];
            }
        });

        render(input, collapsed);
    }

    private static void toggle(EditText input, Set<Integer> collapsed, float x, float y) {
        Editable editable = input.getText();
        if (editable == null) return;
        int line = separatorLineAt(input, x, y);
        if (line < 0) return;
        List<LinePart> parts = separators(editable);
        int index = -1;
        for (int i = 0; i < parts.size(); i++) {
            if (parts.get(i).start == line) {
                index = i;
                break;
            }
        }
        if (index < 0) return;
        if (!collapsed.remove(index)) collapsed.add(index);
        int cursor = Math.min(parts.get(index).end, editable.length());
        input.setSelection(cursor);
        render(input, collapsed);
        Editable updated = input.getText();
        if (updated != null) {
            input.setText(updated, TextView.BufferType.EDITABLE);
            int end = Math.min(cursor, input.getText().length());
            input.setSelection(Math.min(cursor, end));
        }
    }

    private static int separatorLineAt(EditText input, float x, float y) {
        Editable editable = input.getText();
        Layout layout = input.getLayout();
        if (editable == null || layout == null) return -1;
        int yPixels = (int) (y + input.getScrollY());
        if (yPixels < 0 || yPixels > layout.getHeight()) return -1;
        int line = layout.getLineForVertical(yPixels);
        int offset = layout.getOffsetForHorizontal(line, x + input.getScrollX());
        int start = layout.getLineStart(line);
        int end = layout.getLineEnd(line);
        if (start < 0 || end > editable.length() || start > end) return -1;
        String text = editable.subSequence(start, end).toString().trim();
        return TextTools.SEPARATOR.equals(text) ? start : -1;
    }

    private static void render(EditText input, Set<Integer> collapsed) {
        Editable editable = input.getText();
        if (editable == null) return;
        removeOwnSpans(editable);
        List<LinePart> parts = separators(editable);
        int arrowMargin = Math.max(1, Math.round(input.getTextSize() * 0.8f));
        for (int i = 0; i < parts.size(); i++) {
            LinePart part = parts.get(i);
            boolean isCollapsed = collapsed.contains(i);
            editable.setSpan(new SeparatorArrowSpan(isCollapsed, arrowMargin),
                    part.start, part.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        for (Integer index : collapsed) {
            if (index == null || index < 0 || index >= parts.size()) continue;
            LinePart part = parts.get(index);
            int start = part.nextStart;
            int end = index + 1 < parts.size() ? parts.get(index + 1).start : editable.length();
            if (start >= end) continue;
            editable.setSpan(new HiddenTextSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        input.post(() -> {
            input.requestLayout();
            input.invalidate();
        });
    }

    private static void removeOwnSpans(Editable editable) {
        for (SeparatorArrowSpan span
                : editable.getSpans(0, editable.length(), SeparatorArrowSpan.class)) {
            editable.removeSpan(span);
        }
        for (HiddenTextSpan span
                : editable.getSpans(0, editable.length(), HiddenTextSpan.class)) {
            editable.removeSpan(span);
        }
    }

    private static List<LinePart> separators(CharSequence source) {
        List<LinePart> result = new ArrayList<>();
        String text = source.toString();
        int start = 0;
        while (start <= text.length()) {
            int newline = text.indexOf('\n', start);
            int end = newline < 0 ? text.length() : newline;
            String line = text.substring(start, end).trim();
            if (TextTools.SEPARATOR.equals(line)) {
                LinePart part = new LinePart();
                part.start = start;
                part.end = end;
                part.nextStart = newline < 0 ? text.length() : newline + 1;
                result.add(part);
            }
            if (newline < 0) break;
            start = newline + 1;
        }
        return result;
    }

    private static final class LinePart {
        int start;
        int end;
        int nextStart;
    }

    private static final class SeparatorArrowSpan implements LeadingMarginSpan {
        private final boolean collapsed;
        private final int marginPx;

        SeparatorArrowSpan(boolean collapsed, int marginPx) {
            this.collapsed = collapsed;
            this.marginPx = marginPx;
        }

        @Override
        public int getLeadingMargin(boolean first) {
            return first ? marginPx : 0;
        }

        @Override
        public void drawLeadingMargin(Canvas canvas, Paint paint, int x, int dir, int top,
                                      int baseline, int bottom, CharSequence text, int start,
                                      int end, boolean first, Layout layout) {
            if (!first) return;
            canvas.drawText(collapsed ? ARROW_RIGHT.trim() : ARROW_DOWN.trim(),
                    x, baseline, paint);
        }
    }

    private static final class HiddenTextSpan extends MetricAffectingSpan {
        @Override
        public void updateDrawState(TextPaint paint) {
            paint.setTextSize(0f);
        }

        @Override
        public void updateMeasureState(TextPaint paint) {
            paint.setTextSize(0f);
        }
    }

}
