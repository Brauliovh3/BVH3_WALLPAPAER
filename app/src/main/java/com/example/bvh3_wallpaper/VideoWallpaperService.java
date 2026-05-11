package com.example.bvh3_wallpaper;

import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.media.PlaybackParams;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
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
    
    // Keys de optimización
    public static final String VIDEO_QUALITY_KEY = "videoQuality";
    public static final String VIDEO_FPS_KEY = "videoFps";
    public static final String VIDEO_BATTERY_KEY = "videoBattery";
    public static final String VIDEO_ANTILAG_KEY = "videoAntiLag";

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
        private boolean motionEnabled = false;
        
        // Variables de optimización
        private boolean batterySaver = false;
        private boolean antiLag = false;
        private int quality = 2;
        private int targetFps = 30;
        
        private Handler powerSaveHandler;
        private Runnable powerSaveRunnable;
        private boolean isPausedForBattery = false;
        
        // Control de FPS
        private Handler fpsHandler;
        private Runnable fpsRunnable;

        @Override
        public void onCreate(SurfaceHolder surfaceHolder) {
            super.onCreate(surfaceHolder);
            prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.registerOnSharedPreferenceChangeListener(this);
            
            sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            
            powerSaveHandler = new Handler(Looper.getMainLooper());
            fpsHandler = new Handler(Looper.getMainLooper());
            
            powerSaveRunnable = this::pauseForBatterySave;
            
            loadOptimizationSettings();
        }

        private void loadOptimizationSettings() {
            batterySaver = prefs.getBoolean(VIDEO_BATTERY_KEY, false);
            antiLag = prefs.getBoolean(VIDEO_ANTILAG_KEY, false);
            quality = prefs.getInt(VIDEO_QUALITY_KEY, 2);
            targetFps = prefs.getInt(VIDEO_FPS_KEY, 30);
            
            if (batterySaver) {
                targetFps = Math.min(targetFps, 20);
            }
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setSurface(holder.getSurface());
            
            configureMediaPlayer();
            updateVideo();
        }

        private void configureMediaPlayer() {
            if (mediaPlayer == null) return;
        }

        private void updateVideo() {
            String path = prefs.getString(VIDEO_PATH_KEY, null);
            boolean enableAudio = prefs.getBoolean(VIDEO_AUDIO_KEY, true);
            float volume = prefs.getFloat(VIDEO_VOLUME_KEY, 0.01f);
            float speed = prefs.getFloat(VIDEO_SPEED_KEY, 1.0f);
            motionEnabled = prefs.getBoolean(VIDEO_MOTION_KEY, false);
            
            loadOptimizationSettings();

            if (path != null && mediaPlayer != null) {
                try {
                    mediaPlayer.reset();
                    mediaPlayer.setDataSource(getApplicationContext(), Uri.parse(path));
                    mediaPlayer.setLooping(true);
                    
                    // Configurar volumen y velocidad una vez que el video esté listo
                    mediaPlayer.setOnPreparedListener(mp -> {
                        updateAudio();
                        updateSpeed();
                        mp.start();
                    });

                    // Usamos prepareAsync para evitar bloquear el hilo del sistema
                    mediaPlayer.prepareAsync();
                    
                    startFpsControl();
                    
                    if (batterySaver) {
                        scheduleBatteryPause();
                    }
                    
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
        
        private void updateAudio() {
            if (mediaPlayer == null) return;
            boolean enableAudio = prefs.getBoolean(VIDEO_AUDIO_KEY, true);
            float volume = prefs.getFloat(VIDEO_VOLUME_KEY, 0.01f);
            float finalVolume = (enableAudio && !batterySaver) ? volume : 0.0f;
            mediaPlayer.setVolume(finalVolume, finalVolume);
        }

        private void updateSpeed() {
            if (mediaPlayer == null || !mediaPlayer.isPlaying()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    float speed = prefs.getFloat(VIDEO_SPEED_KEY, 1.0f);
                    PlaybackParams params = mediaPlayer.getPlaybackParams();
                    params.setSpeed(speed);
                    mediaPlayer.setPlaybackParams(params);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }

        private void startFpsControl() {
            fpsHandler.removeCallbacks(fpsRunnable);
            
            final int frameDelay = 1000 / targetFps;
            
            fpsRunnable = new Runnable() {
                @Override
                public void run() {
                    if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                        fpsHandler.postDelayed(this, frameDelay);
                    }
                }
            };
            
            fpsHandler.post(fpsRunnable);
        }
        
        private void scheduleBatteryPause() {
            powerSaveHandler.postDelayed(powerSaveRunnable, 10000);
        }
        
        private void pauseForBatterySave() {
            if (batterySaver && mediaPlayer != null && mediaPlayer.isPlaying()) {
                isPausedForBattery = true;
                mediaPlayer.pause();
                
                powerSaveHandler.postDelayed(() -> {
                    if (batterySaver && mediaPlayer != null && isPausedForBattery) {
                        mediaPlayer.start();
                        isPausedForBattery = false;
                        scheduleBatteryPause();
                    }
                }, 5000);
            } else if (batterySaver) {
                scheduleBatteryPause();
            }
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            if (mediaPlayer != null) {
                if (visible) {
                    loadOptimizationSettings();
                    
                    if (batterySaver) {
                        scheduleBatteryPause();
                        return;
                    }
                    
                    // Refrescar audio al volver a ser visible
                    updateAudio();
                    mediaPlayer.start();
                    startFpsControl();
                    
                    if (motionEnabled && accelerometer != null) {
                        int sensorDelay = antiLag ? 
                            SensorManager.SENSOR_DELAY_UI : 
                            SensorManager.SENSOR_DELAY_GAME;
                        sensorManager.registerListener(this, accelerometer, sensorDelay);
                    }
                } else {
                    mediaPlayer.pause();
                    fpsHandler.removeCallbacks(fpsRunnable);
                    sensorManager.unregisterListener(this);
                    powerSaveHandler.removeCallbacks(powerSaveRunnable);
                }
            }
        }

        @Override
        public void onSensorChanged(SensorEvent event) {
            if (!motionEnabled) return;
            sensorX = event.values[0];
            sensorY = event.values[1];
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {}

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            super.onSurfaceDestroyed(holder);
            
            fpsHandler.removeCallbacks(fpsRunnable);
            powerSaveHandler.removeCallbacks(powerSaveRunnable);
            
            if (mediaPlayer != null) {
                mediaPlayer.release();
                mediaPlayer = null;
            }
            sensorManager.unregisterListener(this);
        }

        @Override
        public void onDestroy() {
            super.onDestroy();
            fpsHandler.removeCallbacks(fpsRunnable);
            powerSaveHandler.removeCallbacks(powerSaveRunnable);
            if (prefs != null) {
                prefs.unregisterOnSharedPreferenceChangeListener(this);
            }
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
            if (VIDEO_PATH_KEY.equals(key) || VIDEO_MOTION_KEY.equals(key) ||
                    VIDEO_QUALITY_KEY.equals(key) || VIDEO_FPS_KEY.equals(key) ||
                    VIDEO_BATTERY_KEY.equals(key) || VIDEO_ANTILAG_KEY.equals(key)) {
                updateVideo();
            } else if (VIDEO_AUDIO_KEY.equals(key) || VIDEO_VOLUME_KEY.equals(key)) {
                updateAudio();
            } else if (VIDEO_SPEED_KEY.equals(key)) {
                updateSpeed();
            }
        }
    }
}