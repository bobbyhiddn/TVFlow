package tv.flow.home;

import android.graphics.Bitmap;
import java.io.FileOutputStream;
import java.util.Calendar;

/** Paints scenes to files from adb, without showing them on the TV: season hour seed file, repeated. */
class Render {
    public static void main(String[] a) throws Exception {
        for (int i = 0; i + 3 < a.length; i += 4) {
            long start = System.currentTimeMillis();
            Scene s = new Scene(1920, 1080, Long.parseLong(a[i + 2]), a[i], Float.parseFloat(a[i + 1]), Calendar.getInstance()).paint();
            try (FileOutputStream out = new FileOutputStream(a[i + 3])) {
                s.bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out);
            }
            System.out.println(a[i] + " " + a[i + 1] + ": " + (System.currentTimeMillis() - start) + " ms");
        }
    }
}
