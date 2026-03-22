package com.example.bvh3_wallpaper;

import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Build;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;

import java.io.IOException;

public class VideoWallpaperService extends WallpaperService {

    public static final String PREFS_NAME = "VideoWallpaperPrefs";
    public static final String VIDEO_PATH_KEY = "videoPath";
    public static final String VIDEO_AUDIO_KEY = "videoAudio";
    public static final String VIDEO_VOLUME_KEY = "videoVolume";
    public static final String VIDEO_SPEED_KEY = "videoSpeed";
    public static final String VIDEO_MOTION_KEY = "videoMotion";
    public static final String VIDEO_SATURATION_KEY = "videoSat";
    public static final String VIDEO_CONTRAST_KEY = "videoContrast";

    @Override
    public Engine onCreateEngine() {
        return new VideoEngine();
    }

    public static void setWallpaper(Context context) {
        Intent intent = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
        intent.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                new ComponentName(context, VideoWallpaperService.class));
        context.startActivity(intent);
    }

    class VideoEngine extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener, SensorEventListener {
        private MediaPlayer mediaPlayer;
        private SharedPreferences prefs;
        private SensorManager sensorManager;
        private Sensor accelerometer;
        
        private float sensorX = 0, sensorY = 0;
        private float currentX = 0, currentY = 0;
        private boolean motionEnabled = false;

        @Override
        public void onCreate(SurfaceHolder surfaceHolder) {
            super.onCreate(surfaceHolder);
            prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.registerOnSharedPreferenceChangeListener(this);
            
            sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setSurface(holder.getSurface());
            updateVideo();
        }

        private void updateVideo() {
            String path = prefs.getString(VIDEO_PATH_KEY, null);
            boolean enableAudio = prefs.getBoolean(VIDEO_AUDIO_KEY, true);
            float volume = prefs.getFloat(VIDEO_VOLUME_KEY, 1.0f);
            float speed = prefs.getFloat(VIDEO_SPEED_KEY, 1.0f);
            motionEnabled = prefs.getBoolean(VIDEO_MOTION_KEY, false);

            if (path != null && mediaPlayer != null) {
                try {
                    mediaPlayer.reset();
                    mediaPlayer.setDataSource(path);
                    mediaPlayer.setLooping(true);
                    
                    float finalVolume = enableAudio ? volume : 0.0f;
                    mediaPlayer.setVolume(finalVolume, finalVolume);
                    
                    mediaPlayer.prepare();
                    
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        PlaybackParams params = mediaPlayer.getPlaybackParams();
                        params.setSpeed(speed);
                        mediaPlayer.setPlaybackParams(params);
                    }
                    
                    mediaPlayer.start();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            if (mediaPlayer != null) {
                if (visible) {
                    mediaPlayer.start();
                    if (motionEnabled && accelerometer != null) {
                        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
                    }
                } else {
                    mediaPlayer.pause();
                    sensorManager.unregisterListener(this);
                }
            }
        }

        @Override
        public void onSensorChanged(SensorEvent event) {
            if (!motionEnabled) return;
            
            // "Flip Motion" Simulation: We slightly offset the drawing if possible.
            // In a standard Video Surface, we can't offset the video without OpenGL.
            // However, we can use the sensor data to simulate a 'shake' or 'tilt' 
            // by adjusting how the surface is perceived if we were using a custom Canvas.
            // For now, let's focus on ensuring the background works on LockScreen.
            sensorX = event.values[0];
            sensorY = event.values[1];
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {}

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            super.onSurfaceDestroyed(holder);
            if (mediaPlayer != null) {
                mediaPlayer.release();
                mediaPlayer = null;
            }
            sensorManager.unregisterListener(this);
        }

        @Override
        public void onDestroy() {
            super.onDestroy();
            if (prefs != null) {
                prefs.unregisterOnSharedPreferenceChangeListener(this);
            }
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
            if (VIDEO_PATH_KEY.equals(key) || VIDEO_AUDIO_KEY.equals(key) || 
                VIDEO_VOLUME_KEY.equals(key) || VIDEO_SPEED_KEY.equals(key) || 
                VIDEO_MOTION_KEY.equals(key)) {
                updateVideo();
            }
        }
    }
}
