package com.aboezzat.receiver;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/** Short-lived, token-protected browser upload portal for guests on the local network. */
final class GuestShareServer implements Runnable {
    static final int PORT = 8083;
    private static final long TOKEN_LIFETIME = 15L * 60L * 1000L;
    private static final long MAX_UPLOAD = 1024L * 1024L * 1024L;
    private final Context context;
    private volatile boolean running = true;
    private ServerSocket server;

    GuestShareServer(Context context) { this.context = context.getApplicationContext(); }

    static String issueToken(Context context) {
        byte[] bytes = new byte[24];
        new SecureRandom().nextBytes(bytes);
        String token = Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        context.getSharedPreferences("GuestSharePortal", Context.MODE_PRIVATE).edit()
                .putString("token", token).putLong("expires", System.currentTimeMillis() + TOKEN_LIFETIME)
                .putInt("uploads", 0).apply();
        return token;
    }

    static boolean isValid(Context context, String token) {
        SharedPreferences p = context.getSharedPreferences("GuestSharePortal", Context.MODE_PRIVATE);
        return token != null && token.equals(p.getString("token", ""))
                && System.currentTimeMillis() < p.getLong("expires", 0L)
                && p.getInt("uploads", 0) < 50;
    }

    static void revoke(Context context) {
        context.getSharedPreferences("GuestSharePortal", Context.MODE_PRIVATE).edit()
                .remove("token").remove("expires").apply();
    }

    void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Exception ignored) {}
    }

    @Override public void run() {
        try (ServerSocket listener = new ServerSocket()) {
            server = listener;
            listener.setReuseAddress(true);
            listener.bind(new InetSocketAddress(PORT), 8);
            while (running) {
                try { Socket client = listener.accept(); client.setSoTimeout(120000); handle(client); }
                catch (SocketException closed) { if (running) android.util.Log.w("GuestShare", "Listener socket closed", closed); }
                catch (Exception e) { android.util.Log.w("GuestShare", "Guest request failed", e); }
            }
        } catch (Exception e) {
            android.util.Log.e("GuestShare", "Could not start guest upload portal on " + PORT, e);
        }
    }

    private void handle(Socket socket) {
        try (Socket s = socket) {
            InputStream in = s.getInputStream();
            String request = line(in);
            if (request == null) return;
            String[] parts = request.split(" ", 3);
            if (parts.length < 2) { respond(s, "400 Bad Request", "text/plain", "Bad request"); return; }
            String method = parts[0], target = parts[1];
            int length = -1;
            String type = "";
            String header;
            int headers = 0;
            while ((header = line(in)) != null && !header.isEmpty()) {
                if (++headers > 32 || header.length() > 4096) { respond(s,"431 Request Header Fields Too Large","text/plain","Headers too large"); return; }
                int colon = header.indexOf(':');
                if (colon > 0) {
                    String key = header.substring(0, colon).trim();
                    String value = header.substring(colon + 1).trim();
                    if ("Content-Length".equalsIgnoreCase(key)) {
                        if (length != -1 || !value.matches("[0-9]{1,12}")) { respond(s,"400 Bad Request","text/plain","Invalid length"); return; }
                        length = Integer.parseInt(value);
                    } else if ("Content-Type".equalsIgnoreCase(key)) type = value;
                    else if ("Transfer-Encoding".equalsIgnoreCase(key)) { respond(s,"400 Bad Request","text/plain","Chunked uploads are not supported"); return; }
                }
            }
            String[] path = target.split("\\?", 2);
            String query = path.length > 1 ? path[1] : "";
            String token = parameter(query, "t");
            if (!isValid(context, token)) { respond(s,"403 Forbidden","text/plain","انتهت صلاحية رابط الاستقبال. أنشئ رابطًا جديدًا من Receiver."); return; }
            if ("GET".equals(method) && ("/".equals(path[0]) || "/index.html".equals(path[0]))) {
                respond(s,"200 OK","text/html; charset=utf-8", page(token)); return;
            }
            if (!"POST".equals(method) || !"/upload".equals(path[0]) || length < 1 || length > MAX_UPLOAD) {
                respond(s,"400 Bad Request","text/plain","Invalid upload request"); return;
            }
            String name = safeName(parameter(query, "name"));
            File dir = new File(context.getFilesDir(), "internal_share/incoming");
            if (!dir.exists() && !dir.mkdirs()) { respond(s,"507 Insufficient Storage","text/plain","Cannot create inbox"); return; }
            File temp = File.createTempFile("guest_", ".part", dir);
            long written = 0;
            try (FileOutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[64 * 1024];
                while (written < length) {
                    int n = in.read(buffer, 0, (int)Math.min(buffer.length, length - written));
                    if (n < 0) throw new EOFException("Incomplete upload");
                    out.write(buffer, 0, n); written += n;
                }
                out.getFD().sync();
            } catch (Exception e) { temp.delete(); throw e; }
            File dest = new File(dir, System.currentTimeMillis() + "_" + name);
            if (!temp.renameTo(dest)) { temp.delete(); respond(s,"507 Insufficient Storage","text/plain","Could not save file"); return; }
            SharedPreferences p = context.getSharedPreferences("GuestSharePortal", Context.MODE_PRIVATE);
            p.edit().putInt("uploads", p.getInt("uploads", 0) + 1).apply();
            respond(s,"200 OK","application/json; charset=utf-8","{\"ok\":true,\"name\":\""+json(name)+"\",\"size\":"+written+"}");
        } catch (Exception e) {
            android.util.Log.w("GuestShare", "Upload failed", e);
        }
    }

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1 && c != '\n') { if (c != '\r') { if (b.size() > 8192) throw new IOException("Line too long"); b.write(c); } }
        if (c == -1 && b.size() == 0) return null;
        return new String(b.toByteArray(), StandardCharsets.UTF_8);
    }
    private static String parameter(String q, String key) throws Exception {
        for (String item : q.split("&")) { String[] p = item.split("=",2); if (p.length==2 && key.equals(URLDecoder.decode(p[0],"UTF-8"))) return URLDecoder.decode(p[1],"UTF-8"); }
        return "";
    }
    private static String safeName(String value) throws IOException {
        if (value == null || value.trim().isEmpty() || value.length() > 220 || value.contains("/") || value.contains("\\") || value.equals(".") || value.equals("..")) throw new IOException("Invalid file name");
        String clean = value.replaceAll("[\\p{Cntrl}]", "_").trim();
        if (clean.isEmpty()) throw new IOException("Invalid file name");
        return clean;
    }
    private static String json(String s) { return s.replace("\\","\\\\").replace("\"","\\\"").replace("\n"," "); }
    private static void respond(Socket s, String status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        OutputStream out = s.getOutputStream();
        out.write(("HTTP/1.1 "+status+"\r\nContent-Type: "+type+"\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nAccess-Control-Allow-Origin: null\r\nConnection: close\r\nContent-Length: "+bytes.length+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(bytes); out.flush();
    }
    private static String page(String token) {
        return "<!doctype html><html lang='ar' dir='rtl'><meta name='viewport' content='width=device-width,initial-scale=1'><meta charset='utf-8'><title>AboEzzat Share</title><style>*{box-sizing:border-box}body{margin:0;background:linear-gradient(145deg,#102b59,#071329);color:#fff;font:17px system-ui;min-height:100vh;display:grid;place-items:center;padding:20px}.card{width:min(620px,100%);background:#ffffff12;border:1px solid #69d9ef66;border-radius:26px;padding:28px;box-shadow:0 24px 80px #0006}h1{margin:0 0 8px;font-size:27px}.muted{color:#bfd3ec}label{display:block;margin:24px 0 14px;padding:22px;border:2px dashed #65d7ee;border-radius:18px;text-align:center;cursor:pointer}input{display:none}button{width:100%;padding:16px;border:0;border-radius:14px;background:#48c8e5;color:#06203b;font-size:18px;font-weight:800}button:disabled{opacity:.45}#status{margin-top:18px;white-space:pre-wrap}.file{margin:12px 0;color:#d9edff}</style><main class='card'><h1>AboEzzat Share</h1><p class='muted'>إرسال الملفات إلى Receiver مباشرة من المتصفح</p><label for='files'>＋<br>اضغط لاختيار الملفات</label><input id='files' type='file' multiple><div id='list'></div><button id='send' disabled>إرسال الملفات</button><div id='status' class='muted'>الرابط صالح لمدة 15 دقيقة.</div></main><script>const t='"+token+"',f=document.querySelector('#files'),b=document.querySelector('#send'),l=document.querySelector('#list'),s=document.querySelector('#status');f.onchange=()=>{l.innerHTML=[...f.files].map(x=>'<div class=file>'+x.name+' · '+(x.size/1048576).toFixed(2)+' MB</div>').join('');b.disabled=!f.files.length};b.onclick=async()=>{b.disabled=true;for(const x of f.files){s.textContent='جارٍ إرسال '+x.name;try{const r=await fetch('/upload?t='+encodeURIComponent(t)+'&name='+encodeURIComponent(x.name),{method:'POST',headers:{'Content-Type':'application/octet-stream'},body:x});if(!r.ok)throw Error(await r.text());s.textContent+=' ✓ تم الإرسال'}catch(e){s.textContent='تعذر إرسال '+x.name+': '+e.message;b.disabled=false;return}}s.textContent='اكتمل إرسال الملفات';f.value='';l.innerHTML=''};</script></html>";
    }
}
