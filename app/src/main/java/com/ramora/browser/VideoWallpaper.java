package com.ramora.browser;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Surface;
import android.view.TextureView;
import java.io.IOException;
import java.util.Objects;

final class VideoWallpaper extends TextureView implements TextureView.SurfaceTextureListener {
    private final Runnable onError;
    private Uri source;
    private MediaPlayer player;
    private Surface surface;
    private boolean released;
    private float offsetX, offsetY, zoom = 1f;

    VideoWallpaper(Context context, Runnable onError) {
        super(context);
        this.onError = onError;
        setSurfaceTextureListener(this);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setVisibility(INVISIBLE);
    }

    void play(Uri uri) {
        if (Objects.equals(source, uri)) return;
        stopPlayer();
        source = uri;
        if (uri == null) {
            setVisibility(INVISIBLE);
            return;
        }
        setVisibility(VISIBLE);
        if (isAvailable()) prepare(getSurfaceTexture());
    }

    void dispose() {
        released = true;
        play(null);
    }

    void setCrop(float x, float y, float scale) {
        offsetX = Math.max(-1f, Math.min(1f, x));
        offsetY = Math.max(-1f, Math.min(1f, y));
        zoom = Math.max(1f, Math.min(2f, scale));
        if (player != null) crop(player);
    }

    private void prepare(SurfaceTexture texture) {
        if (released || source == null || texture == null || player != null) return;
        try {
            player = new MediaPlayer();
            surface = new Surface(texture);
            player.setSurface(surface);
            player.setDataSource(getContext(), source);
            player.setAudioAttributes(new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA).build());
            player.setVolume(0, 0);
            player.setLooping(true);
            player.setOnPreparedListener(ready -> {
                if (ready == player) {
                    crop(ready);
                    ready.start();
                }
            });
            player.setOnErrorListener((failed, what, extra) -> {
                if (failed == player) unavailable();
                return true;
            });
            player.prepareAsync();
        } catch (IOException | RuntimeException error) {
            unavailable();
        }
    }

    private void unavailable() {
        source = null;
        stopPlayer();
        setVisibility(INVISIBLE);
        onError.run();
    }

    private void stopPlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
        if (surface != null) {
            surface.release();
            surface = null;
        }
    }

    private void crop(MediaPlayer ready) {
        if (ready.getVideoWidth() == 0 || ready.getVideoHeight() == 0
                || getWidth() == 0 || getHeight() == 0) return;
        float videoRatio = (float) ready.getVideoWidth() / ready.getVideoHeight();
        float viewRatio = (float) getWidth() / getHeight();
        Matrix matrix = new Matrix();
        float sx = Math.max(1f, videoRatio / viewRatio) * zoom;
        float sy = Math.max(1f, viewRatio / videoRatio) * zoom;
        matrix.setScale(sx, sy, getWidth() / 2f, getHeight() / 2f);
        matrix.postTranslate(offsetX * (sx - 1f) * getWidth() / 2f,
                offsetY * (sy - 1f) * getHeight() / 2f);
        setTransform(matrix);
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
        prepare(texture);
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
        if (player != null) crop(player);
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        stopPlayer();
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture texture) {}
}
