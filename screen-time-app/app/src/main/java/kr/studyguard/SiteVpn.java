package kr.studyguard;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 사이트 잠금: 휴대폰의 VPN 기능을 빌려 '주소 묻기(DNS)'만 이 앱이 받습니다.
 * 잠글 시간에는 잠근 사이트 주소에 "없는 주소"라고 답해서 어떤 브라우저·앱에서도 안 열리게 합니다.
 * 나머지 주소 질문은 원래 쓰던 통신사·와이파이 주소록으로 그대로 전달합니다.
 * 인터넷 내용(보는 페이지)은 이 앱을 거치지 않고, 어디에도 기록하지 않습니다.
 */
public class SiteVpn extends VpnService {
    static final String ACTION_STOP = "kr.studyguard.STOP_VPN";
    private static final String VPN_ADDR = "10.111.222.2";
    private static final String DNS_ADDR = "10.111.222.1";

    static volatile boolean running = false;

    private ParcelFileDescriptor tun;
    private Thread reader;
    private ExecutorService pool;
    private FileOutputStream out;

    /** 사이트 잠금이 켜져 있고 한 번 허용을 받았다면 켭니다. */
    static void startIfReady(Context c) {
        if (!new Prefs(c).siteBlock() || running) return;
        try {
            if (VpnService.prepare(c) != null) return;   // 아직 허용 전 (또는 다른 VPN 사용 중)
            c.startService(new Intent(c, SiteVpn.class));
        } catch (Exception ignored) { }
    }

    static void stop(Context c) {
        try { c.startService(new Intent(c, SiteVpn.class).setAction(ACTION_STOP)); } catch (Exception ignored) { }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            shutdown();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (tun == null) {
            try {
                Builder b = new Builder()
                        .setSession("공부시간 지킴이 사이트 잠금")
                        .addAddress(VPN_ADDR, 32)
                        .addDnsServer(DNS_ADDR)
                        .addRoute(DNS_ADDR, 32)      // 주소 묻기만 이쪽으로, 나머지 인터넷은 그대로
                        .setMtu(1500)
                        .setBlocking(true);
                tun = b.establish();
            } catch (Exception e) {
                tun = null;
            }
            if (tun == null) { stopSelf(); return START_NOT_STICKY; }
            out = new FileOutputStream(tun.getFileDescriptor());
            pool = Executors.newFixedThreadPool(4);
            running = true;
            reader = new Thread(this::loop, "dns-filter");
            reader.start();
        }
        return START_STICKY;
    }

    private void loop() {
        byte[] buf = new byte[32767];
        try (FileInputStream in = new FileInputStream(tun.getFileDescriptor())) {
            while (running) {
                int n = in.read(buf);
                if (n <= 0) continue;
                handle(Arrays.copyOf(buf, n));
            }
        } catch (Exception ignored) { }
    }

    /** IPv4 + UDP 53번(주소 묻기) 패킷만 처리 */
    private void handle(byte[] p) {
        if (p.length < 28 || (p[0] >> 4) != 4 || p[9] != 17) return;
        int ihl = (p[0] & 0x0F) * 4;
        if (p.length < ihl + 8 + 12) return;
        int dport = u16(p, ihl + 2);
        if (dport != 53) return;
        byte[] dns = Arrays.copyOfRange(p, ihl + 8, p.length);
        String name = qname(dns);
        Prefs prefs = new Prefs(this);
        if (name != null && prefs.sitesLockedNow() && matches(name, prefs.siteSet())) {
            reply(p, ihl, blockedAnswer(dns));
            return;
        }
        pool.execute(() -> forward(p, ihl, dns));
    }

    static boolean matches(String host, Set<String> sites) {
        host = host.toLowerCase(Locale.ROOT);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        for (String s : sites) {
            if (host.equals(s) || host.endsWith("." + s)) return true;
        }
        return false;
    }

    /** 질문 그대로 돌려주되 '그런 주소 없음(NXDOMAIN)'으로 표시 */
    static byte[] blockedAnswer(byte[] q) {
        int end = questionEnd(q);
        byte[] r = Arrays.copyOf(q, end > 0 ? end : q.length);
        r[2] = (byte) (0x80 | (q[2] & 0x79));   // 답변 표시, 질문의 RD 유지
        r[3] = (byte) 0x83;                      // RA + NXDOMAIN
        r[6] = r[7] = r[8] = r[9] = r[10] = r[11] = 0;
        return r;
    }

    private void forward(byte[] p, int ihl, byte[] dns) {
        for (InetAddress server : upstream()) {
            try (DatagramSocket s = new DatagramSocket()) {
                protect(s);
                s.setSoTimeout(4000);
                s.send(new DatagramPacket(dns, dns.length, server, 53));
                byte[] rb = new byte[4096];
                DatagramPacket resp = new DatagramPacket(rb, rb.length);
                s.receive(resp);
                reply(p, ihl, Arrays.copyOf(rb, resp.getLength()));
                return;
            } catch (Exception ignored) { }
        }
    }

    /** 원래 쓰던 통신사·와이파이의 주소록 서버 (못 찾으면 공용 주소록) */
    private List<InetAddress> upstream() {
        List<InetAddress> l = new ArrayList<>();
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc == null || nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                        || !nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue;
                LinkProperties lp = cm.getLinkProperties(n);
                if (lp != null) l.addAll(lp.getDnsServers());
            }
        } catch (Exception ignored) { }
        try {
            l.add(InetAddress.getByName("8.8.8.8"));
            l.add(InetAddress.getByName("1.1.1.1"));
        } catch (Exception ignored) { }
        return l;
    }

    /** 받은 질문 패킷의 보낸 곳/받는 곳을 바꿔서 답 패킷을 만들어 돌려줌 */
    private void reply(byte[] q, int ihl, byte[] dns) {
        int len = 20 + 8 + dns.length;
        byte[] r = new byte[len];
        r[0] = 0x45;
        r[2] = (byte) (len >> 8); r[3] = (byte) len;
        r[8] = 64; r[9] = 17;
        System.arraycopy(q, 16, r, 12, 4);      // 보낸 곳 = 원래 받는 곳
        System.arraycopy(q, 12, r, 16, 4);      // 받는 곳 = 원래 보낸 곳
        int cs = checksum(r, 0, 20);
        r[10] = (byte) (cs >> 8); r[11] = (byte) cs;
        r[20] = q[ihl + 2]; r[21] = q[ihl + 3];  // 출발 포트 = 53
        r[22] = q[ihl];     r[23] = q[ihl + 1];  // 도착 포트 = 질문한 포트
        int ul = 8 + dns.length;
        r[24] = (byte) (ul >> 8); r[25] = (byte) ul;
        // UDP 검사합은 0 (IPv4에서는 생략 가능)
        System.arraycopy(dns, 0, r, 28, dns.length);
        synchronized (this) {
            try { if (out != null) out.write(r); } catch (Exception ignored) { }
        }
    }

    private static int checksum(byte[] b, int off, int len) {
        long sum = 0;
        for (int i = off; i < off + len; i += 2) sum += ((b[i] & 0xFF) << 8) | (b[i + 1] & 0xFF);
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        return (int) (~sum & 0xFFFF);
    }

    private static int u16(byte[] b, int i) { return ((b[i] & 0xFF) << 8) | (b[i + 1] & 0xFF); }

    /** 첫 번째 질문의 주소 이름 (예: x.com) */
    static String qname(byte[] d) {
        if (d.length < 13 || u16(d, 4) < 1) return null;
        StringBuilder sb = new StringBuilder();
        int i = 12;
        while (i < d.length) {
            int l = d[i] & 0xFF;
            if (l == 0) return sb.toString();
            if ((l & 0xC0) != 0 || i + 1 + l > d.length) return null;
            if (sb.length() > 0) sb.append('.');
            sb.append(new String(d, i + 1, l, java.nio.charset.StandardCharsets.US_ASCII));
            i += 1 + l;
        }
        return null;
    }

    private static int questionEnd(byte[] d) {
        int i = 12;
        while (i < d.length) {
            int l = d[i] & 0xFF;
            if (l == 0) { i += 1 + 4; return i <= d.length ? i : -1; }
            i += 1 + l;
        }
        return -1;
    }

    private void shutdown() {
        running = false;
        try { if (pool != null) pool.shutdownNow(); } catch (Exception ignored) { }
        synchronized (this) {
            try { if (out != null) out.close(); } catch (Exception ignored) { }
            out = null;
        }
        try { if (tun != null) tun.close(); } catch (Exception ignored) { }
        tun = null;
        if (reader != null) reader.interrupt();
    }

    /** 사용자가 VPN을 끄거나 다른 VPN이 켜졌을 때 */
    @Override public void onRevoke() {
        shutdown();
        stopSelf();
    }

    @Override public void onDestroy() {
        shutdown();
        super.onDestroy();
    }
}
