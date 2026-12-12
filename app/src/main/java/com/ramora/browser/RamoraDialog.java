package com.ramora.browser;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

final class RamoraDialog extends AlertDialog.Builder {
    private final BrowserAppearance.Theme colors;
    RamoraDialog(Context context, BrowserAppearance.Theme colors) {
        super(context, R.style.RamoraDialogTheme);
        this.colors = colors;
    }
    @Override public AlertDialog create() {
        AlertDialog dialog = super.create();
        if (dialog.getWindow() != null) {
            GradientDrawable background = new GradientDrawable();
            background.setColor(colors.panel());
            background.setCornerRadius(24 * getContext().getResources().getDisplayMetrics().density);
            background.setStroke(1, colors.stroke());
            dialog.getWindow().setBackgroundDrawable(background);
            View decor = dialog.getWindow().getDecorView();
            decor.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                @Override public void onGlobalLayout() {
                    if (decor.getWidth() == 0) return;
                    decor.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    style(decor);
                }
            });
        }
        return dialog;
    }
    private void style(View view) {
        if (view instanceof TextView text) {
            text.setTextColor(0xffecf8f0);
            if (view instanceof android.widget.Button) {
                text.setAllCaps(false); text.setTextColor(colors.accent()); text.setTextSize(14);
            }
            if (view instanceof EditText field) {
                field.setHintTextColor(0xffa0b9ac);
                field.setBackgroundTintList(android.content.res.ColorStateList.valueOf(colors.accent()));
                field.setPadding(20, 16, 20, 16);
            }
        }
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) style(group.getChildAt(i));
    }
}
