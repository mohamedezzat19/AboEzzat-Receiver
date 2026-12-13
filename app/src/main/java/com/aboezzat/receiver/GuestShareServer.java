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
    private static final long MAX_UPLOAD = 1024L * 1024L * 1024L;
    private final Context context;
    private volatile boolean running = true;
    private ServerSocket server;

    GuestShareServer(Context context) { this.context = context.getApplicationContext(); }

    static String issueToken(Context context) {
        byte[] bytes = new byte[24];
        new SecureRandom().nextBytes(bytes);
        String token = Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        SharedPreferences prefs = context.getSharedPreferences("GuestSharePortal", Context.MODE_PRIVATE);
        // Completed upload markers belong to the previous QR session. Remove only those
        // markers; keep partial-file metadata so interrupted transfers are not destroyed.
        SharedPreferences.Editor cleanup = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith("done_") || key.startsWith("size_")) cleanup.remove(key);
        }
        cleanup.putString("token", token).remove("expires").putInt("uploads", 0).apply();
        return token;
    }

    static boolean isValid(Context context, String token) {
        SharedPreferences p = context.getSharedPreferences("GuestSharePortal", Context.MODE_PRIVATE);
        // A QR session remains valid until the Receiver sharing screen is closed.
        // Upload duration and count must not invalidate an active transfer session.
        return token != null && !token.isEmpty() && token.equals(p.getString("token", ""));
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
            SharedPreferences prefs = context.getSharedPreferences("GuestSharePortal", Context.MODE_PRIVATE);
            if ("GET".equals(method) && "/upload-status".equals(path[0])) {
                String id = parameter(query, "id");
                if (!validUploadId(id)) { respond(s,"400 Bad Request","application/json","{\"error\":\"invalid_id\"}"); return; }
                boolean done = prefs.getBoolean("done_" + id, false);
                File dir = new File(context.getFilesDir(), "internal_share/incoming");
                File partial = new File(dir, "guest_resume_" + id + ".part");
                long offset = done ? parseLong(prefs.getString("size_" + id, "0"), 0L) : (partial.isFile() ? partial.length() : 0L);
                respond(s,"200 OK","application/json; charset=utf-8","{\"ok\":true,\"done\":"+done+",\"offset\":"+offset+"}");
                return;
            }
            // Zero-byte files need an explicit finalize request because an empty
            // chunk is not accepted by the normal chunk endpoint.
            if ("POST".equals(method) && "/upload-empty".equals(path[0]) && length == 0) {
                String id = parameter(query, "id");
                if (!validUploadId(id)) { respond(s,"400 Bad Request","text/plain","Invalid upload id"); return; }
                String name = safeName(parameter(query, "name"));
                if (prefs.getBoolean("done_" + id, false)) {
                    respond(s,"200 OK","application/json; charset=utf-8","{\"ok\":true,\"done\":true,\"offset\":0}");
                    return;
                }
                File dir = new File(context.getFilesDir(), "internal_share/incoming");
                if (!dir.exists() && !dir.mkdirs()) { respond(s,"507 Insufficient Storage","text/plain","Cannot create inbox"); return; }
                File dest = new File(dir, System.currentTimeMillis() + "_" + name);
                if (!dest.createNewFile()) { respond(s,"507 Insufficient Storage","text/plain","Could not save empty file"); return; }
                prefs.edit().putBoolean("done_" + id, true).putString("size_" + id, "0")
                        .remove("total_" + id).remove("name_" + id).apply();
                prefs.edit().putInt("uploads", prefs.getInt("uploads", 0) + 1).apply();
                ReceiverServerService.notifyShareProgress(context, name, 0L, 0L, true);
                respond(s,"200 OK","application/json; charset=utf-8","{\"ok\":true,\"done\":true,\"offset\":0}");
                return;
            }
            if (!"POST".equals(method) || !"/upload".equals(path[0]) || length < 1 || length > 4 * 1024 * 1024) {
                respond(s,"400 Bad Request","text/plain","Invalid upload chunk"); return;
            }
            String id = parameter(query, "id");
            if (!validUploadId(id)) { respond(s,"400 Bad Request","text/plain","Invalid upload id"); return; }
            String name = safeName(parameter(query, "name"));
            long total = parseLong(parameter(query, "total"), -1L);
            long offset = parseLong(parameter(query, "offset"), -1L);
            if (total < 1 || total > MAX_UPLOAD || offset < 0 || offset + length > total) {
                respond(s,"400 Bad Request","text/plain","Invalid upload range"); return;
            }
            if (prefs.getBoolean("done_" + id, false)) {
                respond(s,"200 OK","application/json; charset=utf-8","{\"ok\":true,\"done\":true,\"offset\":"+total+"}"); return;
            }
            String metaTotal = prefs.getString("total_" + id, "");
            String metaName = prefs.getString("name_" + id, "");
            if ((!metaTotal.isEmpty() && !metaTotal.equals(String.valueOf(total))) ||
                    (!metaName.isEmpty() && !metaName.equals(name))) {
                respond(s,"409 Conflict","text/plain","Upload metadata mismatch"); return;
            }
            File dir = new File(context.getFilesDir(), "internal_share/incoming");
            if (!dir.exists() && !dir.mkdirs()) { respond(s,"507 Insufficient Storage","text/plain","Cannot create inbox"); return; }
            File temp = new File(dir, "guest_resume_" + id + ".part");
            long current = temp.isFile() ? temp.length() : 0L;
            if (offset > current) { respond(s,"409 Conflict","application/json","{\"error\":\"offset_mismatch\",\"offset\":"+current+"}"); return; }
            if (offset < current) {
                if (offset + length > current) { respond(s,"409 Conflict","application/json","{\"error\":\"overlap\",\"offset\":"+current+"}"); return; }
                try (RandomAccessFile existing = new RandomAccessFile(temp, "r")) {
                    existing.seek(offset);
                    byte[] expected = new byte[8192];
                    byte[] received = new byte[8192];
                    int remaining = length;
                    while (remaining > 0) {
                        int count = Math.min(expected.length, remaining);
                        existing.readFully(expected, 0, count);
                        readFully(in, received, count);
                        for (int i = 0; i < count; i++) if (expected[i] != received[i]) throw new IOException("Conflicting retry chunk");
                        remaining -= count;
                    }
                }
            } else {
                prefs.edit().putString("total_" + id, String.valueOf(total)).putString("name_" + id, name).apply();
                if (current == 0L) ReceiverServerService.notifyShareProgress(context, name, 0L, total, false);
                try (FileOutputStream out = new FileOutputStream(temp, true)) {
                    byte[] buffer = new byte[64 * 1024];
                    int remaining = length;
                    while (remaining > 0) {
                        int n = in.read(buffer, 0, Math.min(buffer.length, remaining));
                        if (n < 0) throw new EOFException("Incomplete upload chunk");
                        out.write(buffer, 0, n);
                        remaining -= n;
                    }
                    out.getFD().sync();
                }
                long now = temp.length();
                ReceiverServerService.notifyShareProgress(context, name, now, total, false);
            }
            long written = temp.length();
            if (written == total) {
                File dest = new File(dir, System.currentTimeMillis() + "_" + name);
                if (!temp.renameTo(dest)) { respond(s,"507 Insufficient Storage","text/plain","Could not save file"); return; }
                prefs.edit().putBoolean("done_" + id, true).putString("size_" + id, String.valueOf(total)).remove("total_" + id).remove("name_" + id).apply();
                ReceiverServerService.notifyShareProgress(context, name, total, total, true);
                prefs.edit().putInt("uploads", prefs.getInt("uploads", 0) + 1).apply();
                respond(s,"200 OK","application/json; charset=utf-8","{\"ok\":true,\"done\":true,\"offset\":"+written+"}");
            } else {
                respond(s,"200 OK","application/json; charset=utf-8","{\"ok\":true,\"done\":false,\"offset\":"+written+"}");
            }
        } catch (Exception e) {
            android.util.Log.w("GuestShare", "Upload failed", e);
        }
    }

    private static boolean validUploadId(String id) { return id != null && id.matches("[A-Za-z0-9_-]{16,80}"); }
    private static long parseLong(String value, long fallback) {
        try { return Long.parseLong(value); } catch (Exception ignored) { return fallback; }
    }
    private static int readFully(InputStream in, byte[] buffer, int length) throws IOException {
        int done = 0;
        while (done < length) {
            int n = in.read(buffer, done, length - done);
            if (n < 0) throw new EOFException("Incomplete retry chunk");
            done += n;
        }
        return done;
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
        return "<!doctype html><html lang='ar' dir='rtl'><meta name='viewport' content='width=device-width,initial-scale=1'><meta charset='utf-8'><title>AboEzzat Share</title><style>*{box-sizing:border-box}body{margin:0;background:radial-gradient(ellipse at top,#244f91,#09172f 70%);color:#fff;font:17px system-ui;min-height:100vh;display:grid;place-items:center;padding:18px}.card{width:min(650px,100%);background:#ffffff12;border:1px solid #69d9ef66;border-radius:26px;padding:clamp(20px,5vw,32px);box-shadow:0 24px 80px #0006}h1{margin:0 0 8px;font-size:27px}.muted{color:#bfd3ec}.drop{display:block;margin:24px 0 14px;padding:30px 16px;border:2px dashed #65d7ee;border-radius:18px;text-align:center;cursor:pointer;background:#ffffff08}.drop.over{background:#1a7090aa;border-color:#fff}input{display:none}button{width:100%;padding:16px;border:0;border-radius:14px;background:linear-gradient(100deg,#64e0ed,#47a8ee);color:#06203b;font-size:18px;font-weight:800}button:disabled{opacity:.45}.cancel{margin-top:9px;background:#813f5b;color:white}#status{margin-top:18px;white-space:pre-wrap;min-height:26px}.file{margin:10px 0;padding:10px 12px;border-radius:12px;background:#ffffff10;color:#e7f4ff;overflow-wrap:anywhere}.bar{height:9px;background:#ffffff20;border-radius:20px;overflow:hidden;margin-top:12px}.fill{height:100%;width:0;background:#5be0d0;transition:width .12s}.small{font-size:13px;color:#a9c3df;margin-top:12px}</style><main class='card'><h1>AboEzzat Share</h1><p class='muted'>إرسال الملفات إلى Receiver مباشرة من المتصفح</p><label class='drop' id='drop' for='files'>＋<br><b>اختر الملفات</b><br><span class='small'>يمكنك اختيار أكثر من ملف أو سحب الملفات إلى هنا</span></label><input id='files' type='file' multiple><div id='list'></div><button id='send' disabled>إرسال الملفات</button><button id='cancel' class='cancel' hidden>إلغاء الإرسال</button><div class='bar'><div class='fill' id='fill'></div></div><div id='status' class='muted'>الرابط يفضل شغال طول ما شاشة الاستقبال مفتوحة.</div><div class='small'>تقدر تبعت أكتر من ملف. الرابط يفضل شغال لحد ما تقفل شاشة الاستقبال.</div></main><script>const t='"+token+"',f=document.querySelector('#files'),b=document.querySelector('#send'),c=document.querySelector('#cancel'),l=document.querySelector('#list'),s=document.querySelector('#status'),fill=document.querySelector('#fill'),drop=document.querySelector('#drop');let chosen=[],activeXhr=null,cancelled=false;function selectFiles(files){if(activeXhr)return;chosen=[...files];l.replaceChildren();chosen.forEach(x=>{const row=document.createElement('div');row.className='file';row.textContent=x.name+' · '+(x.size/1048576).toFixed(2)+' MB';l.appendChild(row)});b.disabled=!chosen.length;fill.style.width='0%'}f.onchange=()=>selectFiles(f.files);['dragenter','dragover'].forEach(e=>drop.addEventListener(e,x=>{x.preventDefault();drop.classList.add('over')}));['dragleave','drop'].forEach(e=>drop.addEventListener(e,x=>{x.preventDefault();drop.classList.remove('over')}));drop.addEventListener('drop',e=>selectFiles(e.dataTransfer.files));async function upload(file,base,total){const key='abo_resume_'+t+'_'+file.name+'_'+file.size+'_'+file.lastModified;let id=localStorage.getItem(key);if(!id){id=(crypto.randomUUID?crypto.randomUUID():Date.now().toString(36)+Math.random().toString(36).slice(2)+Math.random().toString(36).slice(2)).replace(/[^A-Za-z0-9_-]/g,'');localStorage.setItem(key,id)}async function status(){const r=await fetch('/upload-status?t='+encodeURIComponent(t)+'&id='+encodeURIComponent(id),{cache:'no-store'});if(!r.ok)throw Error('تعذر معرفة حالة الرفع');return r.json()}let state=await status();if(state.done){localStorage.removeItem(key);return}if(file.size===0){const r=await fetch('/upload-empty?t='+encodeURIComponent(t)+'&id='+encodeURIComponent(id)+'&name='+encodeURIComponent(file.name),{method:'POST',headers:{'Content-Length':'0'},cache:'no-store'});if(!r.ok)throw Error('تعذر حفظ الملف الفارغ');const result=await r.json();if(!result.done)throw Error('لم يكتمل حفظ الملف الفارغ');localStorage.removeItem(key);return}let offset=Number(state.offset)||0;while(offset<file.size){if(cancelled)throw Error('تم إلغاء الإرسال');const end=Math.min(offset+4*1024*1024,file.size),chunk=file.slice(offset,end);let attempts=0,accepted=false;while(!accepted&&attempts<5){attempts++;try{await new Promise((resolve,reject)=>{const xhr=new XMLHttpRequest();activeXhr=xhr;xhr.open('POST','/upload?t='+encodeURIComponent(t)+'&id='+encodeURIComponent(id)+'&name='+encodeURIComponent(file.name)+'&total='+file.size+'&offset='+offset);xhr.setRequestHeader('Content-Type','application/octet-stream');xhr.upload.onprogress=e=>{if(e.lengthComputable){const pct=Math.round((offset+e.loaded)/file.size*100);s.textContent='جارٍ استكمال '+file.name+' · '+pct+'%';fill.style.width=Math.min(99,Math.round((base+offset+e.loaded)/total*100))+'%'}};xhr.onload=()=>{activeXhr=null;if(xhr.status>=200&&xhr.status<300){try{const data=JSON.parse(xhr.responseText);offset=Number(data.offset)||end;resolve()}catch(e){reject(e)}}else reject(Error(xhr.responseText||'HTTP '+xhr.status))};xhr.onerror=()=>{activeXhr=null;reject(Error('انقطع الاتصال'))};xhr.onabort=()=>{activeXhr=null;reject(Error('تم إلغاء الإرسال'))};xhr.send(chunk)});accepted=true}catch(e){if(cancelled)throw e;if(attempts>=5)throw e;await new Promise(r=>setTimeout(r,700*attempts));state=await status();if(state.done){offset=file.size;accepted=true}else offset=Number(state.offset)||0}}}localStorage.removeItem(key)}c.onclick=()=>{cancelled=true;if(activeXhr)activeXhr.abort()};b.onclick=async()=>{if(!chosen.length)return;cancelled=false;b.disabled=true;c.hidden=false;f.disabled=true;let sent=0;const batch=[...chosen],total=Math.max(1,batch.reduce((n,x)=>n+x.size,0));for(const x of batch){if(cancelled)break;s.textContent='جارٍ إرسال '+x.name;try{await upload(x,sent,total);sent+=x.size;fill.style.width=Math.round(sent/total*100)+'%';s.textContent='تم إرسال '+x.name+' ✓'}catch(e){if(cancelled||e.message==='تم إلغاء الإرسال'){s.textContent='تم إلغاء الإرسال';break}s.textContent='تعذر إرسال '+x.name+': '+e.message;break}}if(!cancelled&&sent===total){fill.style.width='100%';s.textContent='اكتمل إرسال جميع الملفات ✓';f.value='';chosen=[];l.replaceChildren()}b.disabled=!chosen.length;c.hidden=true;f.disabled=false;activeXhr=null};</script></html>";
    }}
