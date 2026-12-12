package com.ramora.browser;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class LineIcon extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String glyph;
    private final int size;

    LineIcon(Context context, String glyph, int color, int size) {
        super(context);
        this.glyph = glyph;
        this.size = Math.round(size * getResources().getDisplayMetrics().density);
        paint.setColor(color);
        paint.setStrokeWidth(1.65f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.translate((getWidth() - size) / 2f, (getHeight() - size) / 2f);
        canvas.scale(size / 24f, size / 24f);
        switch (glyph) {
            case "logo":
                Path logo = new Path();
                logo.moveTo(3, 17);
                logo.cubicTo(5, 9, 8, 6, 11, 7);
                logo.cubicTo(14, 8, 11, 14, 15, 14);
                logo.cubicTo(17, 14, 19, 11, 21, 6);
                paint.setStrokeWidth(2.55f);
                canvas.drawPath(logo, paint);
                break;
            case "search":
                canvas.drawCircle(10.5f, 10.5f, 5.5f, paint);
                line(canvas, 15, 15, 20, 20);
                break;
            case "arrow":
                path(canvas, 5, 12, 19, 12, 13, 6);
                line(canvas, 19, 12, 13, 18);
                break;
            case "back":
                path(canvas, 19, 12, 5, 12, 11, 6);
                line(canvas, 5, 12, 11, 18);
                break;
            case "home":
                path(canvas, 3, 10, 12, 3, 21, 10, 19, 10, 19, 20, 14, 20,
                        14, 14, 10, 14, 10, 20, 5, 20, 5, 10, 3, 10);
                break;
            case "ai":
                path(canvas, 11, 3, 13, 9, 19, 11, 13, 13, 11, 19, 9, 13, 3, 11, 9, 9, 11, 3);
                line(canvas, 18, 17, 22, 17);
                line(canvas, 20, 15, 20, 19);
                break;
            case "video":
                canvas.drawRoundRect(3, 5, 21, 19, 3, 3, paint);
                path(canvas, 10, 9, 15, 12, 10, 15, 10, 9);
                break;
            case "chip":
                canvas.drawRoundRect(6, 6, 18, 18, 2, 2, paint);
                canvas.drawRoundRect(9, 9, 15, 15, 1, 1, paint);
                for (int position : new int[]{9, 15}) {
                    line(canvas, position, 3, position, 6);
                    line(canvas, position, 18, position, 21);
                    line(canvas, 3, position, 6, position);
                    line(canvas, 18, position, 21, position);
                }
                break;
            case "profile":
                canvas.drawCircle(12, 12, 9.5f, paint);
                canvas.drawCircle(12, 9, 2.7f, paint);
                canvas.drawArc(6.5f, 13, 17.5f, 21, 190, 160, false, paint);
                break;
            case "shield":
                path(canvas, 12, 3, 20, 6, 20, 12, 18, 17, 12, 21, 6, 17, 4, 12, 4, 6, 12, 3);
                path(canvas, 8, 12, 11, 15, 16, 9);
                break;
            case "history":
                canvas.drawCircle(12, 12, 8.5f, paint);
                path(canvas, 12, 7, 12, 12, 15, 14);
                break;
            case "note":
                path(canvas, 6, 3, 15, 3, 19, 7, 19, 21, 6, 21, 6, 3);
                path(canvas, 15, 3, 15, 7, 19, 7);
                line(canvas, 9, 12, 16, 12);
                line(canvas, 9, 16, 15, 16);
                break;
            case "trash":
                line(canvas, 4, 6, 20, 6);
                path(canvas, 9, 6, 9, 3, 15, 3, 15, 6);
                path(canvas, 6, 6, 7, 21, 17, 21, 18, 6);
                line(canvas, 10, 10, 10, 17);
                line(canvas, 14, 10, 14, 17);
                break;
            case "tools":
                canvas.drawRoundRect(5, 3, 19, 21, 2, 2, paint);
                line(canvas, 8, 8, 16, 8);
                for (int x : new int[]{9, 15}) {
                    for (int y : new int[]{12, 17}) canvas.drawCircle(x, y, .65f, paint);
                }
                break;
            case "convert":
                path(canvas, 4, 8, 20, 8, 16, 4);
                path(canvas, 20, 16, 4, 16, 8, 20);
                break;
            case "copy":
                canvas.drawRoundRect(7, 7, 20, 21, 2, 2, paint);
                path(canvas, 16, 4, 4, 4, 4, 17);
                break;
            case "tabs":
                canvas.drawRoundRect(4, 8, 16, 20, 2, 2, paint);
                path(canvas, 9, 4, 20, 4, 20, 15);
                break;
            case "plus":
                line(canvas, 5, 12, 19, 12);
                line(canvas, 12, 5, 12, 19);
                break;
            case "close":
                line(canvas, 6, 6, 18, 18);
                line(canvas, 18, 6, 6, 18);
                break;
            case "refresh":
                canvas.drawArc(4, 4, 20, 20, 0, 305, false, paint);
                path(canvas, 15, 9, 20, 9, 20, 4);
                break;
            case "menu":
                for (int point : new int[]{5, 12, 19}) canvas.drawCircle(point, 12, 0.5f, paint);
                break;
            case "globe":
                canvas.drawCircle(12, 12, 8, paint);
                canvas.drawOval(8, 4, 16, 20, paint);
                line(canvas, 4, 12, 20, 12);
                break;
            default:
                path(canvas, 9, 5, 16, 12, 9, 19);
        }
    }

    private void line(Canvas canvas, float x1, float y1, float x2, float y2) {
        canvas.drawLine(x1, y1, x2, y2, paint);
    }

    private void path(Canvas canvas, float... coordinates) {
        Path path = new Path();
        path.moveTo(coordinates[0], coordinates[1]);
        for (int i = 2; i < coordinates.length; i += 2) {
            path.lineTo(coordinates[i], coordinates[i + 1]);
        }
        canvas.drawPath(path, paint);
    }
}
