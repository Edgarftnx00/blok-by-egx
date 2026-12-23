package com.egxgio.sinanuncios;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Sirve solo el APK de actualización guardado en caché, para que el
 * instalador de Android lo pueda abrir. Sin librerías externas.
 */
public class ApkProvider extends ContentProvider {
    static final String AUTHORITY = "com.egxgio.sinanuncios.fileprovider";

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        File f = new File(getContext().getCacheDir(), "NavBLOK.apk");
        if (!f.exists()) throw new FileNotFoundException("sin APK");
        return ParcelFileDescriptor.open(f,
                ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override public Cursor query(Uri uri, String[] p, String s,
                                  String[] a, String o) { return null; }
    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s,
                                 String[] a) { return 0; }
}
