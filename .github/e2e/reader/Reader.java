package spry.sunrex.e2e.reader;

import android.accessibilityservice.AccessibilityService;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** L7: what a screen reader reads on the ring screen, and solving one sum with accessibility actions only. */
public class Reader extends AccessibilityService {
    static final String TAG = "SunrexReader";
    static final String PKG = "spry.sunrex";
    static Reader instance;
    private static final Pattern SUM = Pattern.compile("(\\d+) (plus|minus) (\\d+)");
    private String lastSpoken = "";

    @Override protected void onServiceConnected() { instance = this; Log.i(TAG, "connected, explore-by-touch requested"); }
    @Override public void onInterrupt() {}
    @Override public boolean onUnbind(android.content.Intent i) { instance = null; return super.onUnbind(i); }

    /** Live-region and announcement changes: what TalkBack would speak without the user touching anything. */
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getPackageName() == null || !PKG.contentEquals(e.getPackageName())) return;
        boolean live = e.getEventType() == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && e.getSource() != null
            && e.getSource().getLiveRegion() != android.view.View.ACCESSIBILITY_LIVE_REGION_NONE;
        if (!live && e.getEventType() != AccessibilityEvent.TYPE_ANNOUNCEMENT) return;
        CharSequence said = live ? spoken(e.getSource()) : String.valueOf(e.getText());
        if (said != null && !lastSpoken.contentEquals(said)) {
            lastSpoken = said.toString();
            Log.i(TAG, "spoken: " + said);
        }
    }

    static CharSequence spoken(AccessibilityNodeInfo n) {
        if (n == null) return null;
        return n.getContentDescription() != null ? n.getContentDescription() : n.getText();
    }

    private void walk(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> out) {
        if (n == null) return;
        out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), out);
    }

    private List<AccessibilityNodeInfo> nodes() {
        List<AccessibilityNodeInfo> all = new ArrayList<>();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && PKG.contentEquals(root.getPackageName())) walk(root, all);
        return all;
    }

    /** What a screen-reader user can reach: every clickable node, its spoken label, visibility and actions. */
    private String controls() {
        StringBuilder b = new StringBuilder();
        for (AccessibilityNodeInfo n : nodes()) {
            CharSequence s = spoken(n);
            if (!n.isClickable() && (s == null || s.length() > 3)) continue;
            b.append('[').append(s).append(n.isClickable() ? " click" : "").append(n.isVisibleToUser() ? " visible" : " hidden")
                .append(n.isEnabled() ? "" : " disabled").append(" actions=").append(n.getActionList().size()).append("] ");
        }
        return b.toString();
    }

    /** Every control a user can activate must say what it is. */
    String audit() {
        int clickable = 0, unlabelled = 0;
        for (AccessibilityNodeInfo n : nodes()) {
            if (!n.isClickable()) continue;
            clickable++;
            CharSequence s = spoken(n);
            if ((s == null || s.toString().trim().isEmpty()) && !hasLabelledChild(n)) unlabelled++;
        }
        return "audit: " + clickable + " controls, " + unlabelled + " unlabelled";
    }

    private boolean hasLabelledChild(AccessibilityNodeInfo n) {
        for (int i = 0; i < n.getChildCount(); i++) {
            CharSequence s = spoken(n.getChild(i));
            if (s != null && !s.toString().trim().isEmpty()) return true;
        }
        return false;
    }

    /**
     * The control a screen-reader user hears as [label]: TalkBack's rule, the clickable node's own label, else what its
     * children say (a Compose Button carries its text on a child node). Exactly one such control, or none.
     */
    private AccessibilityNodeInfo control(String label) {
        AccessibilityNodeInfo found = null;
        for (AccessibilityNodeInfo n : nodes()) {
            if (!n.isClickable() || !label.contentEquals(heard(n))) continue;
            if (found != null) return null; // two controls sound the same: a blind user can't tell them apart
            found = n;
        }
        return found;
    }

    private static String heard(AccessibilityNodeInfo n) {
        CharSequence own = spoken(n);
        if (own != null && own.length() > 0) return own.toString();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c == null || c.isClickable()) continue;
            CharSequence s = spoken(c);
            if (s != null && s.length() > 0) b.append(b.length() == 0 ? "" : " ").append(s);
        }
        return b.toString();
    }

    /** Reads the sum the way it is spoken, types the answer key by key and submits, by accessibility actions only. */
    String solveOne() {
        String sum = null;
        for (AccessibilityNodeInfo n : nodes()) {
            CharSequence s = spoken(n);
            if (s != null && SUM.matcher(s).find()) { sum = s.toString(); break; }
        }
        if (sum == null) return "no spoken sum on screen";
        Matcher m = SUM.matcher(sum);
        m.find();
        int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(3));
        int answer = m.group(2).equals("plus") ? a + b : a - b;
        Log.i(TAG, "sum read: " + sum);
        for (char d : String.valueOf(answer).toCharArray()) {
            AccessibilityNodeInfo key = control(String.valueOf(d));
            if (key == null) return "key " + d + " not found; controls: " + controls();
            if (!key.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return "key " + d + " refused the click action; controls: " + controls();
        }
        AccessibilityNodeInfo submit = control("Submit");
        if (submit == null || !submit.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return "Submit not found or not clickable";
        return "solved one: " + sum + " -> " + answer;
    }
}
