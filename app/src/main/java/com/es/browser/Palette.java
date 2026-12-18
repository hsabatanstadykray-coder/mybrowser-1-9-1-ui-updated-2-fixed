package com.es.browser;

import android.content.Context;

/** Resolved application palette. Values come from res/values/colors.xml so the
 *  runtime UI and the XML themes can never drift apart. */
public final class Palette {
    private Palette() {}

    public static int accent;
    public static int accentDark;
    public static int surface;
    public static int surfaceAlt;
    public static int surfaceHigh;
    public static int textPrimary;
    public static int textSecondary;
    public static int textMuted;
    public static int divider;
    public static int urlText;
    public static int urlHint;
    public static int urlBarBg;
    public static int primary;
    public static int primaryDark;
    public static int white;
    public static int danger;

    public static void init(Context context) {
        accent = context.getResources().getColor(R.color.accent);
        accentDark = context.getResources().getColor(R.color.accent_dark);
        surface = context.getResources().getColor(R.color.surface);
        surfaceAlt = context.getResources().getColor(R.color.surface_alt);
        surfaceHigh = context.getResources().getColor(R.color.surface_high);
        textPrimary = context.getResources().getColor(R.color.text_primary);
        textSecondary = context.getResources().getColor(R.color.text_secondary);
        textMuted = context.getResources().getColor(R.color.text_muted);
        divider = context.getResources().getColor(R.color.divider);
        urlText = context.getResources().getColor(R.color.url_text);
        urlHint = context.getResources().getColor(R.color.url_hint);
        urlBarBg = context.getResources().getColor(R.color.url_bar_bg);
        primary = context.getResources().getColor(R.color.primary);
        primaryDark = context.getResources().getColor(R.color.primary_dark);
        white = context.getResources().getColor(R.color.white);
        danger = context.getResources().getColor(R.color.danger);
    }

    /** Applies a translucent tint of the accent colour over the given alpha. */
    public static int accentOverlay(int alpha) {
        return (alpha << 24) | (accent & 0x00FFFFFF);
    }
}
