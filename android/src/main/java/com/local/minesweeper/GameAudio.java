package com.local.minesweeper;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Build;
import android.util.SparseBooleanArray;
import android.util.SparseIntArray;

final class GameAudio {
    private static final int REVEAL_SOUND_MILLIS = 48;
    private static final int REVEAL_SPACING_MILLIS = 35;

    private final AudioManager manager;
    private final AudioManager.OnAudioFocusChangeListener focusListener = this::onFocusChange;
    private final AudioFocusRequest focusRequest;
    private final SoundPool effects;
    private final SparseIntArray samples = new SparseIntArray();
    private final SparseBooleanArray loaded = new SparseBooleanArray();
    private final SparseIntArray streams = new SparseIntArray();
    private MediaPlayer music;
    private boolean foreground, focused;

    GameAudio(Context context) {
        manager = context.getSystemService(AudioManager.class);
        AudioAttributes musicAttributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
        if (Build.VERSION.SDK_INT >= 26) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(musicAttributes)
                    .setAcceptsDelayedFocusGain(true)
                    .setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(focusListener)
                    .build();
        } else focusRequest = null;

        music = MediaPlayer.create(context, R.raw.background_music, musicAttributes,
                AudioManager.AUDIO_SESSION_ID_GENERATE);
        if (music != null) {
            music.setLooping(true);
            music.setVolume(.42f, .42f);
            music.setOnErrorListener((player, what, extra) -> {
                player.release();
                music = null;
                return true;
            });
        }

        effects = new SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        effects.setOnLoadCompleteListener((pool, sample, status) -> loaded.put(sample, status == 0));
        for (int resource : new int[] {
                R.raw.sfx_button, R.raw.sfx_cell_tap, R.raw.sfx_reveal, R.raw.sfx_flag, R.raw.sfx_mine
        }) {
            samples.put(resource, effects.load(context, resource, 1));
        }
    }

    void resume() {
        foreground = true;
        int result;
        if (Build.VERSION.SDK_INT >= 26) result = manager.requestAudioFocus(focusRequest);
        else result = manager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        setFocused(result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
    }

    void pause() {
        foreground = false;
        setFocused(false);
        if (Build.VERSION.SDK_INT >= 26) manager.abandonAudioFocusRequest(focusRequest);
        else manager.abandonAudioFocus(focusListener);
    }

    private void onFocusChange(int change) {
        if (foreground) setFocused(change == AudioManager.AUDIOFOCUS_GAIN);
    }

    private void setFocused(boolean focused) {
        if (this.focused == focused) return;
        this.focused = focused;
        if (focused) {
            if (music != null) music.start();
        } else {
            if (music != null) music.pause();
            for (int i = 0; i < streams.size(); i++) effects.stop(streams.valueAt(i));
            streams.clear();
        }
    }

    void play(int resource) {
        play(resource, 0, 1f);
    }

    void playReveal(int opened, long waveMillis) {
        if (opened == 0) return;
        if (opened == 1) {
            play(R.raw.sfx_reveal);
            return;
        }
        long span = waveMillis > 0 ? waveMillis : REVEAL_SPACING_MILLIS * Math.min(opened - 1, 8);
        int repeats = Math.min(opened - 1, Math.max(1, Math.round((float) span / REVEAL_SPACING_MILLIS)));
        float rate = (float) (REVEAL_SOUND_MILLIS * repeats) / span;
        play(R.raw.sfx_reveal, repeats, Math.max(.5f, Math.min(2f, rate)));
    }

    void stopReveal() {
        stopSample(samples.get(R.raw.sfx_reveal));
    }

    private void play(int resource, int repeats, float rate) {
        int sample = samples.get(resource);
        if (!focused || !loaded.get(sample)) return;
        stopSample(sample);
        streams.put(sample, effects.play(sample, 1, 1, 1, repeats, rate));
    }

    private void stopSample(int sample) {
        int stream = streams.get(sample);
        if (stream != 0) effects.stop(stream);
        streams.delete(sample);
    }

    void release() {
        effects.release();
        if (music != null) {
            music.release();
            music = null;
        }
    }
}
