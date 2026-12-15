package app.reefnova;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;

/** Widget "ReefNova grafici": fino a 3 valori con l'andamento nel periodo scelto nell'app. */
public class ReefChartWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context ctx, AppWidgetManager manager, int[] ids) {
        for (int id : ids) manager.updateAppWidget(id, build(ctx, manager, id));
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager manager, int id, Bundle newOptions) {
        manager.updateAppWidget(id, build(ctx, manager, id));
    }

    static void updateAll(Context ctx) {
        AppWidgetManager manager = AppWidgetManager.getInstance(ctx);
        int[] ids = manager.getAppWidgetIds(new ComponentName(ctx, ReefChartWidgetProvider.class));
        for (int id : ids) manager.updateAppWidget(id, build(ctx, manager, id));
    }

    static boolean en = false;
    static String L(String it, String eng) { return en ? eng : it; }

    static RemoteViews build(Context ctx, AppWidgetManager manager, int id) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.reef_chart_widget);
        Intent open = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
        if (open != null) {
            PendingIntent pi = PendingIntent.getActivity(ctx, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            v.setOnClickPendingIntent(R.id.wc_root, pi);
        }
        String raw = ctx.getSharedPreferences(ReefWidgetProvider.PREFS, Context.MODE_PRIVATE).getString("data", null);
        en = !java.util.Locale.getDefault().getLanguage().equals("it");
        try {
            if (raw == null) return message(v, L("Apri ReefNova per attivare il widget", "Open ReefNova to activate the widget"));
            JSONObject d = new JSONObject(raw);
            if (d.has("lang")) en = "en".equals(d.optString("lang"));
            v.setTextViewText(R.id.wc_title, d.optString("tank", "ReefNova"));
            if (!d.optBoolean("pro", false)) return message(v, L("Il widget è una funzione di ReefNova Pro", "The widget is a ReefNova Pro feature"));
            JSONObject ch = d.optJSONObject("chart");
            JSONArray series = ch == null ? null : ch.optJSONArray("series");
            if (series == null || series.length() == 0)
                return message(v, L("Aggiorna ReefNova e scegli i valori in Impostazioni → Widget grafico", "Update ReefNova and pick the values in Settings → Chart widget"));
            int days = ch.optInt("days", 30);
            v.setTextViewText(R.id.wc_period, days == 7 ? L("7 giorni", "7 days") : days == 90 ? L("3 mesi", "3 months") : L("30 giorni", "30 days"));

            float dens = ctx.getResources().getDisplayMetrics().density;
            int wdp = 250, hdp = 110;
            Bundle o = manager.getAppWidgetOptions(id);
            if (o != null) {
                int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
                int h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
                if (w > 0) wdp = w;
                if (h > 0) hdp = h;
            }
            int wpx = Math.max(200, Math.min(1100, Math.round((wdp - 24) * dens)));
            int hpx = Math.max(90, Math.min(900, Math.round((hdp - 44) * dens)));
            v.setImageViewBitmap(R.id.wc_img, draw(series, days, wpx, hpx, dens));
            v.setViewVisibility(R.id.wc_img, View.VISIBLE);
            v.setViewVisibility(R.id.wc_msg, View.GONE);
        } catch (Exception e) {
            return message(v, L("Apri ReefNova per aggiornare il widget", "Open ReefNova to update the widget"));
        }
        return v;
    }

    static RemoteViews message(RemoteViews v, String text) {
        v.setViewVisibility(R.id.wc_img, View.GONE);
        v.setViewVisibility(R.id.wc_msg, View.VISIBLE);
        v.setTextViewText(R.id.wc_msg, text);
        v.setTextViewText(R.id.wc_period, "");
        return v;
    }

    static Bitmap draw(JSONArray series, int days, int W, int H, float dens) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        int total = Math.min(8, series.length());
        int fit = Math.max(1, (int) (H / (30 * dens)));
        int n = Math.min(total, fit);
        int hidden = total - n;
        float noteH = hidden > 0 ? 14 * dens : 0;
        if (hidden > 0 && n > 1 && (H - noteH) / n < 30 * dens) { n--; hidden++; }
        float rowH = (H - noteH) / (float) n;
        boolean inline = rowH < 46 * dens;
        float leftW = Math.min(W * 0.32f, 120 * dens);
        if (W < 1) return b;
        long now = System.currentTimeMillis(), t0 = now - days * 86400000L;

        Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2f * dens);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setColor(Color.parseColor("#2ec4d6"));
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint band = new Paint();
        band.setColor(Color.argb(34, 95, 212, 154));
        Paint sep = new Paint();
        sep.setColor(Color.argb(40, 230, 241, 245));
        sep.setStrokeWidth(Math.max(1f, dens * 0.7f));

        for (int i = 0; i < n; i++) {
            JSONObject s = series.optJSONObject(i);
            if (s == null) continue;
            float top = i * rowH;
            if (i > 0) c.drawLine(0, top, W, top, sep);

            String unit = s.optString("u");
            if (inline) {
                float nameSz = Math.min(rowH * 0.34f, 11 * dens), valSz = Math.min(rowH * 0.50f, 16 * dens);
                float base = top + rowH / 2f + valSz * 0.36f;
                txt.setTypeface(android.graphics.Typeface.DEFAULT);
                txt.setTextSize(nameSz);
                txt.setColor(Color.parseColor("#8aa4b0"));
                String nm = s.optString("n");
                c.drawText(nm, 0, base, txt);
                float nw = txt.measureText(nm + " ");
                txt.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                txt.setTextSize(valSz);
                txt.setColor(ReefWidgetProvider.color(s.optString("s")));
                c.drawText(s.optString("v", "–"), nw, base, txt);
            } else {
                float nameSz = Math.min(rowH * 0.22f, 12 * dens);
                float valSz = Math.min(rowH * 0.40f, 22 * dens);
                float textTop = top + (rowH - nameSz - valSz - 4 * dens) / 2f;
                txt.setTypeface(android.graphics.Typeface.DEFAULT);
                txt.setTextSize(nameSz);
                txt.setColor(Color.parseColor("#8aa4b0"));
                c.drawText(s.optString("n") + (unit.isEmpty() ? "" : " · " + unit), 0, textTop + nameSz, txt);
                txt.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                txt.setTextSize(valSz);
                txt.setColor(ReefWidgetProvider.color(s.optString("s")));
                c.drawText(s.optString("v", "–"), 0, textTop + nameSz + 4 * dens + valSz * 0.92f, txt);
            }

            float pd = inline ? 3 * dens : 6 * dens;
            float x0 = leftW + 6 * dens, x1 = W - 6 * dens, y0 = top + pd, y1 = top + rowH - pd;
            JSONArray pts = s.optJSONArray("pts");
            int m = pts == null ? 0 : pts.length();
            if (m == 0) {
                txt.setTypeface(android.graphics.Typeface.DEFAULT);
                txt.setTextSize(Math.min(rowH * 0.2f, 11 * dens));
                txt.setColor(Color.parseColor("#8aa4b0"));
                c.drawText(L("nessun test nel periodo", "no tests in this period"), x0, (y0 + y1) / 2f + 4 * dens, txt);
                continue;
            }
            double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE;
            for (int k = 0; k < m; k++) {
                JSONArray p = pts.optJSONArray(k);
                if (p == null) continue;
                double val = p.optDouble(1);
                if (Double.isNaN(val)) continue;
                mn = Math.min(mn, val);
                mx = Math.max(mx, val);
            }
            boolean hasLo = s.has("lo") && !s.isNull("lo"), hasHi = s.has("hi") && !s.isNull("hi");
            double lo = s.optDouble("lo"), hi = s.optDouble("hi");
            if (hasLo && hasHi && !Double.isNaN(lo) && !Double.isNaN(hi)) {
                double span = Math.max(mx - mn, 1e-9);
                if (lo > mn - span * 1.5) mn = Math.min(mn, lo);
                if (hi < mx + span * 1.5) mx = Math.max(mx, hi);
            }
            if (mx - mn < 1e-9) { mx += Math.abs(mx) * 0.05 + 0.5; mn -= Math.abs(mn) * 0.05 + 0.5; }
            double pad = (mx - mn) * 0.12;
            mn -= pad;
            mx += pad;
            if (hasLo && hasHi && !Double.isNaN(lo) && !Double.isNaN(hi)) {
                float by0 = (float) (y1 - (Math.min(hi, mx) - mn) / (mx - mn) * (y1 - y0));
                float by1 = (float) (y1 - (Math.max(lo, mn) - mn) / (mx - mn) * (y1 - y0));
                if (by1 > by0) c.drawRect(new RectF(x0, by0, x1, by1), band);
            }
            Path path = new Path();
            float lx = 0, ly = 0;
            boolean first = true;
            for (int k = 0; k < m; k++) {
                JSONArray p = pts.optJSONArray(k);
                if (p == null) continue;
                double val = p.optDouble(1);
                if (Double.isNaN(val)) continue;
                long ts = p.optLong(0);
                float x = (float) (x0 + (Math.max(t0, Math.min(now, ts)) - t0) / (double) (now - t0) * (x1 - x0));
                float y = (float) (y1 - (val - mn) / (mx - mn) * (y1 - y0));
                if (first) { path.moveTo(x, y); first = false; } else path.lineTo(x, y);
                lx = x;
                ly = y;
            }
            if (m > 1) c.drawPath(path, line);
            dot.setColor(Color.parseColor("#2ec4d6"));
            for (int k = 0; k < m - 1 && m <= 40; k++) {
                JSONArray p = pts.optJSONArray(k);
                if (p == null) continue;
                double val = p.optDouble(1);
                if (Double.isNaN(val)) continue;
                float x = (float) (x0 + (Math.max(t0, Math.min(now, p.optLong(0))) - t0) / (double) (now - t0) * (x1 - x0));
                float y = (float) (y1 - (val - mn) / (mx - mn) * (y1 - y0));
                c.drawCircle(x, y, 1.8f * dens, dot);
            }
            dot.setColor(ReefWidgetProvider.color(s.optString("s")));
            c.drawCircle(lx, ly, (inline ? 2.8f : 3.6f) * dens, dot);
        }
        if (hidden > 0) {
            txt.setTypeface(android.graphics.Typeface.DEFAULT);
            txt.setTextSize(10.5f * dens);
            txt.setColor(Color.parseColor("#8aa4b0"));
            c.drawText(L("+" + hidden + (hidden == 1 ? " valore" : " valori") + ": allunga il widget per vederli", "+" + hidden + (hidden == 1 ? " value" : " values") + ": make the widget taller to see them"), 0, H - 3 * dens, txt);
        }
        return b;
    }
}
