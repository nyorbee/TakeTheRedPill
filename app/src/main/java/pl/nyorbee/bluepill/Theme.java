package pl.nyorbee.bluepill;

import android.graphics.Bitmap;
import android.graphics.Color;

/**
 * Motywy wzorowane na prawdziwych programach z czasów DOS-a (kolory z palety
 * trybu tekstowego CGA/EGA/VGA, monitory mono mają swoje fosforowe barwy),
 * dobieranie motywu do okładki (tabela kolor → motyw) oraz kolory napisów
 * dla dowolnego własnego tła.
 */
public final class Theme {
    public final String id;
    public final int bg, title, sub, accent, dim, border, btnFace, btnText, btnShadow;

    private Theme(String id, int... c) {
        this.id = id;
        bg = 0xFF000000 | c[0];
        title = 0xFF000000 | c[1];
        sub = 0xFF000000 | c[2];
        accent = 0xFF000000 | c[3];
        dim = 0xFF000000 | c[4];
        border = 0xFF000000 | c[5];
        btnFace = 0xFF000000 | c[6];
        btnText = 0xFF000000 | c[7];
        btnShadow = 0xFF000000 | c[8];
    }

    /** Ta sama kolejność co THEMES w index.html. */
    public static final Theme[] ALL = {
            //        id          tło       tytuł     podtytuł  akcent    przygasz. ramka     klawisz   napis kl. cień
            new Theme("nc",       0x0000AA, 0xFFFF55, 0x55FFFF, 0x55FFFF, 0x00AAAA, 0x55FFFF, 0x00AAAA, 0x000000, 0x000000), // Norton Commander
            new Theme("tp7",      0x0000AA, 0xFFFF55, 0xAAAAAA, 0xFFFFFF, 0x5555FF, 0xFFFFFF, 0xAAAAAA, 0x000000, 0x000000), // Turbo Pascal 7
            new Theme("edit",     0x0000AA, 0xFFFFFF, 0xAAAAAA, 0xAAAAAA, 0x5555FF, 0xAAAAAA, 0xAAAAAA, 0x000000, 0x000000), // MS-DOS Edit / QBasic
            new Theme("award",    0x0000AA, 0xFFFF55, 0xFFFFFF, 0xFF5555, 0xAAAAAA, 0xFFFFFF, 0xAA0000, 0xFFFFFF, 0x000000), // Award BIOS
            new Theme("ami",      0xAAAAAA, 0x0000AA, 0x000000, 0x0000AA, 0x555555, 0xFFFFFF, 0x0000AA, 0xFFFFFF, 0x555555), // AMI BIOS
            new Theme("tv",       0xAAAAAA, 0x000000, 0x555555, 0x00AA00, 0x555555, 0xFFFFFF, 0x00AA00, 0x000000, 0x000000), // Turbo Vision
            new Theme("tverr",    0xAA0000, 0xFFFFFF, 0xFFFF55, 0xFFFF55, 0x550000, 0xFFFFFF, 0x00AA00, 0x000000, 0x000000), // Turbo Vision – błąd
            new Theme("tvhelp",   0x00AAAA, 0x000000, 0x0000AA, 0xFFFF55, 0x005555, 0xFFFFFF, 0x0000AA, 0xFFFFFF, 0x005555), // Turbo Vision – pomoc
            new Theme("prompt",   0x000000, 0xFFFFFF, 0xAAAAAA, 0xAAAAAA, 0x555555, 0xAAAAAA, 0xAAAAAA, 0x000000, 0x555555), // wiersz poleceń DOS
            new Theme("mono",     0x000000, 0x55FF55, 0x00AA00, 0x55FF55, 0x005500, 0x00AA00, 0x00AA00, 0x000000, 0x005500), // monitor zielony
            new Theme("amber",    0x000000, 0xFFB000, 0xC08000, 0xFFB000, 0x553800, 0xC08000, 0xC08000, 0x000000, 0x553800), // monitor bursztynowy
            new Theme("bsod",     0x0000AA, 0xFFFFFF, 0xAAAAAA, 0xFFFFFF, 0x5555FF, 0xAAAAAA, 0xAAAAAA, 0x0000AA, 0x000000), // niebieski ekran Windows 9x
            // MS-DOS Shell 5/6 – schematy z DOSSHELL.INI (białe tło, kolorowe paski tytułu i przyciski)
            new Theme("hotpink",  0xFFFFFF, 0xAA00AA, 0x555555, 0xFF55FF, 0xAAAAAA, 0x000000, 0xAA00AA, 0xFFFFFF, 0x555555), // DOSSHELL Hot Pink
            new Theme("emerald",  0xFFFFFF, 0x00AA00, 0x555555, 0x00AA00, 0xAAAAAA, 0x000000, 0x00AA00, 0xFFFFFF, 0x555555), // DOSSHELL Emerald City
            new Theme("turq",     0x55FFFF, 0x000000, 0x0000AA, 0x5555FF, 0x00AAAA, 0x000000, 0xFFFFFF, 0x000000, 0x00AAAA), // DOSSHELL Turquoise
            new Theme("win31",    0xFFFFFF, 0x000080, 0x000000, 0x000080, 0xC0C0C0, 0x808080, 0xC0C0C0, 0x000000, 0x808080), // Windows 3.1
            // gry w 4 kolorach CGA
            new Theme("cga1",     0x000000, 0xFFFFFF, 0x55FFFF, 0xFF55FF, 0x55FFFF, 0x55FFFF, 0xFF55FF, 0x000000, 0x000000), // CGA paleta 1
            new Theme("cga0",     0x000000, 0xFFFF55, 0x55FF55, 0xFF5555, 0x55FF55, 0x55FF55, 0xFF5555, 0x000000, 0x000000), // CGA paleta 0
    };

    public static Theme byIndex(int i) {
        return ALL[Math.max(0, Math.min(ALL.length - 1, i))];
    }

    // ===================== własne tło: napisy dobrane do jasności =====================

    /** Własny kolor tła (koło, hex, kolor okładki): ciemne tło = napisy jak NC, jasne = ciemne napisy. */
    public static Theme forBg(int bg) {
        int rgb = bg & 0xFFFFFF;
        double l = 0.2126 * lin(Color.red(bg)) + 0.7152 * lin(Color.green(bg)) + 0.0722 * lin(Color.blue(bg));
        if (l > 0.30) return new Theme("autoL", rgb, 0x000000, 0x555555, 0x0000AA, 0xAAAAAA, 0x000000, 0x0000AA, 0xFFFFFF, 0x555555);
        return new Theme("autoD", rgb, 0xFFFF55, 0xAAAAAA, 0x55FFFF, 0xAAAAAA, 0xAAAAAA, 0xAAAAAA, 0x000000, 0x000000);
    }

    private static double lin(int c) {
        double v = c / 255.0;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    // ===================== paleta z okładki (tryb "Kolor z okładki") =====================

    /** Plama koloru okładki: średni kolor, jego najżywsza połowa i udział w obrazku. */
    private static final class Spot {
        int mean, rep;
        double share;

        Spot(int mean, int rep, double share) {
            this.mean = mean;
            this.rep = rep;
            this.share = share;
        }
    }

    /**
     * Cała paleta wyspy z kolorów okładki, każda część z innej plamy koloru:
     * tło – kolor, którego jest najwięcej; przyciski – druga duża plama (też biała czy czarna);
     * pasek postępu i ramka – wyrazisty, nawet mały akcent; podtytuł – drugi akcent, jeśli jest.
     * Napisy mają zawsze odpowiedni kontrast z tłem (jasne na ciemnym i odwrotnie).
     * Liczone tylko ze środkowego kwadratu, czyli z tego, co widać na wyspie.
     */
    public static Theme forCoverColors(Bitmap src) {
        java.util.List<Spot> cl;
        try {
            cl = spots(src);
        } catch (Exception e) {
            return forBg(0xFF0000AA);
        }
        Spot b = null;
        double bs = -1;
        for (Spot c : cl) {
            double sc = c.share * (1 + 0.3 * vivid(c.mean)) * (lum(c.mean) < 0.03 ? 1.1 : 1);
            if (sc > bs) { bs = sc; b = c; }
        }
        int bg = b.mean;
        boolean dark = lum(bg) < 0.18;
        java.util.List<Spot> oth = new java.util.ArrayList<>();
        for (Spot c : cl) if (c != b && dist(c.mean, bg) > 40 && c.share >= 0.012) oth.add(c);

        // przyciski: duża plama, kolorowa ma przewagę, kolor skóry nie (twarze na okładkach)
        Spot btnc = null;
        double best = -1;
        for (Spot c : oth) {
            if (c.share < 0.05) continue;
            double sc = c.share * (1 + 2 * vivid(c.rep)) * skin(c.rep);
            if (sc > best) { best = sc; btnc = c; }
        }
        if (btnc == null) {
            for (Spot c : oth) {
                double sc = vivid(c.rep) * Math.sqrt(c.share);
                if (sc > best) { best = sc; btnc = c; }
            }
        }
        // akcenty: wyraziste plamy, nawet małe
        java.util.List<Spot> viv = new java.util.ArrayList<>();
        for (Spot c : oth)
            if (c != btnc && vivid(c.rep) >= 0.35 && (skin(c.rep) == 1 || vivid(c.rep) >= 0.6)) viv.add(c);
        Spot accc = null;
        best = -1;
        for (Spot c : viv) {
            double sc = vivid(c.rep) * Math.sqrt(c.share) * skin(c.rep);
            if (sc > best) { best = sc; accc = c; }
        }
        float[] hb = hsl(bg);
        int btn = btnc == null ? fromHsl(hb[0], dark ? 0.75f : 0.3f, Math.min(1f, hb[2] + 0.3f))
                : (vivid(btnc.rep) >= 0.35 ? btnc.rep : btnc.mean);
        int acc = accc != null && dist(accc.rep, btn) > 40 ? accc.rep : btn;
        // drugi akcent, inny niż pasek i przyciski, na podtytuł
        int sub0 = acc;
        best = -1;
        for (Spot c : viv) {
            if (c == accc || dist(c.rep, acc) <= 60 || dist(c.rep, btn) <= 60) continue;
            double sc = vivid(c.rep) * Math.sqrt(c.share);
            if (sc > best) { best = sc; sub0 = c.rep; }
        }
        btn = push(btn, bg, 1.8);
        acc = push(acc, bg, 3.0);
        int border = vivid(acc) > vivid(btn) ? acc : btn;
        float ha = hsl(acc)[0];
        int title = push(fromHsl(ha, dark ? 0.94f : 0.1f, 0.4f), bg, 7.0);
        int sub = push(sub0, bg, 4.5);
        int dim = mix(bg, title, 0.22f);
        int btnText = contrast(0xFF000000, btn) >= contrast(0xFFFFFFFF, btn) ? 0x000000 : 0xFFFFFF;
        int shadow = lum(bg) < 0.03 ? mix(btn, 0xFF000000, 0.75f) : mix(bg, 0xFF000000, 0.6f);
        return new Theme("coverC", bg & 0xFFFFFF, title & 0xFFFFFF, sub & 0xFFFFFF, acc & 0xFFFFFF, dim & 0xFFFFFF,
                border & 0xFFFFFF, btn & 0xFFFFFF, btnText, shadow & 0xFFFFFF);
    }

    /** Główne plamy kolorów okładki (k-średnie na 48×48, potem łączenie podobnych). */
    private static java.util.List<Spot> spots(Bitmap src) {
        Bitmap bm = src.getConfig() == Bitmap.Config.HARDWARE ? src.copy(Bitmap.Config.ARGB_8888, false) : src;
        int w = bm.getWidth(), h = bm.getHeight(), m = Math.min(w, h), N = 48, K = 10;
        Bitmap s = Bitmap.createScaledBitmap(Bitmap.createBitmap(bm, (w - m) / 2, (h - m) / 2, m, m), N, N, true);
        int[] px = new int[N * N];
        s.getPixels(px, 0, N, 0, 0, N, N);
        int n = px.length;
        double[][] c = new double[K][];
        double[] mean = new double[3];
        for (int p : px) { mean[0] += Color.red(p); mean[1] += Color.green(p); mean[2] += Color.blue(p); }
        for (int k = 0; k < 3; k++) mean[k] /= n;
        c[0] = mean;
        // start: kolejne kolory najbardziej odległe od już wybranych
        double[] md = new double[n];
        for (int i = 0; i < n; i++) md[i] = d2(px[i], c[0]);
        for (int k = 1; k < K; k++) {
            int bi = 0;
            for (int i = 1; i < n; i++) if (md[i] > md[bi]) bi = i;
            c[k] = new double[]{Color.red(px[bi]), Color.green(px[bi]), Color.blue(px[bi])};
            for (int i = 0; i < n; i++) md[i] = Math.min(md[i], d2(px[i], c[k]));
        }
        int[] asg = new int[n];
        for (int it = 0; it < 8; it++) {
            double[][] sum = new double[K][3];
            int[] cnt = new int[K];
            for (int i = 0; i < n; i++) {
                int j = 0;
                double dd = Double.MAX_VALUE;
                for (int k = 0; k < K; k++) { double e = d2(px[i], c[k]); if (e < dd) { dd = e; j = k; } }
                asg[i] = j;
                sum[j][0] += Color.red(px[i]); sum[j][1] += Color.green(px[i]); sum[j][2] += Color.blue(px[i]);
                cnt[j]++;
            }
            for (int k = 0; k < K; k++) if (cnt[k] > 0) for (int q = 0; q < 3; q++) c[k][q] = sum[k][q] / cnt[k];
        }
        java.util.List<Spot> out = new java.util.ArrayList<>();
        for (int k = 0; k < K; k++) {
            java.util.List<Integer> mem = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) if (asg[i] == k) mem.add(px[i]);
            if (mem.isEmpty()) continue;
            int mc = Color.rgb((int) Math.round(c[k][0]), (int) Math.round(c[k][1]), (int) Math.round(c[k][2]));
            // najżywsza połowa plamy: tak oko widzi jej kolor (cienie i przejścia go brudzą)
            java.util.Collections.sort(mem, (x, y) -> Double.compare(vivid(y), vivid(x)));
            int top = Math.max(1, mem.size() / 2);
            double r = 0, g = 0, bl = 0;
            for (int i = 0; i < top; i++) { r += Color.red(mem.get(i)); g += Color.green(mem.get(i)); bl += Color.blue(mem.get(i)); }
            int rep = Color.rgb((int) Math.round(r / top), (int) Math.round(g / top), (int) Math.round(bl / top));
            out.add(new Spot(mc, rep, mem.size() / (double) n));
        }
        java.util.Collections.sort(out, (x, y) -> Double.compare(y.share, x.share));
        // prawie takie same kolory to jedna plama
        java.util.List<Spot> m1 = new java.util.ArrayList<>();
        for (Spot sp : out) {
            Spot into = null;
            for (Spot t : m1) if (dist(sp.mean, t.mean) < 28) { into = t; break; }
            if (into != null) into.share += sp.share;
            else m1.add(sp);
        }
        // kolorowe plamy w tym samym odcieniu (np. kilka różów) to dla oka jeden kolor
        java.util.List<Spot> m2 = new java.util.ArrayList<>();
        for (Spot sp : m1) {
            Spot into = null;
            for (Spot t : m2)
                if (vivid(sp.rep) >= 0.2 && vivid(t.rep) >= 0.2 && hueDiff(sp.rep, t.rep) <= 25 && dist(sp.mean, t.mean) < 110) {
                    into = t;
                    break;
                }
            if (into != null) {
                float f = (float) (sp.share / (sp.share + into.share));
                into.mean = mix(into.mean, sp.mean, f);
                into.rep = mix(into.rep, sp.rep, f);
                into.share += sp.share;
            } else m2.add(sp);
        }
        return m2;
    }

    private static float hueDiff(int a, int b) {
        float[] x = new float[3], y = new float[3];
        Color.colorToHSV(a | 0xFF000000, x);
        Color.colorToHSV(b | 0xFF000000, y);
        float d = Math.abs(x[0] - y[0]) % 360f;
        return Math.min(d, 360f - d);
    }

    /** Kolor skóry (twarze na okładkach) nie nadaje się na akcent. */
    private static double skin(int c) {
        float[] v = new float[3];
        Color.colorToHSV(c | 0xFF000000, v);
        return (v[0] >= 5 && v[0] <= 45 && v[1] >= 0.2f && v[1] <= 0.65f && v[2] >= 0.45f) ? 0.4 : 1.0;
    }

    private static double d2(int p, double[] c) {
        double r = Color.red(p) - c[0], g = Color.green(p) - c[1], b = Color.blue(p) - c[2];
        return 2 * r * r + 4 * g * g + 3 * b * b;
    }

    private static double dist(int a, int b) {
        double r = Color.red(a) - Color.red(b), g = Color.green(a) - Color.green(b), bl = Color.blue(a) - Color.blue(b);
        return Math.sqrt(2 * r * r + 4 * g * g + 3 * bl * bl) / 3;
    }

    /** Jak bardzo kolor jest „kolorowy” (nasycenie, ale ciemne barwy się nie liczą). */
    private static double vivid(int c) {
        float[] v = new float[3];
        Color.colorToHSV(c | 0xFF000000, v);
        return v[1] * Math.min(1f, v[2] * 2f);
    }

    private static double lum(int c) {
        return 0.2126 * lin(Color.red(c)) + 0.7152 * lin(Color.green(c)) + 0.0722 * lin(Color.blue(c));
    }

    private static double contrast(int a, int b) {
        double la = lum(a), lb = lum(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** Rozjaśnia (na ciemnym tle) albo przyciemnia kolor, zachowując odcień, aż będzie czytelny. */
    private static int push(int c, int bg, double target) {
        if (contrast(c, bg) >= target) return c;
        float[] h = hsl(c);
        boolean up = lum(bg) < 0.18;
        for (int i = 1; i <= 100; i++) {
            float l = up ? h[1] + (1 - h[1]) * i / 100f : h[1] * (1 - i / 100f);
            int c2 = fromHsl(h[0], l, h[2]);
            if (contrast(c2, bg) >= target) return c2;
        }
        return up ? 0xFFFFFFFF : 0xFF000000;
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(Math.round(Color.red(a) * (1 - t) + Color.red(b) * t),
                Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
                Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }

    /** {odcień 0..1, jasność, nasycenie} jak colorsys.rgb_to_hls. */
    private static float[] hsl(int c) {
        float r = Color.red(c) / 255f, g = Color.green(c) / 255f, b = Color.blue(c) / 255f;
        float mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
        float l = (mx + mn) / 2f, s = 0f, h = 0f;
        if (mx != mn) {
            float d = mx - mn;
            s = l <= 0.5f ? d / (mx + mn) : d / (2f - mx - mn);
            if (mx == r) h = ((g - b) / d) / 6f;
            else if (mx == g) h = (2f + (b - r) / d) / 6f;
            else h = (4f + (r - g) / d) / 6f;
            if (h < 0) h += 1f;
        }
        return new float[]{h, l, s};
    }

    private static int fromHsl(float h, float l, float s) {
        l = Math.max(0f, Math.min(1f, l));
        s = Math.max(0f, Math.min(1f, s));
        if (s == 0f) { int v = Math.round(l * 255); return Color.rgb(v, v, v); }
        float m2 = l <= 0.5f ? l * (1 + s) : l + s - l * s, m1 = 2 * l - m2;
        return Color.rgb(Math.round(hv(m1, m2, h + 1f / 3) * 255), Math.round(hv(m1, m2, h) * 255),
                Math.round(hv(m1, m2, h - 1f / 3) * 255));
    }

    private static float hv(float m1, float m2, float h) {
        h = h - (float) Math.floor(h);
        if (h < 1f / 6) return m1 + (m2 - m1) * h * 6;
        if (h < 0.5f) return m2;
        if (h < 2f / 3) return m1 + (m2 - m1) * (2f / 3 - h) * 6;
        return m1;
    }

    // ===================== motyw dobrany do okładki =====================

    // Grupy kolorów okładki
    static final int BLACK = 0, WHITE = 1, GRAY = 2, BROWN = 3, RED = 4, ORANGE = 5, YELLOW = 6, GREEN = 7,
            PALE_CYAN = 8, TEAL = 9, BLUE = 10, VIOLET = 11, PINK = 12, GROUPS = 13;

    /** Do której grupy należy piksel (odcień, nasycenie, jasność). */
    static int group(int rgb) {
        float[] hsv = new float[3];
        Color.colorToHSV(rgb | 0xFF000000, hsv);
        float h = hsv[0], sat = hsv[1], v = hsv[2];
        if (v < 0.18f) return BLACK;
        if (sat < 0.15f) return v > 0.85f ? WHITE : (v < 0.30f ? BLACK : GRAY);
        if (sat < 0.30f && v < 0.45f) return BLACK;   // ciemne, wyblakłe barwy (np. sina szarość nocnego zdjęcia) oko widzi jako czerń
        if (h >= 15 && h < 45 && v < 0.55f) return BROWN;
        // jasny, mało nasycony czerwony to dla oka róż (pastele), nie czerwień
        if (h < 15 || h >= 335) return (sat < 0.45f && v > 0.70f) ? PINK : RED;
        if (h < 40) return ORANGE;
        if (h < 70) return YELLOW;
        if (h < 150) return GREEN;
        if (h < 200) return (v >= 0.75f && sat < 0.75f) ? PALE_CYAN : TEAL;
        if (h < 255) return BLUE;
        if (h < 290) return VIOLET;
        return PINK;
    }

    static Theme byId(String id) {
        for (Theme t : ALL) if (t.id.equals(id)) return t;
        return ALL[0];
    }

    /**
     * Motyw do okładki według prostej tabeli:
     * 1) okładka zmniejszona do 32x32, każdy piksel przypisany do grupy kolorów
     *    (czarny, biały, szary, brązowy, czerwony, pomarańczowy, żółty, zielony,
     *    seledynowy, turkusowy, niebieski, fioletowy, różowy),
     * 2) grupa z największym udziałem decyduje o motywie, a przy niebieskim, czarnym,
     *    białym i szarym motyw rozdziela drugi kolor (jeśli zajmuje min. 6% okładki),
     * 3) pomarańcz/żółć z dużą domieszką czerwieni daje motyw czerwony.
     */
    public static Theme forCover(Bitmap src) {
        Bitmap s;
        try {
            Bitmap b = src.getConfig() == Bitmap.Config.HARDWARE ? src.copy(Bitmap.Config.ARGB_8888, false) : src;
            // tylko środkowy kwadrat, czyli to, co widać na wyspie (okładki odcinków bywają panoramiczne)
            int w = b.getWidth(), h = b.getHeight(), m = Math.min(w, h);
            Bitmap sq = Bitmap.createBitmap(b, (w - m) / 2, (h - m) / 2, m, m);
            s = Bitmap.createScaledBitmap(sq, 32, 32, true);
        } catch (Exception e) {
            return ALL[0];
        }
        float[] cnt = new float[GROUPS];
        float lightBlue = 0;   // jasne, pastelowe niebieskie (niebo, mgiełka)
        float[] hsv = new float[3];
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                int px = s.getPixel(x, y);
                int g = group(px);
                // kolory liczą się trochę mocniej niż czerń, biel i szarość tła okładki
                cnt[g] += g <= GRAY ? 1f : 1.3f;
                if (g == BLUE) {
                    Color.colorToHSV(px | 0xFF000000, hsv);
                    if (hsv[2] > 0.70f && hsv[1] < 0.50f) lightBlue += 1.3f;
                }
            }
        }
        int first = 0;
        for (int i = 1; i < GROUPS; i++) if (cnt[i] > cnt[first]) first = i;
        int second = -1;
        float total = 0;
        for (float c : cnt) total += c;
        for (int i = 0; i < GROUPS; i++) {
            if (i == first || cnt[i] < total * 0.06f) continue;
            if (second < 0 || cnt[i] > cnt[second]) second = i;
        }
        // czerwień i pomarańcz (ogień, zachód słońca) leżą obok siebie: gdy czerwieni jest
        // sporo, okładka „wygląda na czerwoną”, nawet jeśli pomarańczu jest trochę więcej
        boolean warm = first == ORANGE || first == YELLOW || first == BROWN;
        if (warm && cnt[RED] >= cnt[first] * 0.5f && cnt[RED] >= total * 0.15f) return byId("tverr");
        // biała/kremowa okładka z czerwienią bez niebieskiego: z domieszką różu (róże, Aladdin Sane)
        // róż, czysta czerwień na bieli (Serial) – czerwony
        if (first == WHITE && second == RED && cnt[BLUE] < total * 0.10f)
            return byId(cnt[PINK] >= total * 0.03f ? "hotpink" : "tverr");
        float colored = 0;
        for (int i = BROWN; i < GROUPS; i++) colored += cnt[i];
        // czarno-białe zdjęcie (biel, czerń i szarości, prawie bez kolorów): szary AMI BIOS
        if (first == WHITE && second == BLACK && cnt[BLACK] >= total * 0.15f
                && cnt[GRAY] >= total * 0.05f && colored < total * 0.10f) return byId("ami");
        // jasny błękit z szarościami (zdjęcie w mgiełce): pastelowy Turquoise
        if (first == BLUE && second == GRAY && lightBlue >= cnt[BLUE] * 0.5f) return byId("turq");
        // czerń z wyraźnym fioletem (Purple Rain): CGA paleta 1
        if (first == BLACK && cnt[VIOLET] >= total * 0.05f) return byId("cga1");
        return byId(pick(first, second, second >= 0 ? cnt[second] / total : 0f));
    }

    /** Tabela: dominujący kolor (i ewentualnie drugi) → motyw. */
    static String pick(int first, int second, float share2) {
        switch (first) {
            case RED: return "tverr";
            case ORANGE:
            case YELLOW:
            case BROWN: return "amber";
            case GREEN: return "mono";
            case PALE_CYAN: return "turq";
            case TEAL: return "tvhelp";
            case VIOLET: return "cga1";
            case PINK: return "hotpink";
            case BLUE:
                if (second == RED || second == PINK) return "award";
                if (second == YELLOW || second == ORANGE) return "tp7";
                if (second == PALE_CYAN) return "turq";    // pastelowy błękit z miętą
                if (second == TEAL) return "nc";
                if (second == GRAY) return "edit";
                return "bsod";
            case BLACK:
                if (second == GREEN) return "mono";
                if (second == RED && share2 >= 0.10f) return "tverr";   // czarna okładka z czerwienią
                if (second == YELLOW) return share2 >= 0.30f ? "amber" : "cga0";
                if ((second == ORANGE || second == BROWN) && share2 >= 0.20f) return "amber";   // mały płomień na czerni to dalej czerń
                if (second == PINK || second == VIOLET || second == TEAL || second == PALE_CYAN) return "cga1";
                return "prompt";
            case WHITE:
                if (second == GREEN) return "emerald";
                if (second == ORANGE || second == BROWN || second == YELLOW) return "amber";   // np. twarz na beżowym tle
                if (second == PINK || second == VIOLET) return "hotpink";
                return "win31";
            case GRAY:
                if (second == GREEN) return "tv";
                return "ami";
        }
        return "nc";
    }

}
