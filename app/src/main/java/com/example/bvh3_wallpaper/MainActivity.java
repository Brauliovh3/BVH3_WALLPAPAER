package com.example.bvh3_wallpaper;

import android.Manifest;
import android.animation.ArgbEvaluator;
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
import android.provider.MediaStore;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class MainActivity extends AppCompatActivity {

    private static final int PERMISSION_REQUEST_CODE = 100;
    private TextView pathTxt;
    private MaterialSwitch switchAudio, switchMotion;
    private Slider sliderVolume, sliderSpeed;
    private ImageView videoPreview;
    private SharedPreferences prefs;
    private TextView titleTxt;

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

        titleTxt = findViewById(R.id.title_txt);
        pathTxt = findViewById(R.id.path_txt);
        videoPreview = findViewById(R.id.video_preview);
        switchAudio = findViewById(R.id.switch_audio);
        switchMotion = findViewById(R.id.switch_motion);
        sliderVolume = findViewById(R.id.slider_volume);
        sliderSpeed = findViewById(R.id.slider_speed);
        
        MaterialButton btnSelect = findViewById(R.id.btn_select_video);
        MaterialButton btnApply = findViewById(R.id.btn_set_wallpaper);

        startRgbAnimation();
        loadSettings();

        btnSelect.setOnClickListener(v -> checkPermissionsAndPickVideo());

        switchAudio.setOnCheckedChangeListener((v, isChecked) -> prefs.edit().putBoolean(VideoWallpaperService.VIDEO_AUDIO_KEY, isChecked).apply());
        switchMotion.setOnCheckedChangeListener((v, isChecked) -> prefs.edit().putBoolean(VideoWallpaperService.VIDEO_MOTION_KEY, isChecked).apply());
        
        sliderVolume.addOnChangeListener((slider, value, fromUser) -> prefs.edit().putFloat(VideoWallpaperService.VIDEO_VOLUME_KEY, value).apply());
        sliderSpeed.addOnChangeListener((slider, value, fromUser) -> prefs.edit().putFloat(VideoWallpaperService.VIDEO_SPEED_KEY, value).apply());

        btnApply.setOnClickListener(v -> {
            if (prefs.getString(VideoWallpaperService.VIDEO_PATH_KEY, null) != null) {
                VideoWallpaperService.setWallpaper(this);
            } else {
                Toast.makeText(this, "Primero selecciona un video", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void loadSettings() {
        switchAudio.setChecked(prefs.getBoolean(VideoWallpaperService.VIDEO_AUDIO_KEY, true));
        switchMotion.setChecked(prefs.getBoolean(VideoWallpaperService.VIDEO_MOTION_KEY, false));
        sliderVolume.setValue(prefs.getFloat(VideoWallpaperService.VIDEO_VOLUME_KEY, 1.0f));
        sliderSpeed.setValue(prefs.getFloat(VideoWallpaperService.VIDEO_SPEED_KEY, 1.0f));

        String savedPath = prefs.getString(VideoWallpaperService.VIDEO_PATH_KEY, null);
        if (savedPath != null) {
            File file = new File(savedPath);
            pathTxt.setText("Video: " + file.getName());
            updatePreview(savedPath);
        }
    }

    private void updatePreview(String path) {
        try {
            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            retriever.setDataSource(path);
            Bitmap bitmap = retriever.getFrameAtTime(1000000); // Frame at 1 second
            if (bitmap != null) {
                videoPreview.setImageBitmap(bitmap);
                videoPreview.setAlpha(1.0f);
            }
            retriever.release();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void startRgbAnimation() {
        int[] colors = {Color.RED, Color.GREEN, Color.BLUE, Color.MAGENTA, Color.CYAN, Color.YELLOW, Color.RED};
        ValueAnimator colorAnim = ValueAnimator.ofInt(0, colors.length - 1);
        colorAnim.setDuration(5000);
        colorAnim.setRepeatCount(ValueAnimator.INFINITE);
        colorAnim.addUpdateListener(animation -> {
            float fraction = animation.getAnimatedFraction();
            int index = (int) (fraction * (colors.length - 1));
            float subFraction = (fraction * (colors.length - 1)) - index;
            
            int nextIndex = (index + 1) % colors.length;
            int color = (int) new ArgbEvaluator().evaluate(subFraction, colors[index], colors[nextIndex]);
            titleTxt.setTextColor(color);
        });
        colorAnim.start();
    }

    private void checkPermissionsAndPickVideo() {
        String perm = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 
            ? Manifest.permission.READ_MEDIA_VIDEO : Manifest.permission.READ_EXTERNAL_STORAGE;
        
        if (ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED) {
            pickVideo();
        } else {
            ActivityCompat.requestPermissions(this, new String[]{perm}, PERMISSION_REQUEST_CODE);
        }
    }

    private void pickVideo() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Video.Media.EXTERNAL_CONTENT_URI);
        videoPickerLauncher.launch(intent);
    }

    private void saveVideoLocally(Uri uri) {
        try {
            InputStream inputStream = getContentResolver().openInputStream(uri);
            File file = new File(getFilesDir(), "wallpaper.mp4");
            FileOutputStream outputStream = new FileOutputStream(file);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, read);
            }
            outputStream.flush();
            outputStream.close();
            inputStream.close();

            String path = file.getAbsolutePath();
            prefs.edit().putString(VideoWallpaperService.VIDEO_PATH_KEY, path).apply();
            pathTxt.setText("Video: " + file.getName());
            updatePreview(path);
            Toast.makeText(this, "Video cargado", Toast.LENGTH_SHORT).show();

        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Error al cargar", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            pickVideo();
        }
    }
}
