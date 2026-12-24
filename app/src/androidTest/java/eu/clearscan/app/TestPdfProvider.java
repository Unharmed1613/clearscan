package eu.clearscan.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * content://eu.clearscan.app.test.pdf/[file|pipe|endless|gone|noname]/[asset]: seekable, as a pipe, as one that never ends, not there any more, without a name.
 * Java, because the test package has no Kotlin library of its own outside the instrumented process.
 */
public class TestPdfProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String how = uri.getPathSegments().get(0);
        String name = uri.getLastPathSegment();
        if (how.equals("gone")) throw new FileNotFoundException("gone");
        if (how.equals("endless")) {
            // Ends when the reader is gone, or after half a minute if it never leaves.
            return openPipeHelper(uri, "application/pdf", null, null, (output, u, type, options, args) -> {
                try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(output)) {
                    for (int i = 0; i < 3000; i++) {
                        out.write(new byte[8192]);
                        Thread.sleep(10);
                    }
                } catch (IOException | InterruptedException ignored) {
                }
            });
        }
        if (how.equals("pipe")) {
            return openPipeHelper(uri, "application/pdf", null, null, (output, u, type, options, args) -> {
                try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(output)) {
                    copy(name, out);
                } catch (IOException ignored) {
                }
            });
        }
        File file = new File(getContext().getCacheDir(), name);
        try (OutputStream out = new FileOutputStream(file)) {
            copy(name, out);
        } catch (IOException e) {
            throw new FileNotFoundException(e.getMessage());
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    private void copy(String name, OutputStream out) throws IOException {
        try (InputStream in = getContext().getAssets().open(name)) {
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n > 0; n = in.read(buffer)) out.write(buffer, 0, n);
        }
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        if (uri.getPathSegments().get(0).equals("noname")) return null;
        MatrixCursor cursor = new MatrixCursor(new String[] {OpenableColumns.DISPLAY_NAME});
        cursor.addRow(new Object[] {uri.getLastPathSegment()});
        return cursor;
    }

    @Override public String getType(Uri uri) { return "application/pdf"; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }
}
