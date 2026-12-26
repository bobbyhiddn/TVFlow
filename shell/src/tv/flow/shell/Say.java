package tv.flow.shell;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Shows a few words over whatever is playing, then they fade. Only your computer can ask for it: other apps lack the permission. */
public class Say extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent asked) {
        String words = asked.getStringExtra("words");
        if (words == null || words.trim().isEmpty()) return;
        words = words.trim();
        for (int i = 0; i < 2; i++) Toast.makeText(c.getApplicationContext(), words.substring(0, Math.min(120, words.length())), Toast.LENGTH_LONG).show();
    }
}
