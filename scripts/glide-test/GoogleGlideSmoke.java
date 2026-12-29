import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;
import java.lang.reflect.Method;

/** Draws one continuous QWERTY word on the 1080 x 2424, 420 dpi Pixel test emulator. */
public class GoogleGlideSmoke {
    private static int[] key(char letter) {
        String[] rows = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
        int[] left = {54, 108, 270};
        int[] centerY = {1735, 1904, 2070};
        for (int row = 0; row < rows.length; row++) {
            int col = rows[row].indexOf(letter);
            if (col >= 0) return new int[]{left[row] + col * 108, centerY[row]};
        }
        throw new IllegalArgumentException("Unknown test key " + letter);
    }

    public static void main(String[] args) throws Exception {
        String word = args[0];
        Class<?> input = Class.forName("android.hardware.input.InputManagerGlobal");
        Object manager = input.getMethod("getInstance").invoke(null);
        Method inject = input.getMethod("injectInputEvent", InputEvent.class, int.class);
        long down = SystemClock.uptimeMillis();
        int last = (word.length() - 1) * 8;
        for (int step = 0; step <= last; step++) {
            int[] from = key(word.charAt(step / 8));
            int[] to = key(word.charAt(Math.min(step / 8 + 1, word.length() - 1)));
            float fraction = (step % 8) / 8f;
            long time = down + step * 12L;
            long delay = time - SystemClock.uptimeMillis();
            if (delay > 0) SystemClock.sleep(delay);
            int action = step == 0 ? MotionEvent.ACTION_DOWN :
                step == last ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
            MotionEvent event = MotionEvent.obtain(down, time, action,
                from[0] + (to[0] - from[0]) * fraction, from[1] + (to[1] - from[1]) * fraction, 0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            if (!(Boolean) inject.invoke(manager, event, 2)) throw new IllegalStateException("Gesture rejected");
            event.recycle();
        }
    }
}
