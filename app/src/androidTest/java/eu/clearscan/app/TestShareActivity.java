package eu.clearscan.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import java.util.ArrayList;

/** Shares as many photos as the extra "count" says with the app in the extra "to", the way a gallery does. */
public class TestShareActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ArrayList<Uri> photos = new ArrayList<>();
        for (int i = 0; i < getIntent().getIntExtra("count", 1); i++) photos.add(Uri.parse("content://eu.clearscan.app.test.photos/" + i));
        Intent share = new Intent(photos.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE).setType("image/jpeg")
            .setPackage(getIntent().getStringExtra("to")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (photos.size() == 1) share.putExtra(Intent.EXTRA_STREAM, photos.get(0));
        else share.putParcelableArrayListExtra(Intent.EXTRA_STREAM, photos);
        ClipData clip = ClipData.newRawUri(null, photos.get(0));
        for (int i = 1; i < photos.size(); i++) clip.addItem(new ClipData.Item(photos.get(i)));
        share.setClipData(clip);
        startActivity(share);
        finish();
    }
}
