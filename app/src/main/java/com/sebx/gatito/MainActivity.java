package com.sebx.gatito;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.webkit.*;
import android.widget.Toast;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
  static final String HOST = "gatito-keys-34cdfcb1.base44.app";

  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    if (android.os.Build.VERSION.SDK_INT >= 33)
      requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
    WebView web = new WebView(this);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        return !HOST.equals(r.getUrl().getHost());
      }
    });
    web.addJavascriptInterface(new Bridge(), "Android");
    setContentView(web);
    web.loadUrl("https://" + HOST + "/panel.html");
  }

  void say(String text) { runOnUiThread(() -> Toast.makeText(this, text, Toast.LENGTH_LONG).show()); }

  class Bridge {
    @JavascriptInterface public void start() {
      if (!Shizuku.pingBinder()) { say("Abre Shizuku y actívalo primero"); return; }
      if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
        Shizuku.requestPermission(1);
        say("Da el permiso y vuelve a tocar Activar");
        return;
      }
      startForegroundService(new Intent(MainActivity.this, KeyService.class));
      say("Gatito activado");
    }
    @JavascriptInterface public void stop() {
      stopService(new Intent(MainActivity.this, KeyService.class));
      say("Gatito detenido");
    }
    @JavascriptInterface public void test() {
      if (KeyService.running == null) say("Primero toca Activar");
      else KeyService.running.test();
    }
    @JavascriptInterface public void copy(String url) {
      getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("overlay", url));
      say("Enlace copiado");
    }
  }
}
