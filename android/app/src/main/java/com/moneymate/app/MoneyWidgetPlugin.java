package com.moneymate.app;

import android.content.Context;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Receives the dashboard snapshot from the web app (Script_Native.html)
 * and redraws every MoneyMate widget on the home screen.
 */
@CapacitorPlugin(name = "MoneyWidget")
public class MoneyWidgetPlugin extends Plugin {

    @PluginMethod
    public void update(PluginCall call) {
        String data = call.getString("data");
        if (data == null) {
            call.reject("data is required");
            return;
        }
        Context ctx = getContext();
        ctx.getSharedPreferences(MoneyWidgetProvider.PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(MoneyWidgetProvider.KEY_DATA, data)
            .apply();
        MoneyWidgetProvider.refreshAll(ctx);
        call.resolve();
    }
}
