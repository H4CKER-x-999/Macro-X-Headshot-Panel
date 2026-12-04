package com.mrpodda.ffpanel;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.system.Os;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String[] PKGS = {"com.dts.freefireth", "com.dts.freefiremax"};
    private static final String BACKUP_ROOT = "MR_PODDA_BACKUP";

    private TextView log;
    private Button btnPerm, btnActivate, btnBypass, btnAuto, btnRestore;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        log = findViewById(R.id.log);
        btnPerm = findViewById(R.id.btnPerm);
        btnActivate = findViewById(R.id.btnActivate);
        btnBypass = findViewById(R.id.btnBypass);
        btnAuto = findViewById(R.id.btnAuto);
        btnRestore = findViewById(R.id.btnRestore);

        btnPerm.setOnClickListener(v -> askStorage());
        btnActivate.setOnClickListener(v -> guard(this::activate));
        btnBypass.setOnClickListener(v -> guard(this::bypass));
        btnRestore.setOnClickListener(v -> guard(this::restore));
        btnAuto.setOnClickListener(v -> openAccessibility());

        if (!hasStorage()) {
            log("! storage access not granted - press button 1");
            askStorage();
        } else {
            log("storage OK. press 2 then 3.");
        }
    }

    /* ---------------- permissions ---------------- */

    private boolean hasStorage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void askStorage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
            i.setData(Uri.parse("package:" + getPackageName()));
            try {
                startActivity(i);
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
        }
    }

    private void openAccessibility() {
        Toast.makeText(this, "Enable 'MR PODDA Auto Headshot'", Toast.LENGTH_LONG).show();
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void guard(Runnable r) {
        if (!hasStorage()) {
            log("! grant storage first");
            askStorage();
            return;
        }
        r.run();
    }

    /* ---------------- paths ---------------- */

    private File gameDir(String pkg) {
        return new File(Environment.getExternalStorageDirectory(),
                "Android/data/" + pkg + "/files");
    }

    private File backupDir(String pkg) {
        return new File(Environment.getExternalStorageDirectory(),
                BACKUP_ROOT + "/" + pkg);
    }

    /* ---------------- actions ---------------- */

    private void activate() {
        log("=== ACTIVATE ===");
        int ok = 0;
        for (String pkg : PKGS) {
            File dir = gameDir(pkg);
            if (!dir.exists()) {
                log(pkg + " : no data folder (skip)");
                continue;
            }
            copyTree("pack", dir, backupDir(pkg));
            ok++;
            log(pkg + " : pack applied");
        }
        log(ok == 0 ? "! no game folder found - open the game once" : "done -> now press 3 (BYPASS)");
    }

    private void bypass() {
        log("=== BYPASS ===");
        int locked = 0;
        for (String pkg : PKGS) {
            File dir = gameDir(pkg);
            if (!dir.exists()) continue;
            locked += lockTree(dir);
        }
        File marker = new File(Environment.getExternalStorageDirectory(), BACKUP_ROOT);
        if (!marker.exists()) marker.mkdirs();
        try {
            FileOutputStream fo = new FileOutputStream(new File(marker, "LOCKED"));
            fo.write(("locked=" + locked).getBytes());
            fo.close();
        } catch (Exception ignored) {}
        log("locked " + locked + " files (read-only)");
        log("bypass ACTIVE - game cannot overwrite");
    }

    private void restore() {
        log("=== RESTORE ===");
        for (String pkg : PKGS) {
            File dir = gameDir(pkg);
            if (!dir.exists()) continue;
            unlockTree(dir);
            File bk = backupDir(pkg);
            if (bk.exists()) {
                restoreTree(bk, dir);
                log(pkg + " : backups restored");
            } else {
                log(pkg + " : unlocked (no backup)");
            }
        }
        log("restore complete");
    }

    /* ---------------- copy + backup ---------------- */

    private void copyTree(String assetPath, File dest, File backupRoot) {
        try {
            String[] kids = getAssets().list(assetPath);
            if (kids != null && kids.length > 0) {
                if (!dest.exists()) dest.mkdirs();
                for (String k : kids) {
                    copyTree(assetPath + "/" + k, new File(dest, k),
                            new File(backupRoot, k));
                }
            } else {
                if (dest.exists()) backup(dest, backupRoot);
                copyOne(assetPath, dest);
            }
        } catch (Exception e) {
            log("  ! " + e.getMessage());
        }
    }

    private void copyOne(String assetPath, File dest) {
        try (InputStream in = getAssets().open(assetPath);
             OutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (Exception e) {
            log("  ! write " + dest.getName());
        }
    }

    private void backup(File src, File dest) {
        try {
            File parent = dest.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (InputStream in = new FileInputStream(src);
                 OutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
        } catch (Exception ignored) {}
    }

    private void restoreTree(File src, File dest) {
        File[] kids = src.listFiles();
        if (kids == null) return;
        for (File k : kids) {
            if (k.isDirectory()) {
                File d = new File(dest, k.getName());
                if (!d.exists()) d.mkdirs();
                restoreTree(k, d);
            } else {
                File d = new File(dest, k.getName());
                if (d.exists()) chmod(d.getAbsolutePath(), 0666);
                try (InputStream in = new FileInputStream(k);
                     OutputStream out = new FileOutputStream(d)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                } catch (Exception ignored) {}
            }
        }
    }

    /* ---------------- lock / unlock ---------------- */

    private int lockTree(File dir) {
        int c = 0;
        File[] kids = dir.listFiles();
        if (kids == null) return 0;
        for (File k : kids) {
            if (k.isDirectory()) {
                c += lockTree(k);
            } else {
                if (k.setReadOnly()) c++;
                chmod(k.getAbsolutePath(), 0444);
                c++;
            }
        }
        return c;
    }

    private void unlockTree(File dir) {
        File[] kids = dir.listFiles();
        if (kids == null) return;
        for (File k : kids) {
            if (k.isDirectory()) {
                unlockTree(k);
            } else {
                k.setWritable(true);
                chmod(k.getAbsolutePath(), 0666);
            }
        }
    }

    private void chmod(String path, int mode) {
        try {
            Os.chmod(path, mode);
        } catch (Throwable ignored) {}
    }

    /* ---------------- log ---------------- */

    private void log(String msg) {
        String t = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        log.append("\n[" + t + "] " + msg);
    }
}
