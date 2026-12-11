package com.novel.writer.sign;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 纯 Java 的 APK 重打包 + v2 签名（不依赖 Android、不依赖 apksigner）。
 * 用途：把备份数据塞进 APK 的 assets/seed/ 下，再用固定私钥签名，装完即用。
 * 只保留 v2 签名（minSdk 24 起支持），v1 的 META-INF 全部丢弃。
 */
public final class ApkSigner {

    private static final long BLOCK_MAGIC_LOW = 0x20676953204b5041L;   // "APK Sig "
    private static final String MAGIC = "APK Sig Block 42";
    private static final int ID_V2 = 0x7109871a;
    private static final int SIG_RSA_PKCS1_SHA256 = 0x0103;
    private static final int CHUNK = 1024 * 1024;

    public interface Progress {
        void onStep(String s);
    }

    /**
     * @param addEntries 额外写进去的条目：路径 → 内容（例如 assets/seed/backup.zip）
     */
    public static void sign(File inApk, File outApk, KeyStore ks, String alias, char[] pass,
                            Map<String, byte[]> addEntries, Progress p) throws Exception {
        PrivateKey key = (PrivateKey) ks.getKey(alias, pass);
        Certificate[] chain = ks.getCertificateChain(alias);
        if (key == null || chain == null || chain.length == 0) throw new IOException("密钥或证书读不出来");

        List<Item> items = new ArrayList<>();
        ZipFile zf = new ZipFile(inApk);
        Enumeration<? extends ZipEntry> en = zf.entries();
        while (en.hasMoreElements()) {
            ZipEntry e = en.nextElement();
            String name = e.getName();
            if (name.startsWith("META-INF/")) {
                String up = name.toUpperCase();
                if (up.endsWith(".SF") || up.endsWith(".RSA") || up.endsWith(".DSA")
                        || up.endsWith(".EC") || up.equals("META-INF/MANIFEST.MF")) continue;
            }
            if (addEntries != null && addEntries.containsKey(name)) continue;
            byte[] data = readAll(zf, e);
            Item it = new Item();
            it.name = name;
            it.data = data;
            it.method = e.getMethod() == ZipEntry.STORED ? 0 : 8;
            it.time = e.getTime();
            items.add(it);
        }
        zf.close();
        if (addEntries != null) {
            for (Map.Entry<String, byte[]> me : addEntries.entrySet()) {
                Item it = new Item();
                it.name = me.getKey();
                it.data = me.getValue();
                it.method = 8;
                it.time = System.currentTimeMillis();
                items.add(it);
            }
        }
        step(p, "重新打包 " + items.size() + " 个条目…");

        ByteArrayOutputStream cd = new ByteArrayOutputStream();
        FileOutputStream fos = new FileOutputStream(outApk);
        Counting out = new Counting(fos);
        for (Item it : items) {
            byte[] nameB = it.name.getBytes("UTF-8");
            CRC32 crc = new CRC32();
            crc.update(it.data);
            byte[] payload;
            if (it.method == 0) {
                payload = it.data;
            } else {
                java.util.zip.Deflater def = new java.util.zip.Deflater(6, true);
                def.setInput(it.data);
                def.finish();
                ByteArrayOutputStream bo = new ByteArrayOutputStream(Math.max(64, it.data.length / 2));
                byte[] buf = new byte[8192];
                while (!def.finished()) {
                    int n = def.deflate(buf);
                    if (n > 0) bo.write(buf, 0, n);
                }
                def.end();
                payload = bo.toByteArray();
            }
            int align = 1;
            if (it.method == 0) {
                align = it.name.endsWith(".so") ? 16384 : (it.name.equals("resources.arsc") ? 4 : 4);
            }
            long cur = out.count;
            int extraLen = 0;
            if (align > 1) {
                long base = cur + 30 + nameB.length;
                int need = (int) ((align - (base % align)) % align);
                extraLen = need < 4 ? need + align : need;
                if (extraLen > 65535) extraLen = 0;
            }
            // local file header
            out.writeInt(0x04034b50);
            out.writeShort(20);
            out.writeShort(0x0800);
            out.writeShort(it.method);
            out.writeShort(dosTime(it.time));
            out.writeShort(dosDate(it.time));
            out.writeInt((int) crc.getValue());
            out.writeInt(payload.length);
            out.writeInt(it.data.length);
            out.writeShort(nameB.length);
            out.writeShort(extraLen);
            out.write(nameB);
            if (extraLen > 0) {
                out.writeShort(0xd935);
                out.writeShort(extraLen - 4);
                out.write(new byte[extraLen - 4]);
            }
            long localOff = cur;
            out.write(payload);

            // central directory record
            ByteArrayOutputStream c = new ByteArrayOutputStream();
            c.write(le32(0x02014b50));
            c.write(le16(20));
            c.write(le16(20));
            c.write(le16(0x0800));
            c.write(le16(it.method));
            c.write(le16(dosTime(it.time)));
            c.write(le16(dosDate(it.time)));
            c.write(le32((int) crc.getValue()));
            c.write(le32(payload.length));
            c.write(le32(it.data.length));
            c.write(le16(nameB.length));
            c.write(le16(0));
            c.write(le16(0));
            c.write(le16(0));
            c.write(le16(0));
            c.write(le32(0));
            c.write(le32((int) localOff));
            c.write(nameB);
            cd.write(c.toByteArray());
        }
        long cdStart = out.count;
        byte[] cdBytes = cd.toByteArray();
        step(p, "计算签名摘要…");

        byte[] digest = v2Digest(outApk, cdStart, cdBytes, cdStart, items.size());
        step(p, "生成签名块…");
        byte[] block = v2Block(digest, key, chain);

        out.write(block);
        out.write(cdBytes);
        // EOCD：真实的中央目录偏移要落在签名块之后（摘要里用的是签名块起点）
        long cdRealStart = cdStart + block.length;
        out.writeInt(0x06054b50);
        out.writeShort(0);
        out.writeShort(0);
        out.writeShort(items.size());
        out.writeShort(items.size());
        out.writeInt(cdBytes.length);
        out.writeInt((int) cdRealStart);
        out.writeShort(0);
        out.flush();
        fos.close();
        step(p, "完成：" + new File(outApk.getAbsolutePath()).length() / 1024 + " KB");
    }

    // ================= 签名块 =================

    private static byte[] eocdBytes(int cdSize, long cdOffset, int count) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(le32(0x06054b50));
        b.write(le16(0));
        b.write(le16(0));
        b.write(le16(count));
        b.write(le16(count));
        b.write(le32(cdSize));
        b.write(le32((int) cdOffset));
        b.write(le16(0));
        return b.toByteArray();
    }

    private static byte[] v2Block(byte[] digest, PrivateKey key, Certificate[] chain) throws Exception {
        // 1) 摘要序列：每项 = 长度前缀(算法ID + 长度前缀(摘要))
        ByteArrayOutputStream algDigest = new ByteArrayOutputStream();
        algDigest.write(le32(SIG_RSA_PKCS1_SHA256));
        algDigest.write(lp(digest));
        ByteArrayOutputStream digestsSeq = new ByteArrayOutputStream();
        digestsSeq.write(lp(algDigest.toByteArray()));

        // 2) 证书序列
        ByteArrayOutputStream certsSeq = new ByteArrayOutputStream();
        for (Certificate c : chain) certsSeq.write(lp(c.getEncoded()));

        // 3) 附加属性（空）
        byte[] attrsSeq = new byte[0];

        ByteArrayOutputStream signedData = new ByteArrayOutputStream();
        signedData.write(lp(digestsSeq.toByteArray()));
        signedData.write(lp(certsSeq.toByteArray()));
        signedData.write(lp(attrsSeq));
        byte[] signed = signedData.toByteArray();

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(key);
        sig.update(signed);
        byte[] sigBytes = sig.sign();

        ByteArrayOutputStream sigAlg = new ByteArrayOutputStream();
        sigAlg.write(le32(SIG_RSA_PKCS1_SHA256));
        sigAlg.write(lp(sigBytes));
        ByteArrayOutputStream sigsSeq = new ByteArrayOutputStream();
        sigsSeq.write(lp(sigAlg.toByteArray()));

        byte[] pub = chain[0].getPublicKey().getEncoded();

        ByteArrayOutputStream signer = new ByteArrayOutputStream();
        signer.write(lp(signed));
        signer.write(lp(sigsSeq.toByteArray()));
        signer.write(lp(pub));
        byte[] signerBytes = signer.toByteArray();

        // v2 值 = 长度前缀(签名者序列)，序列里再逐个长度前缀
        ByteArrayOutputStream v2Value = new ByteArrayOutputStream();
        v2Value.write(lp(lp(signerBytes)));
        byte[] v2 = v2Value.toByteArray();

        ByteArrayOutputStream pair = new ByteArrayOutputStream();
        pair.write(le64(4 + v2.length));
        pair.write(le32(ID_V2));
        pair.write(v2);
        byte[] pairs = pair.toByteArray();

        ByteArrayOutputStream block = new ByteArrayOutputStream();
        int inner = pairs.length + 8 + 16;
        block.write(le64(inner));
        block.write(pairs);
        block.write(le64(inner));
        block.write(MAGIC.getBytes("UTF-8"));
        return block.toByteArray();
    }

    // ================= v2 摘要 =================

    private static byte[] v2Digest(File apk, long entriesEnd, byte[] cd, long blockStart, int count) throws Exception {
        byte[] eocd = eocdBytes(cd.length, blockStart, count);
        java.io.ByteArrayOutputStream chunkDigests = new java.io.ByteArrayOutputStream();
        int total = chunkFile(apk, 0, entriesEnd, chunkDigests);
        total += chunkBytes(cd, chunkDigests);
        total += chunkBytes(eocd, chunkDigests);
        MessageDigest fin = MessageDigest.getInstance("SHA-256");
        fin.update((byte) 0x5a);
        fin.update(le32(total));
        fin.update(chunkDigests.toByteArray());
        return fin.digest();
    }

    /** 按 1MB 分块累计摘要：SHA-256(0xa5, 块长 LE32, 块内容)；返回块数 */
    private static int chunkFile(File f, long off, long len, java.io.ByteArrayOutputStream sink) throws Exception {
        int count = 0;
        if (len <= 0) return 0;
        RandomAccessFile raf = new RandomAccessFile(f, "r");
        raf.seek(off);
        byte[] buf = new byte[CHUNK];
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        long left = len;
        while (left > 0) {
            int n = (int) Math.min(CHUNK, left);
            int read = 0;
            while (read < n) {
                int r = raf.read(buf, read, n - read);
                if (r < 0) break;
                read += r;
            }
            if (read <= 0) break;
            md.reset();
            md.update((byte) 0xa5);
            md.update(le32(read));
            md.update(buf, 0, read);
            sink.write(md.digest());
            count++;
            left -= read;
        }
        raf.close();
        return count;
    }

    private static int chunkBytes(byte[] data, java.io.ByteArrayOutputStream sink) throws Exception {
        int count = 0;
        if (data == null || data.length == 0) return 0;
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        for (int o = 0; o < data.length; o += CHUNK) {
            int n = Math.min(CHUNK, data.length - o);
            md.reset();
            md.update((byte) 0xa5);
            md.update(le32(n));
            md.update(data, o, n);
            sink.write(md.digest());
            count++;
        }
        return count;
    }


    // ================= 工具类 =================

    private static class Item {
        String name;
        byte[] data;
        int method;
        long time;
    }

    private static class Counting {
        final java.io.OutputStream o;
        long count;

        Counting(java.io.OutputStream o) {
            this.o = o;
        }

        void write(byte[] b) throws IOException {
            o.write(b);
            count += b.length;
        }

        void writeInt(int v) throws IOException {
            o.write(le32(v));
            count += 4;
        }

        void writeShort(int v) throws IOException {
            o.write(le16(v));
            count += 2;
        }

        void flush() throws IOException {
            o.flush();
        }
    }

    private static byte[] readAll(ZipFile zf, ZipEntry e) throws IOException {
        java.io.InputStream in = zf.getInputStream(e);
        ByteArrayOutputStream bo = new ByteArrayOutputStream(Math.max(64, (int) e.getSize()));
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toByteArray();
    }

    private static int dosTime(long t) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        if (t > 0) c.setTimeInMillis(t);
        return (c.get(java.util.Calendar.HOUR_OF_DAY) << 11) | (c.get(java.util.Calendar.MINUTE) << 5)
                | (c.get(java.util.Calendar.SECOND) / 2);
    }

    private static int dosDate(long t) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        if (t > 0) c.setTimeInMillis(t);
        return ((c.get(java.util.Calendar.YEAR) - 1980) << 9) | ((c.get(java.util.Calendar.MONTH) + 1) << 5)
                | c.get(java.util.Calendar.DAY_OF_MONTH);
    }

    private static byte[] le16(int v) {
        return new byte[]{(byte) (v & 0xff), (byte) ((v >> 8) & 0xff)};
    }

    private static byte[] le32(int v) {
        return new byte[]{(byte) (v & 0xff), (byte) ((v >> 8) & 0xff), (byte) ((v >> 16) & 0xff), (byte) ((v >> 24) & 0xff)};
    }

    private static byte[] le64(long v) {
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) b[i] = (byte) ((v >> (8 * i)) & 0xff);
        return b;
    }

    private static byte[] lp(byte[] b) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(le32(b.length));
        o.write(b);
        return o.toByteArray();
    }

    private static byte[] concat(byte[]... arr) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] a : arr) o.write(a, 0, a.length);
        return o.toByteArray();
    }

    private static void step(Progress p, String s) {
        if (p != null) p.onStep(s);
    }
}