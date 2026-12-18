package com.es.browser;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small helpers that keep every screen and dialog visually identical. */
public final class UiKit {

    private UiKit() {}

    public static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density);
    }

    /** Rounded surface used by dialog inputs, list rows and badges. */
    public static GradientDrawable rounded(int color, float radiusDp, Context context, int strokeColor) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radiusDp));
        if (strokeColor != 0) shape.setStroke(dp(context, 1), strokeColor);
        return shape;
    }

    /** A drawer row: pictogram, label and optional trailing status badge. */
    public static View drawerRow(Context context, int iconRes, String label, String status) {
        return drawerRow(context, iconRes, label, status, false);
    }

    /** The same row, dimmed when the item behind it is switched off. */
    public static View drawerRow(Context context, int iconRes, String label, String status, boolean dimmed) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 12), dp(context, 9), dp(context, 14), dp(context, 9));
        row.setBackgroundResource(R.drawable.drawer_item_selector);
        row.setMinimumHeight(dp(context, 48));

        ImageView icon = new ImageView(context);
        icon.setImageResource(iconRes);
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(context, 21), dp(context, 21)));
        row.addView(icon);

        TextView text = new TextView(context);
        text.setText(label);
        text.setTextColor(dimmed ? Palette.textMuted : Palette.textPrimary);
        text.setTextSize(15);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        textParams.setMargins(dp(context, 12), 0, dp(context, 8), 0);
        row.addView(text, textParams);

        if (!TextUtils.isEmpty(status)) {
            TextView badge = new TextView(context);
            badge.setText(status);
            badge.setTextColor(dimmed ? Palette.textMuted : Palette.accent);
            badge.setTextSize(12);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(dp(context, 9), dp(context, 3), dp(context, 9), dp(context, 3));
            badge.setBackground(rounded(Palette.accentOverlay(38), 12, context, 0));
            row.addView(badge);
        }
        return row;
    }

    /** A section divider inside the drawer. */
    public static View sectionHeader(Context context, String title) {
        TextView section = new TextView(context);
        section.setText(title);
        section.setTextColor(Palette.accent);
        section.setTextSize(12);
        section.setTypeface(null, Typeface.BOLD);
        section.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        section.setPadding(dp(context, 18), dp(context, 12), dp(context, 18), dp(context, 4));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 32));
        section.setLayoutParams(params);
        return section;
    }
}
