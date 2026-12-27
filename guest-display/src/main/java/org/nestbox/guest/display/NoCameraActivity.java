package org.nestbox.guest.display;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Answers an app that wants a photo or a video taken. The guest has no
 * camera: the app hears that the user cancelled, which it can handle, and
 * the user reads why.
 */
public class NoCameraActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Toast.makeText(getApplicationContext(), "This virtual phone has no camera", Toast.LENGTH_LONG).show();
        setResult(RESULT_CANCELED);
        finish();
    }
}
