package com.example.shelfrect;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.shelfrect.rect.ShelfRect;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Экран-раскадровка: показывает фото на каждом этапе обработки. */
public class StepsActivity extends Activity {

    private static final int REQ_PICK = 1001;
    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final List<Bitmap> shown = new ArrayList<>();
    private LinearLayout container;
    private TextView tvInfo;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.steps);
        container = findViewById(R.id.container);
        tvInfo = findViewById(R.id.tvInfo);
        findViewById(R.id.btnPick).setOnClickListener(v -> pick());

        String dbg = getIntent() != null ? getIntent().getStringExtra("image_path") : null;
        if (dbg != null && dbg.length() > 0) {
            tvInfo.setText("Обработка…");
            pool.execute(() -> processFile(dbg));
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String dbg = intent != null ? intent.getStringExtra("image_path") : null;
        if (dbg != null && dbg.length() > 0) {
            tvInfo.setText("Обработка…");
            pool.execute(() -> processFile(dbg));
        }
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "Фото полки"), REQ_PICK);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        final Uri uri = data.getData();
        tvInfo.setText("Обработка…");
        pool.execute(() -> process(uri));
    }

    private void process(Uri uri) {
        Bitmap src = null;
        try {
            src = load(uri);
        } catch (Exception ignored) {
            // ниже покажем сообщение
        }
        run(src);
    }

    private void processFile(String path) {
        Bitmap src = null;
        try {
            src = loadFile(path);
        } catch (Exception ignored) {
            // ниже покажем сообщение
        }
        run(src);
    }

    private void run(Bitmap src) {
        if (src == null) {
            ui(() -> tvInfo.setText("Не удалось открыть фото"));
            return;
        }
        int w = src.getWidth();
        int h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        src.recycle();

        List<ShelfRect.Step> steps = new ArrayList<>();
        long t0 = System.currentTimeMillis();
        ShelfRect.Result r = ShelfRect.rectify(px, w, h, 1400, steps);
        long dt = System.currentTimeMillis() - t0;
        ui(() -> show(steps, r, dt));
    }

    private void show(List<ShelfRect.Step> steps, ShelfRect.Result r, long dt) {
        for (Bitmap b : shown) {
            if (!b.isRecycled()) {
                b.recycle();
            }
        }
        shown.clear();
        container.removeAllViews();

        if (r.rails >= 2 && r.rmsDeg > 0) {
            tvInfo.setText(String.format(Locale.US,
                    "Кромок: %d · полос: %d · было %.2f° -> стало %.2f° · %d мс",
                    r.rails, r.cells, r.spreadDeg, r.rmsDeg, dt));
        } else {
            tvInfo.setText("Полки не найдены — показаны этапы до поиска прямых");
        }

        for (ShelfRect.Step s : steps) {
            addText(s.title);
            Bitmap bmp = Bitmap.createBitmap(s.argb, s.width, s.height, Bitmap.Config.ARGB_8888);
            shown.add(bmp);
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            iv.setAdjustViewBounds(true);
            iv.setPadding(0, 0, 0, 24);
            iv.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            container.addView(iv);
        }
    }

    private void addText(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(15);
        tv.setPadding(6, 18, 6, 6);
        container.addView(tv);
    }

    private void ui(Runnable r) {
        runOnUiThread(r);
    }

    private Bitmap loadFile(String path) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        int sample = 1;
        while (bounds.outWidth / sample > 1800 || bounds.outHeight / sample > 1800) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        return BitmapFactory.decodeFile(path, opts);
    }

    private Bitmap load(Uri uri) throws Exception {
        ContentResolver cr = getContentResolver();
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = cr.openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        int sample = 1;
        while (bounds.outWidth / sample > 1800 || bounds.outHeight / sample > 1800) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap bmp;
        try (InputStream in = cr.openInputStream(uri)) {
            bmp = BitmapFactory.decodeStream(in, null, opts);
        }
        if (bmp == null) {
            return null;
        }
        int rot = 0;
        try (InputStream in = cr.openInputStream(uri)) {
            ExifInterface ex = new ExifInterface(in);
            int ori = ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            if (ori == ExifInterface.ORIENTATION_ROTATE_90) {
                rot = 90;
            } else if (ori == ExifInterface.ORIENTATION_ROTATE_180) {
                rot = 180;
            } else if (ori == ExifInterface.ORIENTATION_ROTATE_270) {
                rot = 270;
            }
        } catch (Exception ignored) {
            // EXIF не обязателен
        }
        if (rot != 0) {
            Matrix m = new Matrix();
            m.postRotate(rot);
            Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
            if (rotated != bmp) {
                bmp.recycle();
            }
            bmp = rotated;
        }
        return bmp;
    }
}
