package com.moneymate.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.json.JSONObject;

/**
 * Home-screen widget: Moni's face and mood colour, today's allowance,
 * this month's spending and a "+ Catat" button that opens the entry sheet.
 *
 * The numbers come from the web app (MoneyWidgetPlugin). The widget itself
 * only decides what time does to them: a snapshot from an earlier day is
 * shown as stale, and after 17:00 with nothing logged Moni gets sleepy —
 * the same rule the in-app banner uses.
 *
 * Three layouts follow the widget's size, so the content fills the card
 * instead of floating small in the middle of it: small (one row), medium
 * (the 4x2 default) and large (three rows or more). Android 12+ picks among
 * them itself as the user resizes; older versions are told the size in
 * onAppWidgetOptionsChanged.
 */
public class MoneyWidgetProvider extends AppWidgetProvider {

    static final String PREFS = "moneymate_widget";
    static final String KEY_DATA = "data";

    // Smallest size (dp) each layout is drawn for. Portrait cells are about
    // 100dp tall per row on a typical launcher, so one row gets the small
    // layout, two rows the medium, three or more the large.
    static final float MIN_WIDTH_DP = 180f;
    static final float MEDIUM_HEIGHT_DP = 130f;
    static final float LARGE_HEIGHT_DP = 260f;

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) {
            manager.updateAppWidget(id, views(context, manager, id));
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        manager.updateAppWidget(id, views(context, manager, id));
    }

    static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, MoneyWidgetProvider.class));
        for (int id : ids) {
            manager.updateAppWidget(id, views(context, manager, id));
        }
    }

    static RemoteViews views(Context c, AppWidgetManager manager, int id) {
        if (Build.VERSION.SDK_INT >= 31) {
            // The launcher uses the largest layout that fits and switches
            // while the widget is being resized, without a round trip here.
            Map<SizeF, RemoteViews> sized = new HashMap<>();
            sized.put(new SizeF(MIN_WIDTH_DP, 40f), build(c, R.layout.widget_money_small));
            sized.put(new SizeF(MIN_WIDTH_DP, MEDIUM_HEIGHT_DP), build(c, R.layout.widget_money));
            sized.put(new SizeF(MIN_WIDTH_DP, LARGE_HEIGHT_DP), build(c, R.layout.widget_money_large));
            return new RemoteViews(sized);
        }
        // Before Android 12: portrait size is (min width, max height).
        Bundle o = manager.getAppWidgetOptions(id);
        int h = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        int layout = R.layout.widget_money;
        if (h > 0 && h < MEDIUM_HEIGHT_DP) layout = R.layout.widget_money_small;
        else if (h >= LARGE_HEIGHT_DP) layout = R.layout.widget_money_large;
        return build(c, layout);
    }

    static RemoteViews build(Context c, int layoutId) {
        RemoteViews v = new RemoteViews(c.getPackageName(), layoutId);

        JSONObject d = null;
        try {
            String raw = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DATA, null);
            if (raw != null) d = new JSONObject(raw);
        } catch (Exception ignored) { }

        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);

        String mood, title, label, value, meta;
        if (d == null) {
            mood = "chill";
            title = "Halo, aku Moni!";
            label = "Buka MoneyMate sekali";
            value = "Yuk mulai";
            meta = "Widget terisi setelah data dimuat";
        } else if (!today.equals(d.optString("date"))) {
            mood = hour >= 17 ? "sleepy" : "chill";
            title = "Hari baru, catatan baru";
            label = "Jatah hari ini";
            value = "Tap untuk update";
            meta = "Data terakhir " + d.optString("date") + " " + d.optString("updatedAt");
        } else {
            mood = d.optString("mood", "chill");
            title = d.optString("title", "MoneyMate");
            label = d.optString("leftLabel", "Jatah hari ini");
            value = d.optString("leftValue", "–");
            boolean logged = d.optBoolean("loggedToday", false);
            if (!logged && hour >= 17 && !"broke".equals(mood) && !"worried".equals(mood)) {
                mood = "sleepy";
                title = "Hari ini belum nyatet";
            }
            int pct = d.optInt("budgetPct", -1);
            // Non-breaking spaces keep "Rp 1,3 jt", "budget 80%" and "streak 9" on one line;
            // a narrow widget wraps only at the " · " separators.
            final String NB = " ";
            meta = "Keluar bulan ini " + d.optString("monthOut", "–").replace(" ", NB)
                    + (pct >= 0 ? " · budget" + NB + pct + "%" : "");
            int streak = d.optInt("streak", 0);
            if (streak > 1) meta += " · streak" + NB + streak;
        }

        v.setTextViewText(R.id.w_title, title);
        v.setTextViewText(R.id.w_label, label);
        v.setTextViewText(R.id.w_value, value);
        v.setTextViewText(R.id.w_meta, meta);
        v.setImageViewResource(R.id.w_moni, faceFor(mood));
        v.setInt(R.id.w_root, "setBackgroundResource", backgroundFor(mood));
        v.setContentDescription(R.id.w_moni, "Moni, mood " + mood);

        // Whole widget opens the app; the button opens the expense sheet.
        Intent open = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (open != null) {
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }
        Intent add = new Intent(Intent.ACTION_VIEW, Uri.parse("moneymate://add/expense"));
        add.setClass(c, MainActivity.class);
        add.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        v.setOnClickPendingIntent(R.id.w_add, PendingIntent.getActivity(c, 1, add,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        v.setViewVisibility(R.id.w_add, View.VISIBLE);
        return v;
    }

    static int faceFor(String mood) {
        switch (mood) {
            case "happy": return R.drawable.moni_happy;
            case "worried": return R.drawable.moni_worried;
            case "broke": return R.drawable.moni_broke;
            case "sleepy": return R.drawable.moni_sleepy;
            case "party": return R.drawable.moni_party;
            default: return R.drawable.moni_chill;
        }
    }

    static int backgroundFor(String mood) {
        switch (mood) {
            case "party": return R.drawable.widget_bg_yellow;
            case "worried": return R.drawable.widget_bg_amber;
            case "broke": return R.drawable.widget_bg_coral;
            case "sleepy": return R.drawable.widget_bg_sky;
            default: return R.drawable.widget_bg_pink;
        }
    }
}
