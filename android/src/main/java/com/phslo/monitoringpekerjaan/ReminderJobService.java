package com.phslo.monitoringpekerjaan;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Pengingat permohonan SLO: memeriksa web app (?api=reminders) secara berkala dan menampilkan
 * notifikasi untuk proyek yang foto ujinya ≤ H-2 sementara tanggal permohonan belum diisi.
 * Setiap proyek diingatkan paling banyak sekali per hari.
 */
public class ReminderJobService extends JobService {

    static final String PREFS = "monitoring_app";
    static final String KEY_EXEC = "exec_url";
    static final String KEY_SENT = "sent_keys";
    static final String CHANNEL = "permohonan";
    static final int JOB_PERIODIC = 1;
    static final int JOB_NOW = 2;

    /** Jadwalkan pemeriksaan berkala (± setiap 3 jam, perlu internet, tetap aktif setelah HP dinyalakan ulang). */
    static void schedule(Context ctx) {
        JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null || js.getPendingJob(JOB_PERIODIC) != null) return;
        js.schedule(new JobInfo.Builder(JOB_PERIODIC, new ComponentName(ctx, ReminderJobService.class))
                .setPeriodic(3L * 60 * 60 * 1000)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build());
    }

    /** Pemeriksaan segera (mis. setelah link web app disimpan atau aplikasi dibuka). */
    static void runNow(Context ctx) {
        JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        js.schedule(new JobInfo.Builder(JOB_NOW, new ComponentName(ctx, ReminderJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setOverrideDeadline(60 * 1000)
                .build());
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(() -> {
            try {
                check(getApplicationContext());
            } catch (Exception ignored) {
            }
            jobFinished(params, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }

    static void check(Context ctx) throws Exception {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, MODE_PRIVATE);
        String exec = sp.getString(KEY_EXEC, "");
        if (exec.isEmpty()) return;

        HttpURLConnection c = (HttpURLConnection) new URL(exec + (exec.contains("?") ? "&" : "?") + "api=reminders").openConnection();
        c.setInstanceFollowRedirects(true);
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        } finally {
            c.disconnect();
        }
        JSONObject res = new JSONObject(sb.toString());
        JSONArray items = res.optJSONArray("items");
        if (items == null) return;

        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        Set<String> sent = new HashSet<>();
        for (String k : sp.getStringSet(KEY_SENT, new HashSet<>())) if (k.startsWith(today)) sent.add(k);

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Pengingat permohonan SLO", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Foto uji ≤ 2 hari lagi tetapi tanggal permohonan belum diisi");
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = PendingIntent.getActivity(ctx, 0,
                new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat out = new SimpleDateFormat("d MMM yyyy", new Locale("id", "ID"));
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.getJSONObject(i);
            String key = today + "|" + it.optInt("row") + "|" + it.optString("photoDate");
            if (sent.contains(key)) continue;
            int days = it.optInt("days");
            String when = days > 0 ? days + " hari lagi" : days == 0 ? "hari ini" : "lewat " + (-days) + " hari";
            String date;
            try {
                date = out.format(in.parse(it.optString("photoDate")));
            } catch (Exception e) {
                date = it.optString("photoDate");
            }
            String text = it.optString("project") + " — foto uji " + date + " (" + when + "). Tanggal permohonan belum diisi.";
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(ctx, CHANNEL) : new Notification.Builder(ctx);
            b.setSmallIcon(R.drawable.ic_stat_notify)
                    .setContentTitle("Segera ajukan permohonan SLO")
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setColor(0xFF2563EB)
                    .setAutoCancel(true)
                    .setContentIntent(open);
            if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH);
            nm.notify(1000 + it.optInt("row"), b.build());
            sent.add(key);
        }
        sp.edit().putStringSet(KEY_SENT, sent).apply();
    }
}
