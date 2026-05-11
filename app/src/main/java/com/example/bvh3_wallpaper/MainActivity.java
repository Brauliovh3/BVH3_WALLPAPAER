package com.example.bvh3_wallpaper;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class MainActivity extends AppCompatActivity {

    private static final int PERMISSION_REQUEST_CODE = 100;
    
    private static final String KEY_QUALITY = "videoQuality";
    private static final String KEY_BATTERY_SAVER = "batterySaver";
    private static final String KEY_ANTI_LAG = "antiLag";
    private static final String KEY_ICON_STYLE = "iconStyle";
    private static final String KEY_FPS = "videoFps";
    
    // Views
    private TextView pathTxt, statusTxt, fpsValueTxt, liveTxt, titleTxt, authorTxt;
    private MaterialSwitch switchAudio, switchMotion, switchBattery, switchAntiFlicker;
    private Slider sliderVolume, sliderSpeed, sliderQuality, sliderFps;
    private ImageView videoPreview;
    private SharedPreferences prefs;
    private ChipGroup chipGroupIcons;
    private View rgbBg, mikuOrb1, mikuOrb2, mikuOrb3;
    
    // Cards
    private MaterialCardView cardVideo, cardPerformance, cardFps, cardIcons;
    private Chip tabVideo, tabPerformance, tabFps, tabIcons;

    private final Handler animHandler = new Handler(Looper.getMainLooper());
    private int rgbColorIndex = 0;
    
    private final int[] mikuColors = {
        Color.parseColor("#1A0033"),
        Color.parseColor("#001A33"),
        Color.parseColor("#001A1A"),
        Color.parseColor("#33001A"),
        Color.parseColor("#1A0033")
    };

    private final ActivityResultLauncher<Intent> videoPickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri videoUri = result.getData().getData();
                    if (videoUri != null) {
                        saveVideoLocally(videoUri);
                    }
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(VideoWallpaperService.PREFS_NAME, MODE_PRIVATE);

        initViews();
        startRgbAnimation();
        startOrbsAnimation();
        startLiveAnimation();
        loadSettings();
        setupListeners();
        
        // Mostrar card de video por defecto
        showCard("video");
    }

    private void initViews() {
        titleTxt = findViewById(R.id.title_txt);
        authorTxt = findViewById(R.id.author_txt);
        fpsValueTxt = findViewById(R.id.fps_value_txt);
        liveTxt = findViewById(R.id.live_txt);
        videoPreview = findViewById(R.id.video_preview);
        rgbBg = findViewById(R.id.rgb_bg);
        mikuOrb1 = findViewById(R.id.miku_orb_1);
        mikuOrb2 = findViewById(R.id.miku_orb_2);
        mikuOrb3 = findViewById(R.id.miku_orb_3);
        
        switchAudio = findViewById(R.id.switch_audio);
        switchMotion = findViewById(R.id.switch_motion);
        switchBattery = findViewById(R.id.switch_battery);
        switchAntiFlicker = findViewById(R.id.switch_antiflicker);
        
        sliderVolume = findViewById(R.id.slider_volume);
        sliderSpeed = findViewById(R.id.slider_speed);
        sliderQuality = findViewById(R.id.slider_quality);
        sliderFps = findViewById(R.id.slider_fps);
        
        chipGroupIcons = findViewById(R.id.chip_group_icons);
        
        // Cards
        cardVideo = findViewById(R.id.preview_card);
        cardPerformance = findViewById(R.id.card_performance);
        cardFps = findViewById(R.id.card_fps);
        cardIcons = findViewById(R.id.card_icons);
        
        // Tabs
        tabVideo = findViewById(R.id.tab_video);
        tabPerformance = findViewById(R.id.tab_performance);
        tabFps = findViewById(R.id.tab_fps);
        tabIcons = findViewById(R.id.tab_icons);
        
        MaterialButton btnSelect = findViewById(R.id.btn_select_video);
        MaterialButton btnApply = findViewById(R.id.btn_set_wallpaper);
        
        btnSelect.setOnClickListener(v -> checkPermissionsAndPickVideo());
        btnApply.setOnClickListener(v -> applyWallpaper());
    }

    private void setupListeners() {
        // Menu tabs
        tabVideo.setOnClickListener(v -> showCard("video"));
        tabPerformance.setOnClickListener(v -> showCard("performance"));
        tabFps.setOnClickListener(v -> showCard("fps"));
        tabIcons.setOnClickListener(v -> showCard("icons"));
        
        switchAudio.setOnCheckedChangeListener((v, isChecked) -> {
            prefs.edit().putBoolean(VideoWallpaperService.VIDEO_AUDIO_KEY, isChecked).apply();
            updateStatus();
        });

        switchMotion.setOnCheckedChangeListener((v, isChecked) -> {
            prefs.edit().putBoolean(VideoWallpaperService.VIDEO_MOTION_KEY, isChecked).apply();
        });

        switchBattery.setOnCheckedChangeListener((v, isChecked) -> {
            prefs.edit().putBoolean(KEY_BATTERY_SAVER, isChecked).apply();
            applyOptimization();
            updateStatus();
        });

        switchAntiFlicker.setOnCheckedChangeListener((v, isChecked) -> {
            prefs.edit().putBoolean(KEY_ANTI_LAG, isChecked).apply();
            applyOptimization();
            updateStatus();
        });

        sliderVolume.addOnChangeListener((slider, value, fromUser) -> {
            prefs.edit().putFloat(VideoWallpaperService.VIDEO_VOLUME_KEY, value).apply();
        });

        sliderSpeed.addOnChangeListener((slider, value, fromUser) -> {
            prefs.edit().putFloat(VideoWallpaperService.VIDEO_SPEED_KEY, value).apply();
        });

        sliderQuality.addOnChangeListener((slider, value, fromUser) -> {
            prefs.edit().putInt(KEY_QUALITY, (int) value).apply();
            applyOptimization();
            updateStatus();
        });

        sliderFps.addOnChangeListener((slider, value, fromUser) -> {
            int fps = (int) value;
            prefs.edit().putInt(KEY_FPS, fps).apply();
            if (fpsValueTxt != null) fpsValueTxt.setText(fps + " FPS");
            updateStatus();
        });

        chipGroupIcons.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (!checkedIds.isEmpty()) {
                int checkedId = checkedIds.get(0);
                String style = "neon";
                if (checkedId == R.id.chip_glitch) style = "glitch";
                else if (checkedId == R.id.chip_retro) style = "retro";
                else if (checkedId == R.id.chip_matrix) style = "matrix";
                prefs.edit().putString(KEY_ICON_STYLE, style).apply();
                Toast.makeText(this, "ESTILO APLICADO: " + style.toUpperCase(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showCard(String cardName) {
        // Ocultar todas primero
        cardVideo.setVisibility(View.GONE);
        cardPerformance.setVisibility(View.GONE);
        cardFps.setVisibility(View.GONE);
        cardIcons.setVisibility(View.GONE);

        // Mostrar la seleccionada
        switch (cardName) {
            case "video":
                cardVideo.setVisibility(View.VISIBLE);
                break;
            case "performance":
                cardPerformance.setVisibility(View.VISIBLE);
                break;
            case "fps":
                cardFps.setVisibility(View.VISIBLE);
                break;
            case "icons":
                cardIcons.setVisibility(View.VISIBLE);
                break;
        }
    }

    private void checkPermissionsAndPickVideo() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
        videoPickerLauncher.launch(intent);
    }

    private void saveVideoLocally(Uri videoUri) {
        if (videoUri == null) return;

        // Otorgar permisos persistentes para que el servicio pueda acceder al video siempre
        try {
            getContentResolver().takePersistableUriPermission(videoUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException e) {
            e.printStackTrace();
        }

        // Guardar la URI en preferencias para el servicio
        prefs.edit().putString(VideoWallpaperService.VIDEO_PATH_KEY, videoUri.toString()).apply();
        
        if (pathTxt != null) {
            pathTxt.setText("RUTA: " + videoUri.getLastPathSegment());
        }

        // Generar miniatura en un hilo secundario para no bloquear la UI
        new Thread(() -> {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(this, videoUri);
                // Obtener el frame en el microsegundo 1 (primeros milisegundos)
                Bitmap bitmap = retriever.getFrameAtTime(1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                
                if (bitmap != null && videoPreview != null) {
                    runOnUiThread(() -> videoPreview.setImageBitmap(bitmap));
                }
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "ERROR EN VISTA PREVIA", Toast.LENGTH_SHORT).show());
            } finally {
                try { retriever.release(); } catch (Exception ignored) {}
            }
        }).start();

        Toast.makeText(this, "SISTEMA: VIDEO VINCULADO", Toast.LENGTH_SHORT).show();
    }

    private void applyWallpaper() {
        try {
            Intent intent = new Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
            intent.putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    new android.content.ComponentName(this, VideoWallpaperService.class));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "ERROR AL APLICAR FONDO", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadSettings() {
        // Cargar preferencias en la UI
        if (switchAudio != null) {
            switchAudio.setChecked(prefs.getBoolean(VideoWallpaperService.VIDEO_AUDIO_KEY, true));
        }
        
        if (sliderVolume != null) {
            sliderVolume.setValue(prefs.getFloat(VideoWallpaperService.VIDEO_VOLUME_KEY, 0.01f));
        }
        
        if (sliderSpeed != null) {
            sliderSpeed.setValue(prefs.getFloat(VideoWallpaperService.VIDEO_SPEED_KEY, 1.0f));
        }

        if (sliderQuality != null) {
            sliderQuality.setValue(prefs.getInt(KEY_QUALITY, 75));
        }

        if (sliderFps != null) {
            int fps = prefs.getInt(KEY_FPS, 30);
            sliderFps.setValue(fps);
            if (fpsValueTxt != null) fpsValueTxt.setText(fps + " FPS");
        }

        if (switchMotion != null) {
            switchMotion.setChecked(prefs.getBoolean(VideoWallpaperService.VIDEO_MOTION_KEY, false));
        }

        if (switchBattery != null) {
            switchBattery.setChecked(prefs.getBoolean(KEY_BATTERY_SAVER, false));
        }

        if (switchAntiFlicker != null) {
            switchAntiFlicker.setChecked(prefs.getBoolean(KEY_ANTI_LAG, false));
        }
        
        // Cargar miniatura si ya existe un video
        String savedPath = prefs.getString(VideoWallpaperService.VIDEO_PATH_KEY, null);
        if (savedPath != null) {
            try {
                Uri uri = Uri.parse(savedPath);
                if (pathTxt != null) pathTxt.setText("RUTA: " + uri.getLastPathSegment());
                // Re-generar miniatura
                saveVideoLocally(uri);
            } catch (Exception ignored) {}
        }

        updateStatus();
    }

    private void updateStatus() {
        if (statusTxt != null) statusTxt.setText("ESTADO: SISTEMA OPERATIVO");
    }

    private void applyOptimization() {
        // Refrescar configuración del motor de renderizado
    }

    private void startRgbAnimation() {
        ValueAnimator anim = ValueAnimator.ofFloat(0, 1);
        anim.setDuration(10000);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.addUpdateListener(animation -> {
            float fraction = animation.getAnimatedFraction();
            int color = (int) new android.animation.ArgbEvaluator().evaluate(fraction, 
                Color.parseColor("#0A0A1A"), Color.parseColor("#1A0033"));
            if (rgbBg != null) rgbBg.setBackgroundColor(color);
        });
        anim.start();
    }

    private void startOrbsAnimation() {
        // Lógica de flotación para mikuOrb1, 2 y 3
    }

    private void startLiveAnimation() {
        if (liveTxt != null) {
            liveTxt.setText("◉ TRANSMISIÓN EN VIVO");
        }
    }
}