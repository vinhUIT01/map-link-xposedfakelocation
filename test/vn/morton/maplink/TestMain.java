package vn.morton.maplink;

public class TestMain {
    static int pass = 0, fail = 0;
    static void check(String name, double[] got, double lat, double lon, double tol) {
        boolean ok = got != null && Math.abs(got[0] - lat) <= tol && Math.abs(got[1] - lon) <= tol;
        System.out.printf("%s %-42s -> %s%n", ok ? "PASS" : "FAIL", name,
                got == null ? "null" : String.format("%.6f, %.6f", got[0], got[1]));
        if (ok) pass++; else fail++;
    }
    static void checkNum(String name, double got, double want, double tol) {
        boolean ok = Math.abs(got - want) <= tol;
        System.out.printf("%s %-42s -> %.2f (want %.2f)%n", ok ? "PASS" : "FAIL", name, got, want);
        if (ok) pass++; else fail++;
    }
    static void checkStr(String name, String got, String want) {
        boolean ok = want == null ? got == null : want.equals(got);
        System.out.printf("%s %-42s -> %s%n", ok ? "PASS" : "FAIL", name, got);
        if (ok) pass++; else fail++;
    }
    public static void main(String[] args) {
        String token = MainActivity.newToken();
        checkNum("token length", token.length(), 43, 0);
        checkNum("off by default", MainActivity.authorized(MainActivity.DEFAULT_ENABLED, token, token) ? 1 : 0, 0, 0);
        checkNum("valid token", MainActivity.authorized(true, token, token) ? 1 : 0, 1, 0);
        checkNum("other install", MainActivity.authorized(true, token, MainActivity.newToken()) ? 1 : 0, 0, 0);
        checkNum("missing token", MainActivity.authorized(true, token, null) ? 1 : 0, 0, 0);
        checkNum("empty token", MainActivity.authorized(true, "", "") ? 1 : 0, 0, 0);
        checkNum("missing stored token", MainActivity.authorized(true, null, token) ? 1 : 0, 0, 0);
        check("coords plain", MainActivity.parseOffline("10.762622, 106.660172"), 10.762622, 106.660172, 1e-9);
        check("geo uri", MainActivity.parseOffline("geo:21.028511,105.804817?z=17"), 21.028511, 105.804817, 1e-9);
        check("maps @", MainActivity.parseOffline("https://www.google.com/maps/@10.762622,106.660172,17z"), 10.762622, 106.660172, 1e-9);
        check("maps !3d!4d", MainActivity.parseOffline("https://www.google.com/maps/place/X/@1,2,17z/data=!3d10.762622!4d106.660172"), 10.762622, 106.660172, 1e-9);
        check("maps q coords", MainActivity.parseOffline("https://maps.google.com/?q=10.762622,106.660172"), 10.762622, 106.660172, 1e-9);
        check("plus code full", MainActivity.parseOffline("8FW4V75V+8F"), 48.85825, 2.29375, 0.001);
        check("plus code in q", MainActivity.parseOffline("https://www.google.com/maps/search/?api=1&query=8FW4V75V%2B8F"), 48.85825, 2.29375, 0.001);
        check("short plus recover Paris ref", MainActivity.recoverShortPlusCode("V75V+8F", 48.8588897, 2.3200410), 48.85825, 2.29375, 0.001);
        check("share text with coords", MainActivity.parseOffline("Hen o day nhe 10.762622, 106.660172 luc 9h"), 10.762622, 106.660172, 1e-9);
        System.out.println((MainActivity.parseOffline("khong co gi") == null ? "PASS" : "FAIL") + " garbage -> null");
        if (MainActivity.parseOffline("khong co gi") == null) pass++; else fail++;
        checkNum("haversine HCM-HN km", MainActivity.haversineKm(10.762622,106.660172,21.028511,105.804817), 1140, 25);
        checkNum("wait 0.5km", MainActivity.recommendedWaitMinutes(0.5), 0, 0.01);
        checkNum("wait 10km", MainActivity.recommendedWaitMinutes(10), 6, 0.01);
        checkNum("wait 75km interp", MainActivity.recommendedWaitMinutes(75), 27, 0.01);
        checkNum("wait 3000km cap", MainActivity.recommendedWaitMinutes(3000), 120, 0.01);
        checkStr("place query name",
                MainActivity.extractPlaceQuery("https://www.google.com/maps/search/?api=1&query=Cho+Ben+Thanh"),
                "Cho Ben Thanh");
        checkStr("place query coords -> null",
                MainActivity.extractPlaceQuery("https://maps.google.com/?q=10.762622,106.660172"), null);
        checkStr("place query plus -> null",
                MainActivity.extractPlaceQuery("https://www.google.com/maps/search/?api=1&query=8FW4V75V%2B8F"), null);
        checkStr("place query none -> null",
                MainActivity.extractPlaceQuery("https://www.google.com/maps/@10.762622,106.660172,17z"), null);
        check("geo 0,0 q coords", MainActivity.parseOffline("geo:0,0?q=10.762622,106.660172(Quan)"), 10.762622, 106.660172, 1e-9);
        check("bang last destination", MainActivity.parseOffline("https://www.google.com/maps/dir/A/B/data=!3d10.0!4d106.0!3d21.028511!4d105.804817"), 21.028511, 105.804817, 1e-9);
        check("bang reverse 1d2d", MainActivity.parseOffline("https://www.google.com/maps/@x/data=!1d106.660172!2d10.762622"), 10.762622, 106.660172, 1e-9);
        check("dms dropped pin", MainActivity.parseOffline("https://www.google.com/maps/place/10%C2%B045'45.4%22N+106%C2%B039'36.6%22E"), 10.76261, 106.66017, 0.001);
        check("destination param", MainActivity.parseOffline("https://www.google.com/maps/dir/?api=1&destination=10.762622,106.660172"), 10.762622, 106.660172, 1e-9);
        check("html center fallback", MainActivity.parseHtmlCoords("<meta property=\"og:image\" content=\"https://maps.googleapis.com/maps/api/staticmap?center=10.762622%2C106.660172&zoom=15\">"), 10.762622, 106.660172, 1e-9);
        System.out.println((MainActivity.needsConfirm("https://www.google.com/maps/@10.76,106.66,17z") ? "PASS" : "FAIL") + " needsConfirm viewport");
        if (MainActivity.needsConfirm("https://www.google.com/maps/@10.76,106.66,17z")) pass++; else fail++;
        System.out.println((!MainActivity.needsConfirm("10.762622, 106.660172") ? "PASS" : "FAIL") + " no confirm plain coords");
        if (!MainActivity.needsConfirm("10.762622, 106.660172")) pass++; else fail++;
        if (args.length > 0 && args[0].equals("net")) {
            try { check("short plus code geocode", MainActivity.resolveInput("V75V+8F Paris"), 48.858, 2.294, 0.01); }
            catch (Exception e) { System.out.println("FAIL short plus code geocode: " + e.getMessage()); fail++; }
            try { check("short maps link", MainActivity.resolveInput("https://maps.app.goo.gl/9f8KxQ2mZ"), 0, 0, 999); }
            catch (Exception e) { System.out.println("INFO short link sample: " + e.getMessage()); }
        }
        System.out.printf("%n%d pass, %d fail%n", pass, fail);
        if (fail > 0) System.exit(1);
    }
}
