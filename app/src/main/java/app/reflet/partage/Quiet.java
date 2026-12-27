package app.reflet.partage;

import android.annotation.TargetApi;
import android.app.AutomaticZenRule;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.service.notification.Condition;
import android.service.notification.ZenPolicy;
import android.util.Log;
import java.util.Map;

/**
 * Masque les notifications pendant le partage, avec une règle « Ne pas déranger » propre à Reflet.
 * Le mode choisi par l'utilisateur n'est jamais modifié. Appels, alarmes et médias passent toujours.
 */
final class Quiet {
    private static final Uri ID = Uri.parse("condition://app.reflet.partage/partage");

    static boolean possible() { return Build.VERSION.SDK_INT >= 29; }

    static boolean allowed(Context c) { return notes(c).isNotificationPolicyAccessGranted(); }

    /** Sans effet si l'autorisation manque ; coupe aussi une règle restée active après un arrêt brutal. */
    static void set(Context c, boolean on) {
        if (!possible() || !allowed(c)) return;
        try {
            apply(c, on);
        } catch (RuntimeException e) {
            Log.w("Reflet", "Notifications non masquées", e);
        }
    }

    @TargetApi(29)
    private static void apply(Context c, boolean on) {
        NotificationManager nm = notes(c);
        String rule = null;
        for (Map.Entry<String, AutomaticZenRule> e : nm.getAutomaticZenRules().entrySet()) if (ID.equals(e.getValue().getConditionId())) rule = e.getKey();
        if (rule == null) {
            if (!on) return;
            ZenPolicy p = new ZenPolicy.Builder().disallowAllSounds()
                    .allowAlarms(true).allowMedia(true).allowSystem(true)
                    .allowCalls(ZenPolicy.PEOPLE_TYPE_ANYONE).allowRepeatCallers(true)
                    .hideAllVisualEffects().build();
            rule = nm.addAutomaticZenRule(new AutomaticZenRule(c.getString(R.string.quiet_rule), null, new ComponentName(c, MainActivity.class),
                    ID, p, NotificationManager.INTERRUPTION_FILTER_PRIORITY, true));
        }
        nm.setAutomaticZenRuleState(rule, new Condition(ID, c.getString(R.string.quiet_rule), on ? Condition.STATE_TRUE : Condition.STATE_FALSE));
    }

    private static NotificationManager notes(Context c) { return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); }

    private Quiet() { }
}
