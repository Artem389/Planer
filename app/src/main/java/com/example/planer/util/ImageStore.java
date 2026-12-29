package com.example.planer.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/** Картинки страниц лежат в filesDir/page_images, в JSON хранится только имя файла. */
public final class ImageStore {
    private static final int MAX_SIDE = 1600;

    private ImageStore() {
    }

    public static String importImage(Context context, Uri uri) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Это не картинка");
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap bitmap;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(in, null, options);
        }
        if (bitmap == null) throw new IOException("Не удалось прочитать картинку");

        File dir = new File(context.getFilesDir(), "page_images");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Не удалось создать папку");
        String name = UUID.randomUUID().toString() + ".jpg";
        File file = new File(dir, name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)) {
                throw new IOException("Не удалось сохранить картинку");
            }
        } finally {
            bitmap.recycle();
        }
        return name;
    }

    public static Bitmap load(Context context, String name, int maxWidth) {
        File file = resolve(context, name);
        if (file == null || !file.exists()) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        int sample = 1;
        while (bounds.outWidth / sample > maxWidth) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }

    public static void delete(Context context, String name) {
        File file = resolve(context, name);
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private static File resolve(Context context, String name) {
        if (name == null || name.isEmpty()) return null;
        File file = new File(name);
        if (!file.getName().equals(name)) return null;
        return new File(new File(context.getFilesDir(), "page_images"), name);
    }
}
