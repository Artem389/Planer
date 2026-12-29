package com.example.planer.util;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.google.android.material.chip.Chip;

public final class UiUtils {
    private static final int[] CATEGORY_COLORS = {
            0xFFB85C3F, 0xFF2E7270, 0xFF7C5B8E, 0xFFA67C2E,
            0xFF567A48, 0xFF3E6F9D, 0xFFA45872, 0xFF6E6458
    };

    private UiUtils() {
    }

    public static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }

    public static int categoryColor(int colorIndex) {
        if (colorIndex < 0 || colorIndex >= CATEGORY_COLORS.length) colorIndex = 0;
        return CATEGORY_COLORS[colorIndex];
    }

    public static GradientDrawable circle(int color, int sizeDp, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        int size = dp(context, sizeDp);
        drawable.setSize(size, size);
        return drawable;
    }

    public static void setStrikeThrough(TextView view, boolean strike) {
        view.setPaintFlags(strike
                ? (view.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG)
                : (view.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG));
    }

    public static int toneColor(Context context, int tone) {
        int colorRes;
        switch (tone) {
            case TaskLogic.TONE_OVERDUE:
                colorRes = R.color.error;
                break;
            case TaskLogic.TONE_SUCCESS:
                colorRes = R.color.success;
                break;
            case TaskLogic.TONE_LATE:
                colorRes = R.color.warning;
                break;
            case TaskLogic.TONE_CANCELED:
                colorRes = R.color.muted;
                break;
            case TaskLogic.TONE_PROGRESS:
                colorRes = R.color.primary;
                break;
            default:
                colorRes = R.color.onSurfaceVariant;
        }
        return ContextCompat.getColor(context, colorRes);
    }

    public static void setVisible(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    public static void addCategoryHeader(LinearLayout parent, Category category) {
        if (parent == null || category == null) return;
        android.content.Context context = parent.getContext();
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 2));
        View dot = new View(context);
        dot.setBackground(circle(categoryColor(category.colorIndex), 7, context));
        header.addView(dot, new LinearLayout.LayoutParams(dp(context, 7), dp(context, 7)));
        TextView name = new TextView(context);
        name.setText(category.name == null ? "" : category.name.toUpperCase(DateUtils.RU));
        name.setTextAppearance(R.style.TextAppearance_Planer_Section);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nameParams.setMarginStart(dp(context, 6));
        header.addView(name, nameParams);
        parent.addView(header);
    }

    public static Chip createFilterChip(Context context, String text, boolean checkable, int colorIndex) {
        Chip chip = (Chip) android.view.LayoutInflater.from(context)
                .inflate(R.layout.chip_filter, null, false);
        chip.setText(text);
        chip.setCheckable(checkable);
        if (colorIndex >= 0) {
            chip.setChipIcon(circle(categoryColor(colorIndex), 12, context));
            chip.setChipIconVisible(true);
            chip.setChipIconSize(dp(context, 12));
        }
        return chip;
    }

    public static Chip createActionChip(Context context, String text, int iconRes) {
        Chip chip = (Chip) android.view.LayoutInflater.from(context)
                .inflate(R.layout.chip_filter, null, false);
        chip.setText(text);
        chip.setCheckable(false);
        chip.setChipIcon(ContextCompat.getDrawable(context, iconRes));
        chip.setChipIconVisible(true);
        chip.setChipIconSize(dp(context, 18));
        return chip;
    }
}
