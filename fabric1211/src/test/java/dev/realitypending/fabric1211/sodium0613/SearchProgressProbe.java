package dev.realitypending.fabric1211.sodium0613;

import dev.realitypending.core.*;
import java.util.Arrays;

/** Manual CPU microbenchmark, deliberately excluded from check/build. No GPU/driver cost is measured. */
public final class SearchProgressProbe {
    public static void main(String[] args) {
        short[] owners = new short[4096]; float[] thresholds = new float[4096], absent = new float[4096];
        for (int i = 0; i < 4096; i++) owners[i] = (short) i;
        Arrays.fill(thresholds, 12.5f); Arrays.fill(absent, -1);
        SearchLayout layout = SearchLayout.fixture(owners, thresholds, absent);
        SectionSearch[] sections = new SectionSearch[16];
        for (int i = 0; i < 16; i++) { sections[i] = new SectionSearch(i * 16, 0, 0); sections[i].adopt(layout, 0); }
        PlayerAnchor player = new PlayerAnchor(128, 24, 0);
        for (int i = 0; i < 200; i++) for (SectionSearch section : sections) section.advance(i, i + 1, player, AnimationSettings.DEFAULT);
        // Tiny positive simulation steps keep every block pending to measure the worst active-loop density.
        long[] samples = new long[200];
        for (int i = 0; i < samples.length; i++) {
            long start = System.nanoTime();
            for (SectionSearch section : sections) section.advance(i + 200, i + 201, player, AnimationSettings.DEFAULT);
            samples[i] = System.nanoTime() - start;
        }
        Arrays.sort(samples);
        System.out.printf("Actual SectionSearch, 65,536 pending blocks: median %.3f ms/update; p95 %.3f ms/update%n", samples[100] / 1e6, samples[190] / 1e6);
        System.out.printf("20 Hz integration: %.3f ms CPU/s at median; excludes GPU uploads/rendering, meshing, and path sampling%n", samples[100] / 1e6 * 20);
        System.out.println("Packed records: 16 bytes/drawable block; upper upload estimate at this density: 1 MiB/update, 20 MiB/s");
        System.out.println("Pending progress: two 16 KiB arrays/section, released after all encountered owners resolve; resolved/seen bits persist until unload");
        System.out.println("Checksum: " + sections[0].progress(0));
    }
}
