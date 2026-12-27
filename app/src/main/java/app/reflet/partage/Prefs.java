package app.reflet.partage;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Réglages et ordinateurs enregistrés. Tout reste sur le téléphone. */
final class Prefs {
    static final int AUTO = 0, SMOOTH = 1, SHARP = 2;

    static final class Computer {
        String id, name;
        long last;
    }

    private final SharedPreferences p;

    Prefs(Context c) { p = c.getSharedPreferences("reflet", Context.MODE_PRIVATE); }

    boolean welcomed() { return p.getBoolean("welcomed", false); }
    void setWelcomed() { p.edit().putBoolean("welcomed", true).apply(); }
    boolean sound() { return p.getBoolean("sound", true); }
    void setSound(boolean v) { p.edit().putBoolean("sound", v).apply(); }
    boolean autoStop() { return p.getBoolean("autostop", true); }
    void setAutoStop(boolean v) { p.edit().putBoolean("autostop", v).apply(); }
    boolean quiet() { return p.getBoolean("quiet", false); }
    void setQuiet(boolean v) { p.edit().putBoolean("quiet", v).apply(); }
    int quality() { return p.getInt("quality", AUTO); }
    void setQuality(int v) { p.edit().putInt("quality", v).apply(); }

    List<Computer> computers() {
        List<Computer> r = new ArrayList<Computer>();
        try {
            JSONArray a = new JSONArray(p.getString("computers", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Computer c = new Computer();
                c.id = o.getString("id");
                c.name = o.getString("name");
                c.last = o.getLong("last");
                r.add(c);
            }
        } catch (JSONException e) {
            p.edit().remove("computers").apply();
        }
        return r;
    }

    boolean knows(String id) {
        for (Computer c : computers()) if (c.id.equals(id)) return true;
        return false;
    }

    void remember(String id, String name) {
        if (id.length() == 0) return;
        List<Computer> l = without(id);
        Computer c = new Computer();
        c.id = id;
        c.name = name;
        c.last = System.currentTimeMillis();
        l.add(0, c);
        save(l);
    }

    void forget(String id) { save(without(id)); }

    private List<Computer> without(String id) {
        List<Computer> l = new ArrayList<Computer>();
        for (Computer c : computers()) if (!c.id.equals(id)) l.add(c);
        return l;
    }

    private void save(List<Computer> l) {
        JSONArray a = new JSONArray();
        try {
            for (int i = 0; i < l.size() && i < 20; i++) {
                Computer c = l.get(i);
                a.put(new JSONObject().put("id", c.id).put("name", c.name).put("last", c.last));
            }
        } catch (JSONException e) {
            return;
        }
        p.edit().putString("computers", a.toString()).apply();
    }
}
