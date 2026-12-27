package com.sebx.gatito;

import android.app.*;
import android.content.Intent;
import android.os.IBinder;
import java.io.*;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;
import rikka.shizuku.Shizuku;

public class KeyService extends Service {
  static volatile KeyService running;
  private WebSocketServer server;
  private Process process;

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public int onStartCommand(Intent intent, int flags, int id) {
    getSystemService(NotificationManager.class).createNotificationChannel(
        new NotificationChannel("g", "Gatito Keys", NotificationManager.IMPORTANCE_LOW));
    startForeground(1, new Notification.Builder(this, "g")
        .setSmallIcon(android.R.drawable.ic_menu_edit)
        .setContentTitle("Gatito Keys activo")
        .setContentText("Detenlo antes de escribir contraseñas").build());
    if (running != null) return START_NOT_STICKY;
    running = this;

    // Solo acepta conexiones de este teléfono y de la web del gatito
    server = new WebSocketServer(new InetSocketAddress("127.0.0.1", 8765)) {
      public void onOpen(WebSocket c, ClientHandshake h) {
        if (!("https://" + MainActivity.HOST).equals(h.getFieldValue("Origin"))) c.close();
      }
      public void onClose(WebSocket c, int code, String reason, boolean remote) {}
      public void onMessage(WebSocket c, String m) {}
      public void onError(WebSocket c, Exception e) {}
      public void onStart() {}
    };
    server.setReuseAddr(true);
    server.start();
    new Thread(this::read).start();
    return START_NOT_STICKY;
  }

  private void send(String json) {
    try { server.broadcast(json); } catch (Exception ignored) {}
  }

  private void key(String type, String code) {
    send("{\"type\":\"" + type + "\",\"code\":\"" + code + "\"}");
  }

  private void read() {
    try {
      Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
      m.setAccessible(true);
      process = (Process) m.invoke(null, new String[]{"getevent", "-ql"}, null, null);
      BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream()));
      int dx = 0, dy = 0;
      long last = 0;
      String line;
      while ((line = in.readLine()) != null) {
        String[] p = line.trim().split("\\s+");
        int i = 0;
        while (i < p.length && !p[i].startsWith("EV_")) i++;
        if (i + 2 >= p.length) continue;
        String type = p[i], name = p[i + 1], value = p[i + 2];
        if (type.equals("EV_REL")) {
          if (name.equals("REL_X")) dx += (int) Long.parseLong(value, 16);
          if (name.equals("REL_Y")) dy += (int) Long.parseLong(value, 16);
        } else if (type.equals("EV_KEY")) {
          if (name.equals("BTN_MOUSE") || name.equals("BTN_LEFT") || name.equals("BTN_RIGHT")) {
            if (value.equals("DOWN")) send("{\"type\":\"click\",\"button\":" + (name.equals("BTN_RIGHT") ? 2 : 0) + "}");
          } else {
            String code = code(name);
            if (code != null && value.equals("DOWN")) key("down", code);
            if (code != null && value.equals("UP")) key("up", code);
          }
        } else if (type.equals("EV_SYN") && (dx != 0 || dy != 0) && System.currentTimeMillis() - last > 30) {
          send("{\"type\":\"move\",\"dx\":" + dx + ",\"dy\":" + dy + "}");
          dx = 0;
          dy = 0;
          last = System.currentTimeMillis();
        }
      }
    } catch (Exception e) {
      android.util.Log.e("Gatito", "getevent", e);
    }
  }

  // KEY_W -> KeyW, el mismo nombre que usa la web
  private static String code(String n) {
    if (!n.startsWith("KEY_")) return null;
    String k = n.substring(4);
    if (k.matches("[A-Z]")) return "Key" + k;
    if (k.matches("[0-9]")) return "Digit" + k;
    switch (k) {
      case "ESC": return "Escape";
      case "TAB": return "Tab";
      case "CAPSLOCK": return "CapsLock";
      case "SPACE": return "Space";
      case "LEFTSHIFT": return "ShiftLeft";
      case "LEFTCTRL": return "ControlLeft";
      case "LEFTALT": return "AltLeft";
      default: return null;
    }
  }

  void test() {
    new Thread(() -> {
      for (String c : new String[]{"KeyW", "KeyA", "KeyS", "KeyD", "Space"}) {
        key("down", c);
        send("{\"type\":\"click\",\"button\":0}");
        send("{\"type\":\"move\",\"dx\":40,\"dy\":20}");
        try { Thread.sleep(250); } catch (InterruptedException e) { return; }
        key("up", c);
      }
    }).start();
  }

  @Override public void onDestroy() {
    running = null;
    if (process != null) process.destroy();
    try { if (server != null) server.stop(500); } catch (Exception ignored) {}
  }
}
