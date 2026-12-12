package com.ramora.browser;

import android.content.Context;
import android.net.Uri;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.FrameLayout;

final class CropEditor extends FrameLayout {
    final VideoWallpaper preview;
    float x, y, zoom = 1;
    private float lastX, lastY;
    private final ScaleGestureDetector scale;
    CropEditor(Context context, Uri uri) {
        super(context);
        setClipChildren(true);
        preview = new VideoWallpaper(context, () -> {});
        addView(preview, new LayoutParams(-1, -1));
        preview.play(uri);
        scale = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector detector) {
                zoom = Math.max(1, Math.min(4, zoom * detector.getScaleFactor()));
                update(); return true;
            }
        });
    }
    private void update() { preview.setCrop(x, y, zoom); }
    @Override public boolean onTouchEvent(MotionEvent event) {
        scale.onTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) { lastX = event.getX(); lastY = event.getY(); }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE && !scale.isInProgress()) {
            x = Math.max(-1, Math.min(1, x + (event.getX() - lastX) / Math.max(1, getWidth()) * 2));
            y = Math.max(-1, Math.min(1, y + (event.getY() - lastY) / Math.max(1, getHeight()) * 2));
            update();
        }
        lastX = event.getX(); lastY = event.getY();
        return true;
    }
    @Override protected void onDetachedFromWindow() { preview.dispose(); super.onDetachedFromWindow(); }
}
