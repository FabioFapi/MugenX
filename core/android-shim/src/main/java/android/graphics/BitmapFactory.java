package android.graphics;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

public class BitmapFactory {
    public static Bitmap decodeStream(InputStream is) {
        try {
            BufferedImage image = ImageIO.read(is);
            return image == null ? null : new Bitmap(image);
        } catch (IOException e) {
            return null;
        }
    }

    public static Bitmap decodeByteArray(byte[] data, int offset, int length) {
        return decodeStream(new ByteArrayInputStream(data, offset, length));
    }
}
