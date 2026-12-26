package com.maker.sankalp

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Local DNS filter. The VPN only routes the fake DNS server address (10.77.0.1), so only DNS
 * queries reach us. Blocked names get NXDOMAIN, everything else is forwarded to a family-safe
 * upstream (Cloudflare 1.1.1.3, then 1.0.0.3, then 8.8.8.8) through a protected socket.
 */
class DnsVpnService : VpnService() {

    companion object {
        @Volatile
        var running = false
        const val ACTION_STOP = "com.maker.sankalp.STOP_VPN"
        private const val VPN_ADDR = "10.77.0.2"
        private const val DNS_ADDR = "10.77.0.1"
        private val UPSTREAMS = listOf("1.1.1.3", "1.0.0.3", "8.8.8.8")
    }

    private var tun: ParcelFileDescriptor? = null
    private var pool: ExecutorService? = null

    @Volatile
    private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null && intent.action == ACTION_STOP) {
            stopVpn()
            stopSelf()
            return START_NOT_STICKY
        }
        startVpn()
        return START_STICKY
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun startVpn() {
        if (running) return
        try {
            val b = Builder()
            b.setSession("Sankalp")
            b.addAddress(VPN_ADDR, 32)
            b.addDnsServer(DNS_ADDR)
            b.addRoute(DNS_ADDR, 32)
            b.setBlocking(true)
            val fd = b.establish() ?: return
            tun = fd
            stopping = false
            running = true
            pool = Executors.newFixedThreadPool(6)
            Thread { loop(fd) }.start()
        } catch (e: Exception) {
            running = false
        }
    }

    private fun stopVpn() {
        stopping = true
        running = false
        try { tun?.close() } catch (e: Exception) { }
        tun = null
        try { pool?.shutdownNow() } catch (e: Exception) { }
        pool = null
    }

    private fun loop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        try {
            while (!stopping) {
                val n = input.read(buf)
                if (n < 0) break
                if (n == 0) continue
                val pkt = buf.copyOf(n)
                pool?.execute {
                    try { handle(pkt, output) } catch (e: Exception) { }
                }
            }
        } catch (e: Exception) { }
        running = false
    }

    private fun handle(p: ByteArray, out: FileOutputStream) {
        if (p.size < 28) return
        if ((p[0].toInt() shr 4) != 4) return
        val ihl = (p[0].toInt() and 0x0F) * 4
        if (p[9].toInt() != 17) return                       // UDP only
        if (p.size < ihl + 8) return
        if (u16(p, ihl + 2) != 53) return                    // DNS only
        val dnsLen = u16(p, ihl + 4) - 8
        if (dnsLen < 12 || ihl + 8 + dnsLen > p.size) return
        val dns = p.copyOfRange(ihl + 8, ihl + 8 + dnsLen)

        val name = qname(dns) ?: ""
        val blocked = name.isNotEmpty() && isBlocked(name)
        val reply: ByteArray? = if (blocked) nxdomain(dns) else forward(dns)
        if (reply == null) return
        val resp = buildUdp(p, ihl, reply)
        synchronized(out) { out.write(resp) }
    }

    private fun isBlocked(name: String): Boolean {
        val custom = try { Store.customWords(this) } catch (e: Exception) { emptyList<String>() }
        val sites = try { Store.customSites(this) } catch (e: Exception) { emptyList<String>() }
        val hit = Blocklist.hitDomain(name, custom, sites) != null
        if (hit) {
            try { Store.incSiteBlocked(this) } catch (e: Exception) { }
        }
        return hit
    }

    // ---------------------------------------------------------------- DNS helpers

    private fun qname(d: ByteArray): String? {
        var i = 12
        val sb = StringBuilder()
        while (i < d.size) {
            val len = d[i].toInt() and 0xFF
            if (len == 0) break
            if ((len and 0xC0) != 0 || i + 1 + len > d.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(d, i + 1, len, Charsets.US_ASCII).lowercase())
            i += len + 1
        }
        return sb.toString()
    }

    private fun questionEnd(d: ByteArray): Int {
        var i = 12
        while (i < d.size) {
            val len = d[i].toInt() and 0xFF
            if (len == 0) break
            if ((len and 0xC0) != 0) return -1
            i += len + 1
        }
        val end = i + 1 + 4
        return if (end <= d.size) end else -1
    }

    private fun nxdomain(d: ByteArray): ByteArray? {
        val end = questionEnd(d)
        if (end < 0) return null
        val r = d.copyOfRange(0, end)
        r[2] = 0x81.toByte()      // QR, RD
        r[3] = 0x83.toByte()      // RA, RCODE=3 (NXDOMAIN)
        r[6] = 0; r[7] = 0        // ANCOUNT
        r[8] = 0; r[9] = 0        // NSCOUNT
        r[10] = 0; r[11] = 0      // ARCOUNT
        return r
    }

    private fun forward(dns: ByteArray): ByteArray? {
        for (up in UPSTREAMS) {
            var s: DatagramSocket? = null
            try {
                s = DatagramSocket()
                protect(s)
                s.soTimeout = 3500
                s.connect(InetSocketAddress(InetAddress.getByName(up), 53))
                s.send(DatagramPacket(dns, dns.size))
                val rb = ByteArray(4096)
                val rp = DatagramPacket(rb, rb.size)
                s.receive(rp)
                return rb.copyOf(rp.length)
            } catch (e: Exception) {
                // try next upstream
            } finally {
                try { s?.close() } catch (e: Exception) { }
            }
        }
        return null
    }

    // ---------------------------------------------------------------- IP/UDP helpers

    private fun u16(b: ByteArray, i: Int): Int =
        ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    private fun buildUdp(req: ByteArray, ihl: Int, payload: ByteArray): ByteArray {
        val total = 20 + 8 + payload.size
        val o = ByteArray(total)
        o[0] = 0x45
        o[2] = (total shr 8).toByte()
        o[3] = total.toByte()
        o[6] = 0x40
        o[8] = 64
        o[9] = 17
        System.arraycopy(req, 16, o, 12, 4)    // src = old dst
        System.arraycopy(req, 12, o, 16, 4)    // dst = old src
        val cs = checksum(o, 0, 20)
        o[10] = (cs shr 8).toByte()
        o[11] = cs.toByte()
        System.arraycopy(req, ihl + 2, o, 20, 2)   // src port = old dst port
        System.arraycopy(req, ihl, o, 22, 2)       // dst port = old src port
        val ul = 8 + payload.size
        o[24] = (ul shr 8).toByte()
        o[25] = ul.toByte()
        System.arraycopy(payload, 0, o, 28, payload.size)
        return o
    }

    private fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0
        var i = off
        while (i < off + len) {
            sum += ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
            i += 2
        }
        while ((sum shr 16) != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv() and 0xFFFF
    }
}
