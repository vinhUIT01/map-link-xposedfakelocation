package vn.morton.maplink;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private static final String TARGET_PKG = "com.noobexon.xposedfakelocation";
    private static final String TARGET_RECEIVER = TARGET_PKG + ".manager.control.ControlReceiver";
    private static final String ACTION_SET = TARGET_PKG + ".action.SET_LOCATION";
    private static final String ACTION_STOP = TARGET_PKG + ".action.STOP";

    private static final String EXTRA_TOKEN = "vn.morton.maplink.extra.TOKEN";
    private static final String ENABLED = "external_enabled";
    private static final String TOKEN = "external_token";
    static final boolean DEFAULT_ENABLED = false;

    static String newToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static boolean authorized(boolean enabled, String expected, String supplied) {
        return enabled && expected != null && !expected.isEmpty() && supplied != null
                && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                        supplied.getBytes(StandardCharsets.UTF_8));
    }

    private SharedPreferences control;
    private EditText input;
    private TextView status;
    private TextView lastView;
    private Button sendBtn;

    // ---------- UI phần 1: layout tổng thể ----------
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        control = getSharedPreferences("control", MODE_PRIVATE);
        buildUi();
        handleIntent(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    // ---------- UI phần 2: màu sắc/theme ----------
    private static final int BG = 0xFFF8F9FA;
    private static final int PRIMARY = 0xFF1A73E8;
    private static final int TEXT = 0xFF202124;
    private static final int MUTED = 0xFF5F6368;

    // ---------- UI phần 3: component ----------
    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("Map Link");
        title.setTextSize(26);
        title.setTextColor(TEXT);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Dán link bản đồ, tọa độ hoặc mã cộng rồi gửi.");
        subtitle.setTextColor(MUTED);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        input = new EditText(this);
        input.setHint("https://maps.app.goo.gl/... hoặc 10.762622, 106.660172 hoặc 8FW4V75V+8F");
        input.setMinLines(3);
        input.setGravity(Gravity.TOP);
        root.addView(input);

        sendBtn = new Button(this);
        sendBtn.setText("Gửi tọa độ");
        sendBtn.setTextColor(Color.WHITE);
        sendBtn.setBackgroundColor(PRIMARY);
        sendBtn.setOnClickListener(v -> process(String.valueOf(input.getText()), false));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        root.addView(sendBtn, lp);

        Button stopBtn = new Button(this);
        stopBtn.setText("Dừng");
        stopBtn.setOnClickListener(v -> {
            String problem = receiverProblem();
            if (problem != null) {
                setStatus(problem);
                Toast.makeText(this, problem, Toast.LENGTH_LONG).show();
                return;
            }
            sendBroadcast(new Intent(ACTION_STOP)
                    .setComponent(new ComponentName(TARGET_PKG, TARGET_RECEIVER)));
            setStatus("Đã gửi lệnh dừng.");
        });
        root.addView(stopBtn, lp);

        status = new TextView(this);
        status.setTextColor(TEXT);
        status.setPadding(0, dp(16), 0, 0);
        root.addView(status);

        lastView = new TextView(this);
        lastView.setTextColor(MUTED);
        lastView.setPadding(0, dp(8), 0, 0);
        root.addView(lastView);
        refreshLast();

        Switch external = new Switch(this);
        external.setText("External Control (Map Link)");
        external.setChecked(control.getBoolean(ENABLED, DEFAULT_ENABLED));
        root.addView(external, lp);
        Button reveal = new Button(this);
        reveal.setText("Xem mã truy cập");
        reveal.setEnabled(external.isChecked());
        reveal.setOnClickListener(v -> {
            TextView token = new TextView(this);
            token.setPadding(pad, pad, pad, pad);
            token.setTextIsSelectable(true);
            token.setText(control.getString(TOKEN, ""));
            new AlertDialog.Builder(this)
                    .setTitle("Nhấn giữ để sao chép mã bí mật")
                    .setView(token)
                    .setPositiveButton("Đóng", null)
                    .show();
        });
        root.addView(reveal, lp);
        external.setOnCheckedChangeListener((v, enabled) -> {
            SharedPreferences.Editor edit = control.edit().putBoolean(ENABLED, enabled);
            if (enabled && !control.contains(TOKEN)) edit.putString(TOKEN, newToken());
            edit.apply();
            reveal.setEnabled(enabled);
        });

        setContentView(scroll);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ---------- UI phần 4: trạng thái loading/lỗi/thành công ----------
    private void setStatus(String s) { status.setText(s); }
    private void setLoading(boolean loading) {
        sendBtn.setEnabled(!loading);
        if (loading) setStatus("Đang xử lý...");
    }
    private void refreshLast() {
        SharedPreferences p = getSharedPreferences("maplink", MODE_PRIVATE);
        if (p.contains("lat")) {
            lastView.setText(String.format(Locale.US, "Tọa độ gần nhất: %.6f, %.6f",
                    Double.longBitsToDouble(p.getLong("lat", 0)),
                    Double.longBitsToDouble(p.getLong("lon", 0))));
        } else {
            lastView.setText("Chưa có tọa độ nào được gửi.");
        }
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String text = null;
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            text = intent.getStringExtra(Intent.EXTRA_TEXT);
        } else if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            text = intent.getData().toString();
        }
        if (text != null && !text.trim().isEmpty()) {
            input.setText(text);
            if (!authorized(control.getBoolean(ENABLED, DEFAULT_ENABLED),
                    control.getString(TOKEN, null), intent.getStringExtra(EXTRA_TOKEN))) {
                setStatus("Không tự động gửi. Kiểm tra nội dung rồi nhấn Gửi tọa độ.");
                return;
            }
            process(text, true);
        }
    }

    private void process(String raw, boolean external) {
        if (raw == null || raw.trim().isEmpty()) { setStatus("Chưa có nội dung để xử lý."); return; }
        setLoading(true);
        new Thread(() -> {
            try {
                double[] c = resolveInput(raw.trim());
                boolean uncertain = needsConfirm(raw);
                runOnUiThread(() -> {
                    setLoading(false);
                    Runnable send = () -> {
                        if (external && !control.getBoolean(ENABLED, DEFAULT_ENABLED)) {
                            setStatus("External Control đã tắt.");
                            return;
                        }
                        sendLocation(c[0], c[1]);
                    };
                    if (uncertain) confirmSend(c[0], c[1], send);
                    else send.run();
                });
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "Không xử lý được đầu vào." : e.getMessage();
                runOnUiThread(() -> {
                    setLoading(false);
                    setStatus("Lỗi: " + msg);
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    // Broadcast tới receiver đang tắt/không tồn tại sẽ bị Android bỏ qua lặng lẽ,
    // nên kiểm tra trước để không báo "đã gửi" sai và không ghi đè điểm gần nhất.
    private String receiverProblem() {
        ComponentName cn = new ComponentName(TARGET_PKG, TARGET_RECEIVER);
        try {
            ActivityInfo info = getPackageManager().getReceiverInfo(cn,
                    PackageManager.MATCH_DISABLED_COMPONENTS);
            int state = getPackageManager().getComponentEnabledSetting(cn);
            boolean enabled = state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    || (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && info.enabled);
            if (!enabled) {
                return "App đồng hành chưa bật External Control "
                        + "(Settings → External Control → Allow external broadcast control).";
            }
            if (!info.exported || info.permission != null) {
                return "Receiver của app đồng hành không nhận broadcast từ app ngoài.";
            }
            ApplicationInfo app = getPackageManager().getApplicationInfo(TARGET_PKG, 0);
            if (!app.enabled) return "App đồng hành đang bị tắt trong hệ thống.";
            if ((app.flags & ApplicationInfo.FLAG_STOPPED) != 0) {
                return "App đồng hành đang bị Force Stop, hãy mở nó một lần rồi gửi lại.";
            }
            return null;
        } catch (PackageManager.NameNotFoundException e) {
            return "Chưa thấy app đồng hành trên máy, chưa gửi được tọa độ.";
        }
    }

    public static boolean needsConfirm(String raw) {
        if (raw == null) return false;
        if (PLUS_SHORT.matcher(raw).find() && tryPlusCode(raw) == null) return true;
        return AT_COORD.matcher(raw).find() && !BANG_COORD.matcher(raw).find();
    }

    private void confirmSend(double lat, double lon, Runnable send) {
        String msg = String.format(Locale.US,
                "Tọa độ lấy từ nguồn có thể lệch (tâm khung nhìn hoặc mã cộng rút gọn):\n%.6f, %.6f\nGửi tọa độ này?", lat, lon);
        new AlertDialog.Builder(this)
                .setTitle("Xác nhận tọa độ")
                .setMessage(msg)
                .setPositiveButton("Gửi", (d, w) -> send.run())
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void sendLocation(double lat, double lon) {
        String problem = receiverProblem();
        if (problem != null) {
            setStatus(problem);
            Toast.makeText(this, problem, Toast.LENGTH_LONG).show();
            return;
        }
        SharedPreferences p = getSharedPreferences("maplink", MODE_PRIVATE);
        String extra = "";
        if (p.contains("lat")) {
            double plat = Double.longBitsToDouble(p.getLong("lat", 0));
            double plon = Double.longBitsToDouble(p.getLong("lon", 0));
            double km = haversineKm(plat, plon, lat, lon);
            extra = String.format(Locale.US, "\nCách điểm trước %.1f km, chờ khuyến nghị khoảng %.0f phút.",
                    km, recommendedWaitMinutes(km));
        }
        Intent i = new Intent(ACTION_SET)
                .setComponent(new ComponentName(TARGET_PKG, TARGET_RECEIVER))
                .putExtra("latitude", lat)
                .putExtra("longitude", lon)
                .putExtra("start", true);
        sendBroadcast(i);
        p.edit().putLong("lat", Double.doubleToLongBits(lat))
                .putLong("lon", Double.doubleToLongBits(lon))
                .putLong("sentAt", System.currentTimeMillis()).apply();
        String msg = String.format(Locale.US, "Đã gửi tọa độ %.6f, %.6f", lat, lon);
        setStatus(msg + extra);
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        refreshLast();
    }

    // ---------- Parser (static, test được trên JVM) ----------
    private static final Pattern COORD = Pattern.compile(
            "(-?\\d{1,3}\\.\\d+)\\s*[, ]\\s*(-?\\d{1,3}\\.\\d+)");
    private static final Pattern AT_COORD = Pattern.compile(
            "@(-?\\d{1,3}\\.\\d+),(-?\\d{1,3}\\.\\d+)");
    private static final Pattern BANG_COORD = Pattern.compile(
            "!3d(-?\\d{1,3}\\.\\d+)!4d(-?\\d{1,3}\\.\\d+)");
    private static final Pattern BANG_REVERSE = Pattern.compile(
            "!1d(-?\\d{1,3}\\.\\d+)!2d(-?\\d{1,3}\\.\\d+)");
    private static final Pattern DMS = Pattern.compile(
            "(\\d{1,3})[°º](\\d{1,2})['\\u2032]([\\d.]+)[\"\\u2033]([NS])\\s*\\+?\\s*(\\d{1,3})[°º](\\d{1,2})['\\u2032]([\\d.]+)[\"\\u2033]([EW])",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PLUS_FULL = Pattern.compile(
            "([23456789CFGHJMPQRVWX]{8}\\+[23456789CFGHJMPQRVWX]{2,})",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PLUS_SHORT = Pattern.compile(
            "([23456789CFGHJMPQRVWX]{2,7}\\+[23456789CFGHJMPQRVWX]{2,})\\s+(.+)",
            Pattern.CASE_INSENSITIVE);

    public static double[] parseOffline(String s) {
        if (s == null) return null;
        String t = s.trim().replace('\u2212', '-');
        // geo:0,0?q=... : tọa độ thật nằm trong q=, không lấy 0,0
        if (t.toLowerCase(Locale.US).startsWith("geo:") && t.contains("q=")) {
            String q = t.substring(t.indexOf("q=") + 2);
            int amp = q.indexOf('&');
            if (amp >= 0) q = q.substring(0, amp);
            q = urlDecode(q);
            int paren = q.indexOf('(');
            if (paren > 0) q = q.substring(0, paren);
            double[] c = parseOffline(q.trim());
            if (c != null) return c;
            Matcher sm = PLUS_SHORT.matcher(q.trim());
            if (sm.find()) return null; // mã rút gọn cần mạng, để resolveInput xử lý
        }
        // Nhiều cặp !3d!4d (link chỉ đường): cặp cuối là điểm đích
        Matcher m = BANG_COORD.matcher(t);
        double[] last = null;
        while (m.find()) last = valid(m.group(1), m.group(2));
        if (last != null) return last;
        m = BANG_REVERSE.matcher(t);
        while (m.find()) last = valid(m.group(2), m.group(1));
        if (last != null) return last;
        double[] dms = parseDms(t);
        if (dms != null) return dms;
        m = AT_COORD.matcher(t);
        if (m.find()) return valid(m.group(1), m.group(2));
        if (t.toLowerCase(Locale.US).startsWith("geo:")) {
            m = COORD.matcher(t.substring(4));
            if (m.find()) {
                double[] c = valid(m.group(1), m.group(2));
                if (c != null && !(c[0] == 0 && c[1] == 0)) return c;
            }
        }
        // query q= / query=
        for (String key : new String[]{"destination=", "daddr=", "q=", "query=", "ll=", "sll=", "center="}) {
            int idx = t.indexOf(key);
            if (idx >= 0) {
                String rest = t.substring(idx + key.length());
                int amp = rest.indexOf('&');
                if (amp >= 0) rest = rest.substring(0, amp);
                String dec = urlDecode(rest);
                double[] c = parseOffline(dec);
                if (c != null) return c;
                // q chứa mã cộng: dấu + có thể đã thành khoảng trắng khi decode
                double[] pc = tryPlusCode(rest);
                if (pc != null) return pc;
            }
        }
        double[] pc = tryPlusCode(t);
        if (pc != null) return pc;
        m = COORD.matcher(t);
        if (m.find()) return valid(m.group(1), m.group(2));
        return null;
    }

    public static double[] parseDms(String t) {
        Matcher m = DMS.matcher(urlDecode(t));
        if (!m.find()) return null;
        double lat = Integer.parseInt(m.group(1)) + Integer.parseInt(m.group(2)) / 60.0
                + Double.parseDouble(m.group(3)) / 3600.0;
        double lon = Integer.parseInt(m.group(5)) + Integer.parseInt(m.group(6)) / 60.0
                + Double.parseDouble(m.group(7)) / 3600.0;
        if (m.group(4).equalsIgnoreCase("S")) lat = -lat;
        if (m.group(8).equalsIgnoreCase("W")) lon = -lon;
        return valid(String.valueOf(lat), String.valueOf(lon));
    }

    private static double[] tryPlusCode(String t) {
        Matcher m = PLUS_FULL.matcher(t.toUpperCase(Locale.US));
        if (m.find()) {
            try { return decodePlusCode(m.group(1)); } catch (Exception ignored) { }
        }
        return null;
    }

    private static double[] valid(String la, String lo) {
        try {
            double lat = Double.parseDouble(la), lon = Double.parseDouble(lo);
            if (lat < -90 || lat > 90 || lon < -180 || lon > 180) return null;
            return new double[]{lat, lon};
        } catch (NumberFormatException e) { return null; }
    }

    private static String urlDecode(String s) {
        try { return URLDecoder.decode(s, StandardCharsets.UTF_8.name()); }
        catch (Exception e) { return s; }
    }

    // ---------- Open Location Code decode ----------
    private static final String OLC_ALPHABET = "23456789CFGHJMPQRVWX";
    private static final double[] PAIR_RES = {20.0, 1.0, 0.05, 0.0025, 0.000125};

    public static double[] decodePlusCode(String code) {
        String c = code.toUpperCase(Locale.US).replace("+", "");
        if (c.length() < 10) throw new IllegalArgumentException("Mã cộng quá ngắn");
        double lat = -90.0, lon = -180.0;
        int pairs = Math.min(5, c.length() / 2);
        for (int i = 0; i < pairs; i++) {
            int la = OLC_ALPHABET.indexOf(c.charAt(i * 2));
            int lo = OLC_ALPHABET.indexOf(c.charAt(i * 2 + 1));
            if (la < 0 || lo < 0) throw new IllegalArgumentException("Mã cộng không hợp lệ");
            lat += la * PAIR_RES[i];
            lon += lo * PAIR_RES[i];
        }
        double latRes = PAIR_RES[pairs - 1], lonRes = PAIR_RES[pairs - 1];
        if (c.length() > 10) {
            double gridLat = latRes / 5.0, gridLon = lonRes / 4.0;
            for (int i = 10; i < c.length(); i++) {
                int v = OLC_ALPHABET.indexOf(c.charAt(i));
                if (v < 0) throw new IllegalArgumentException("Mã cộng không hợp lệ");
                lat += (v / 4) * gridLat;
                lon += (v % 4) * gridLon;
                latRes = gridLat; lonRes = gridLon;
                gridLat /= 5.0; gridLon /= 4.0;
            }
        }
        return new double[]{lat + latRes / 2.0, lon + lonRes / 2.0};
    }

    public static String encodePlusCode(double lat, double lon, int length) {
        double la = Math.max(-90, Math.min(90 - 1e-9, lat)) + 90;
        double lo = ((lon + 180) % 360 + 360) % 360;
        StringBuilder sb = new StringBuilder();
        int pairs = Math.min(5, length / 2);
        for (int i = 0; i < pairs; i++) {
            int laIdx = (int) (la / PAIR_RES[i]);
            int loIdx = (int) (lo / PAIR_RES[i]);
            sb.append(OLC_ALPHABET.charAt(Math.min(19, laIdx)));
            sb.append(OLC_ALPHABET.charAt(Math.min(19, loIdx)));
            la -= laIdx * PAIR_RES[i];
            lo -= loIdx * PAIR_RES[i];
            if (sb.length() == 8) sb.append('+');
        }
        return sb.toString();
    }

    public static double[] recoverShortPlusCode(String shortCode, double refLat, double refLon) {
        String code = shortCode.toUpperCase(Locale.US);
        int sep = code.indexOf('+');
        if (sep < 0 || sep >= 8) return decodePlusCode(code);
        int padding = 8 - sep;
        String prefix = encodePlusCode(refLat, refLon, 10).replace("+", "").substring(0, padding);
        double[] base = decodePlusCode(prefix + code);
        double cell = PAIR_RES[Math.max(0, padding / 2 - 1)];
        double[] best = base;
        double bestDist = Double.MAX_VALUE;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                double[] cand = {base[0] + i * cell, base[1] + j * cell};
                double d = haversineKm(refLat, refLon, cand[0], cand[1]);
                if (d < bestDist) { bestDist = d; best = cand; }
            }
        }
        return best;
    }

    // ---------- Khoảng cách + thời gian chờ ----------
    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.asin(Math.sqrt(Math.min(1.0, a)));
    }

    private static final double[][] WAIT_TABLE = {
            {1, 0}, {5, 2}, {10, 6}, {25, 11}, {50, 19}, {100, 35},
            {250, 45}, {500, 60}, {750, 80}, {1000, 100}, {1500, 120}};

    public static double recommendedWaitMinutes(double km) {
        if (km <= WAIT_TABLE[0][0]) return 0;
        for (int i = 1; i < WAIT_TABLE.length; i++) {
            if (km <= WAIT_TABLE[i][0]) {
                double x0 = WAIT_TABLE[i - 1][0], y0 = WAIT_TABLE[i - 1][1];
                double x1 = WAIT_TABLE[i][0], y1 = WAIT_TABLE[i][1];
                return y0 + (y1 - y0) * (km - x0) / (x1 - x0);
            }
        }
        return 120;
    }

    // ---------- Phần dùng mạng: resolve link rút gọn, tra mã rút gọn ----------
    public static double[] resolveInput(String raw) throws Exception {
        double[] c = parseOffline(raw);
        if (c != null) return c;
        String url = extractUrl(raw);
        if (url != null) {
            String resolved = resolveRedirect(url);
            c = parseOffline(resolved);
            if (c != null) return c;
            // Link địa điểm theo tên (query=ten dia diem) không chứa tọa độ:
            // tra tên qua geocode thay vì báo lỗi.
            String place = extractPlaceQuery(resolved);
            if (place == null) place = extractPlaceQuery(url);
            if (place != null) {
                Matcher pm = PLUS_SHORT.matcher(place);
                if (pm.find()) {
                    double[] ref = geocode(pm.group(2).trim());
                    return recoverShortPlusCode(pm.group(1), ref[0], ref[1]);
                }
                return geocode(place);
            }
            throw new Exception("Không trích được tọa độ từ link đã resolve.");
        }
        Matcher m = PLUS_SHORT.matcher(raw);
        if (m.find()) {
            double[] ref = geocode(m.group(2).trim());
            return recoverShortPlusCode(m.group(1), ref[0], ref[1]);
        }
        throw new Exception("Không nhận diện được tọa độ, link hoặc mã cộng trong nội dung.");
    }

    private static String extractUrl(String s) {
        Matcher m = Pattern.compile("https?://\\S+").matcher(s);
        if (!m.find()) return null;
        String url = m.group();
        // Text share hay dính dấu câu cuối câu vào URL.
        while (!url.isEmpty() && ").,;:!?]".indexOf(url.charAt(url.length() - 1)) >= 0) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    // Lấy tên địa điểm từ q=/query= khi giá trị không phải tọa độ/mã cộng đầy đủ.
    public static String extractPlaceQuery(String url) {
        if (url == null) return null;
        for (String key : new String[]{"query=", "q=", "destination=", "daddr="}) {
            int idx = url.indexOf(key);
            if (idx < 0) continue;
            // Chỉ nhận khi key đứng đầu query string, tránh khớp nhầm trong path.
            if (idx > 0 && url.charAt(idx - 1) != '?' && url.charAt(idx - 1) != '&') continue;
            String rest = url.substring(idx + key.length());
            int amp = rest.indexOf('&');
            if (amp >= 0) rest = rest.substring(0, amp);
            String dec = urlDecode(rest).trim();
            if (dec.isEmpty() || parseOffline(dec) != null || tryPlusCode(rest) != null) return null;
            return dec;
        }
        return null;
    }

    public static String resolveRedirect(String url) throws Exception {
        String current = url;
        for (int hop = 0; hop < 8; hop++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent", "MapLink/1.0 (Android)");
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) break;
                current = new URL(new URL(current), loc).toString();
                if (current.contains("consent.google.") && current.contains("continue=")) {
                    String cont = current.substring(current.indexOf("continue=") + 9);
                    int amp = cont.indexOf('&');
                    if (amp >= 0) cont = cont.substring(0, amp);
                    current = urlDecode(cont);
                }
                double[] c = parseOffline(current);
                if (c != null) return current;
            } else {
                // Link Place ID không có tọa độ trong URL: đọc snippet HTML
                if (parseOffline(current) == null && code == 200) {
                    String html = readSnippet(conn);
                    conn.disconnect();
                    double[] c = parseHtmlCoords(html);
                    if (c != null) return "https://maps.google.com/?q=" + c[0] + "," + c[1];
                } else {
                    conn.disconnect();
                }
                return current;
            }
        }
        return current;
    }

    private static String readSnippet(HttpURLConnection conn) {
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192];
            int n;
            while (sb.length() < 262144 && (n = br.read(buf)) > 0) sb.append(buf, 0, n);
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    public static double[] parseHtmlCoords(String html) {
        if (html == null || html.isEmpty()) return null;
        Matcher m = Pattern.compile("center=(-?\\d{1,3}\\.\\d+)%2C(-?\\d{1,3}\\.\\d+)").matcher(html);
        if (m.find()) return valid(m.group(1), m.group(2));
        return parseOffline(html);
    }

    public static double[] geocode(String query) throws Exception {
        String u = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q="
                + java.net.URLEncoder.encode(query, StandardCharsets.UTF_8.name());
        HttpURLConnection conn = (HttpURLConnection) new URL(u).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setRequestProperty("User-Agent", "MapLink/1.0 (Android; personal use)");
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }
        Matcher m = Pattern.compile("\"lat\"\\s*:\\s*\"(-?[0-9.]+)\"\\s*,\\s*\"lon\"\\s*:\\s*\"(-?[0-9.]+)\"")
                .matcher(sb.toString());
        if (m.find()) {
            double[] c = valid(m.group(1), m.group(2));
            if (c != null) return c;
        }
        throw new Exception("Không tra được mã cộng rút gọn: " + query);
    }
}
