package com.xlantis.launcher;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends AppCompatActivity {

    // إعدادات سيرفر xlantis
    private static final String SERVER_IP = "182.18.197.16";
    private static final String SERVER_PORT = "9077";
    private static final String DISCORD_URL = "https://discord.xlt";
    // ضع هنا الرابط المباشر لملف المودات والسيارات بصيغة zip مستقبلا
    private static final String MODS_ZIP_URL = "https://example.com";

    private EditText etNickname;
    private TextView tvStatus;
    private ProgressBar progressBar;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etNickname = findViewById(R.id.etNickname);
        tvStatus = findViewById(R.id.tvStatus);
        progressBar = findViewById(R.id.progressBar);
        Button btnConnect = findViewById(R.id.btnConnect);
        Button btnDownloadMods = findViewById(R.id.btnDownloadMods);
        Button btnDiscord = findViewById(R.id.btnDiscord);

        prefs = getSharedPreferences("xlantis_prefs", MODE_PRIVATE);
        etNickname.setText(prefs.getString("nickname", ""));

        requestStoragePermission();

        btnConnect.setOnClickListener(v -> {
            String name = etNickname.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "المرجو كتابة اسم اللاعب أولا!", Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().putString("nickname", name).apply();
            saveSettingsAndLaunch(name);
        });

        btnDownloadMods.setOnClickListener(v -> {
            if (MODS_ZIP_URL.contains("example.com")) {
                Toast.makeText(this, "لم يتم وضع رابط المودات بعد في الكود!", Toast.LENGTH_LONG).show();
            } else {
                downloadAndExtractMods();
            }
        });

        btnDiscord.setOnClickListener(v -> {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(DISCORD_URL));
            startActivity(browserIntent);
        });
    }

    private void requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Exception e) {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                    startActivity(intent);
                }
            }
        }
    }

    private void saveSettingsAndLaunch(String nickname) {
        try {
            File sampDir = new File(Environment.getExternalStorageDirectory(), "GTA/SAMP");
            if (!sampDir.exists()) sampDir.mkdirs();

            File settingsFile = new File(sampDir, "settings.ini");
            String configContent = "[client]\n" +
                    "name = " + nickname + "\n" +
                    "host = " + SERVER_IP + "\n" +
                    "port = " + SERVER_PORT + "\n";

            FileWriter writer = new FileWriter(settingsFile);
            writer.write(configContent);
            writer.close();

            tvStatus.setText("تم حفظ الإعدادات! جاري تشغيل اللعبة...");

            String[] packages = {
                "com.rockstargames.gtasa",
                "ru.unisamp_mobile.game",
                "com.sampmobile.game"
            };

            boolean launched = false;
            for (String pkg : packages) {
                Intent launchIntent = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launchIntent != null) {
                    startActivity(launchIntent);
                    launched = true;
                    break;
                }
            }

            if (!launched) {
                Toast.makeText(this, "تم تجهيز الاتصال بـ " + SERVER_IP + ":" + SERVER_PORT + " (تأكد من تثبيت كلاينت SA-MP)", Toast.LENGTH_LONG).show();
            }

        } catch (Exception e) {
            tvStatus.setText("خطأ في الصلاحيات: " + e.getMessage());
        }
    }

    private void downloadAndExtractMods() {
        progressBar.setVisibility(View.VISIBLE);
        tvStatus.setText("جاري تحميل المودات والسيارات...");

        new Thread(() -> {
            try {
                URL url = new URL(MODS_ZIP_URL);
                HttpURLConnection connection = (HttpURLConnection) url.openConnection();
                connection.connect();

                int fileLength = connection.getContentLength();
                File destDir = new File(Environment.getExternalStorageDirectory(), "GTA");
                if (!destDir.exists()) destDir.mkdirs();
                File zipFile = new File(destDir, "mods_temp.zip");

                InputStream input = new BufferedInputStream(url.openStream());
                FileOutputStream output = new FileOutputStream(zipFile);

                byte[] data = new byte[4096];
                long total = 0;
                int count;
                while ((count = input.read(data)) != -1) {
                    total += count;
                    if (fileLength > 0) {
                        int progress = (int) (total * 100 / fileLength);
                        runOnUiThread(() -> progressBar.setProgress(progress));
                    }
                    output.write(data, 0, count);
                }
                output.flush();
                output.close();
                input.close();

                runOnUiThread(() -> tvStatus.setText("جاري فك الضغط عن الملفات..."));
                unzip(zipFile, destDir);
                zipFile.delete();

                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    tvStatus.setText("تم تثبيت جميع المودات بنجاح!");
                    Toast.makeText(this, "المودات جاهزة للعب!", Toast.LENGTH_SHORT).show();
                });

            } catch (Exception e) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    tvStatus.setText("فشل التحميل: تأكد من الرابط المباشر");
                });
            }
        }).start();
    }

    private void unzip(File zipFile, File targetDirectory) throws Exception {
        ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(zipFile)));
        ZipEntry ze;
        int count;
        byte[] buffer = new byte[8192];
        while ((ze = zis.getNextEntry()) != null) {
            File file = new File(targetDirectory, ze.getName());
            File dir = ze.isDirectory() ? file : file.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) throw new Exception("Failed to create directory");
            if (ze.isDirectory()) continue;
            FileOutputStream fout = new FileOutputStream(file);
            while ((count = zis.read(buffer)) != -1) fout.write(buffer, 0, count);
            fout.close();
        }
        zis.close();
    }
}
