package fuzz.otherapp;

import android.app.Activity;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.util.Log;

/**
 * D1-5 (CORE-33): a music player that takes audio focus (GAIN, media) and keeps playing whatever happens to its focus,
 * like a badly behaved app. Started by the e2e `faults` scenario before an alarm; logs under the tag SunrexMusic.
 */
public class Music extends Activity {
    static AudioTrack track;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (track != null) { Log.i("SunrexMusic", "already playing"); return; }
        AudioAttributes media = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        AudioManager am = getSystemService(AudioManager.class);
        int focus = am.requestAudioFocus(new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(media)
            .setOnAudioFocusChangeListener(c -> Log.i("SunrexMusic", "focus changed " + c + ": playing on")).build());
        int rate = 44100, n = rate; // one second of a quiet 440 Hz tone, looped
        short[] pcm = new short[n];
        for (int k = 0; k < n; k++) pcm[k] = (short) (Math.sin(2 * Math.PI * 440 * k / rate) * 3000);
        track = new AudioTrack.Builder().setAudioAttributes(media)
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(n * 2).setTransferMode(AudioTrack.MODE_STATIC).build();
        track.write(pcm, 0, n);
        track.setLoopPoints(0, n, -1);
        track.play();
        Log.i("SunrexMusic", "playing, focus request " + (focus == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ? "granted" : "refused " + focus));
    }
}
