package com.reslan.ytone;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "Share" from any app on the phone: opens the link on the screen that is showing the browser, which may be the car's. */
public final class ShareActivity extends Activity {
    private static final Pattern LINK = Pattern.compile("https?://\\S+");

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        String text = getIntent().getStringExtra(Intent.EXTRA_TEXT);
        Matcher m = LINK.matcher(text == null ? "" : text);
        if (!m.find()) {
            Toast.makeText(this, R.string.no_link, Toast.LENGTH_SHORT).show();
        } else if (Browser.get().isShown()) {
            Browser.get().openLink(m.group());
            Toast.makeText(this, R.string.sent, Toast.LENGTH_SHORT).show();
        } else {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(m.group()), this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        finish();
    }
}
