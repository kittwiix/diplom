import com.example.shelfrect.rect.ShelfRect;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Проверка ядра на компьютере + выгрузка раскадровки по шагам. */
public final class JavaRectTest {
    public static void main(String[] args) throws Exception {
        for (String path : args) {
            BufferedImage img = ImageIO.read(new File(path));
            int w = img.getWidth();
            int h = img.getHeight();
            int[] px = img.getRGB(0, 0, w, h, null, 0, w);

            List<ShelfRect.Step> steps = new ArrayList<>();
            long t0 = System.currentTimeMillis();
            ShelfRect.Result r = ShelfRect.rectify(px, w, h, 1600, steps);
            long dt = System.currentTimeMillis() - t0;

            String base = new File(path).getName().replace('.', '_');
            for (int i = 0; i < steps.size(); i++) {
                ShelfRect.Step s = steps.get(i);
                BufferedImage si = new BufferedImage(s.width, s.height, BufferedImage.TYPE_INT_RGB);
                si.setRGB(0, 0, s.width, s.height, s.argb, 0, s.width);
                ImageIO.write(si, "jpg", new File("step" + (i + 1) + "_" + base + ".jpg"));
            }

            System.out.printf("%-22s rails=%2d cells=%d spread=%5.1f rms=%5.2f ok=%-5s steps=%d %dx%d %dms%n",
                    new File(path).getName(), r.rails, r.cells, r.spreadDeg, r.rmsDeg,
                    String.valueOf(r.ok), steps.size(), r.width, r.height, dt);
        }
    }
}
