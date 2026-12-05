package fuzz.otherapp;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import java.io.Serializable;

/**
 * CORE-36: started by the e2e (`am start -n fuzz.otherapp/.Go`); sends hostile intents at Sunrex from another app's uid,
 * then finishes. Every attempt logs one line under the tag SunrexFuzz: "sent NAME", "blocked NAME: exception" or
 * "error NAME: exception"; the last line is "done sent=N blocked=M errors=K". The e2e checks Sunrex's side.
 */
public class Go extends Activity {
    static final String P = "spry.sunrex";
    static final String C = "com.runes.sunrex";
    int sent, blocked, errors;
    /** Once per process: Android re-created this activity once on API 34 (run 47467548664) and every intent went twice. */
    static boolean ran;

    /** A class Sunrex doesn't have: unparcelling the extras there would throw ClassNotFound / BadParcelable. */
    static class Alien implements Serializable {
        private static final long serialVersionUID = 1L;
        final String junk = "x";
    }

    Intent to(String cls) { return new Intent().setComponent(new ComponentName(P, C + cls)); }

    void broadcast(String name, Intent i) {
        try { sendBroadcast(i); sent++; Log.i("SunrexFuzz", "sent " + name); }
        catch (SecurityException e) { blocked++; Log.i("SunrexFuzz", "blocked " + name + ": " + e); }
        catch (Exception e) { errors++; Log.i("SunrexFuzz", "error " + name + ": " + e); }
    }

    void activity(String name, Intent i) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); sent++; Log.i("SunrexFuzz", "sent " + name); }
        catch (SecurityException e) { blocked++; Log.i("SunrexFuzz", "blocked " + name + ": " + e); }
        catch (Exception e) { errors++; Log.i("SunrexFuzz", "error " + name + ": " + e); }
    }

    void service(String name, Intent i) {
        try { startService(i); sent++; Log.i("SunrexFuzz", "sent " + name); }
        catch (SecurityException e) { blocked++; Log.i("SunrexFuzz", "blocked " + name + ": " + e); }
        catch (Exception e) { errors++; Log.i("SunrexFuzz", "error " + name + ": " + e); }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (ran) { Log.i("SunrexFuzz", "skipped: already ran in this process"); finish(); return; }
        ran = true;
        String r = ".alarm.RescheduleReceiver";
        StringBuilder big = new StringBuilder();
        for (int k = 0; k < 30000; k++) big.append('x');
        // The exported receiver: must log each as ignored, never ring, never reschedule.
        broadcast("receiver-alien-extra", to(r).setAction("fuzz.ALIEN").putExtra("a", new Alien()));
        broadcast("receiver-private-ring", to(r).setAction(C + ".RING").putExtra("id", 1L).putExtra("a", new Alien()));
        broadcast("receiver-big", to(r).setAction("fuzz.BIG").putExtra("label", big.toString()));
        broadcast("receiver-no-action", to(r));
        // System actions Android lets only itself send (protected broadcasts): another app must be refused.
        broadcast("receiver-spoof-boot", to(r).setAction(Intent.ACTION_BOOT_COMPLETED));
        broadcast("receiver-spoof-time", to(r).setAction(Intent.ACTION_TIME_CHANGED));
        broadcast("receiver-spoof-replaced", to(r).setAction(Intent.ACTION_MY_PACKAGE_REPLACED));
        // Components that aren't exported: Android must refuse another app.
        service("ring-service", to(".alarm.RingService").putExtra("id", 1L));
        activity("ring-activity", to(".ui.RingActivity").putExtra("id", 1L));
        broadcast("alarm-receiver", to(".alarm.AlarmReceiver").setAction(C + ".RING").putExtra("id", 1L));
        // The launcher activity with an alien extra and garbage data: it reads no intent data.
        activity("launcher-alien", to(".MainActivity").setAction("fuzz.GARBAGE")
            .setData(Uri.parse("sunrex://x?y=%00")).putExtra("a", new Alien()).putExtra("big", big.toString()));
        Log.i("SunrexFuzz", "done sent=" + sent + " blocked=" + blocked + " errors=" + errors);
        finish();
    }
}
