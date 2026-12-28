package id.benkemad.bukukas;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.AtomicFile;
import android.util.Base64;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Satu layar WebView yang membuka halaman di assets. Aplikasi ini tidak punya izin internet. */
public class MainActivity extends Activity {
    private static final String TAG = "BukuKas";
    /** Domain khusus dari Google untuk isi lokal, tidak pernah dibuka lewat jaringan. */
    private static final String HOST = "appassets.androidplatform.net";
    private static final int REQ_SAVE = 1;
    private static final int REQ_OPEN = 2;

    /** Isi file yang menunggu lokasi simpan. Static supaya tetap ada kalau layar dibuat ulang. */
    private static byte[] pending;

    private WebView web;
    private ValueCallback<Uri[]> picker;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.paper));
        View top = new View(this);
        top.setBackgroundColor(getColor(R.color.note));
        View bottom = new View(this);
        web = new WebView(this);
        root.addView(top, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0));
        root.addView(web, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(bottom, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0));
        setContentView(root);
        fitSystemBars(root, top, bottom);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        web.setBackgroundColor(getColor(R.color.note));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.addJavascriptInterface(new Bridge(), "Kas");
        web.setWebViewClient(new LocalClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = cb;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                try {
                    startActivityForResult(i, REQ_OPEN);
                    return true;
                } catch (ActivityNotFoundException e) {
                    picker = null;
                    return false;
                }
            }
        });
        web.loadUrl("https://" + HOST + "/index.html");
    }

    /** Android 15 ke atas menggambar aplikasi sampai ke tepi layar, jadi sisakan ruang untuk bar sistem dan keyboard. */
    private void fitSystemBars(View root, View top, View bottom) {
        if (Build.VERSION.SDK_INT < 35) return;
        root.setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets bars = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            int ime = in.getInsets(WindowInsets.Type.ime()).bottom;
            setHeight(top, bars.top);
            setHeight(bottom, Math.max(bars.bottom, ime));
            v.setPadding(bars.left, 0, bars.right, 0);
            return WindowInsets.CONSUMED;
        });
    }

    private static void setHeight(View v, int h) {
        if (v.getLayoutParams().height == h) return;
        v.getLayoutParams().height = h;
        v.requestLayout();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.goBack?goBack():false", r -> {
            if (!"true".equals(r)) finish();
        });
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (req == REQ_OPEN && picker != null) {
            picker.onReceiveValue(uri == null ? null : new Uri[]{uri});
            picker = null;
        } else if (req == REQ_SAVE) {
            boolean ok = false;
            byte[] bytes = pending;
            pending = null;
            if (uri != null && bytes != null) {
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    if (out != null) {
                        out.write(bytes);
                        ok = true;
                    }
                } catch (IOException | SecurityException e) {
                    Log.e(TAG, "Gagal menulis file", e);
                }
            }
            web.evaluateJavascript("window.onFileSaved&&onFileSaved(" + ok + "," + (uri != null) + ")", null);
        }
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    /** Melayani semua permintaan dari assets. Permintaan ke alamat lain selalu ditolak. */
    private class LocalClient extends WebViewClient {
        private final Map<String, String> types = new HashMap<>();

        LocalClient() {
            types.put("html", "text/html");
            types.put("css", "text/css");
            types.put("js", "text/javascript");
            types.put("woff2", "font/woff2");
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            String path = u.getPath() == null ? "" : u.getPath().substring(1);
            String ext = path.substring(path.lastIndexOf('.') + 1);
            if (HOST.equals(u.getHost()) && types.containsKey(ext)) {
                try {
                    String charset = ext.equals("woff2") ? null : "utf-8";
                    return new WebResourceResponse(types.get(ext), charset, getAssets().open(path));
                } catch (IOException e) {
                    Log.w(TAG, "Tidak ada di assets: " + path);
                }
            }
            return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            return !HOST.equals(r.getUrl().getHost());
        }
    }

    /** Dipanggil dari app.js sebagai window.Kas. */
    private class Bridge {
        private final File dir = new File(getFilesDir(), "kas");

        /** Semua dokumen sebagai satu objek JSON: {"settings":{...},"2026-12":{...}}. */
        @JavascriptInterface
        public synchronized String load() {
            JSONObject all = new JSONObject();
            File[] files = dir.listFiles((d, n) -> n.endsWith(".json"));
            if (files != null) {
                for (File f : files) {
                    String id = f.getName().substring(0, f.getName().length() - 5);
                    try {
                        all.put(id, new JSONObject(new String(new AtomicFile(f).readFully(), StandardCharsets.UTF_8)));
                    } catch (IOException | JSONException e) {
                        Log.e(TAG, "File rusak disisihkan: " + id, e);
                        f.renameTo(new File(dir, id + ".rusak-" + System.currentTimeMillis()));
                    }
                }
            }
            return all.toString();
        }

        /** Menulis satu dokumen secara utuh. File lama tetap ada kalau penulisan gagal di tengah jalan. */
        @JavascriptInterface
        public synchronized boolean put(String id, String json) {
            if (!id.matches("settings|\\d{4}-\\d\\d") || !(dir.isDirectory() || dir.mkdirs())) return false;
            AtomicFile f = new AtomicFile(new File(dir, id + ".json"));
            FileOutputStream out = null;
            try {
                out = f.startWrite();
                out.write(json.getBytes(StandardCharsets.UTF_8));
                f.finishWrite(out);
                return true;
            } catch (IOException e) {
                Log.e(TAG, "Gagal menyimpan " + id, e);
                if (out != null) f.failWrite(out);
                return false;
            }
        }

        /** Membuka pemilih lokasi Android, lalu menulis file ke lokasi yang dipilih. */
        @JavascriptInterface
        public void save(String name, String mime, String base64) {
            byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
            runOnUiThread(() -> {
                pending = bytes;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name);
                try {
                    startActivityForResult(i, REQ_SAVE);
                } catch (ActivityNotFoundException e) {
                    pending = null;
                    web.evaluateJavascript("window.onFileSaved&&onFileSaved(false,true)", null);
                }
            });
        }

        @JavascriptInterface
        public void copy(String text) {
            runOnUiThread(() -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Rekap", text)));
        }
    }
}
