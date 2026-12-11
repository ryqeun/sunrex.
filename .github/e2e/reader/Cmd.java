package spry.sunrex.e2e.reader;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** am broadcast -n spry.sunrex.e2e.reader/.Cmd -a sr.SOLVE | sr.AUDIT : the result goes to logcat (tag SunrexReader). */
public class Cmd extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Reader r = Reader.instance;
        if (r == null) { Log.i(Reader.TAG, "result: reader not connected"); return; }
        String out = "sr.AUDIT".equals(i.getAction()) ? r.audit() : r.solveOne();
        Log.i(Reader.TAG, "result: " + out);
    }
}
