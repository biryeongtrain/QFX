package kim.biryeong.minigamelib.camera.api;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class CameraClockTest {
    @Test void projectionAndMotionKeepTheSameAgeAcrossCuts() {
        for (int fov=1; fov<180; fov++) {
            for (long tick : new long[]{0, 1, 118, 119, 120, 23999, 24000, 12_345_678}) {
                long encoded = CameraEffects.encodedTime(tick, fov);
                float gpu = encoded / 24000f;
                assertEquals(fov, 181 + (int)Math.floor((gpu*24000f + 0.01f)/128f));
                assertEquals(fov, 181 + (int)Math.floor((gpu*24000f + 0.99f)/128f));
                long start = tick - 27;
                long stamp = Math.floorMod(start + (encoded-tick), 24000);
                assertEquals(27, Math.floorMod(encoded-stamp, 24000));
            }
        }
    }
}
