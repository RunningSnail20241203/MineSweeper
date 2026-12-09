package com.local.minesweeper;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.SparseBooleanArray;
import android.util.SparseIntArray;

final class GameAudio {
    enum Effect { BUTTON, CELL_TAP, REVEAL, FLAG, MINE }

    private static final int REVEAL_SOUND_MILLIS = 48;
    private static final int REVEAL_SPACING_MILLIS = 35;
    private static final int MUSIC_FADE_MILLIS = 650;
    private static final int MUSIC_FADE_STEP_MILLIS = 20;
    private static final String MUSIC_VOLUME_KEY = "music_volume";
    private static final String EFFECT_VOLUME_KEY = "effect_volume";

    private final Context context;
    private final SharedPreferences preferences;
    private final AudioManager manager;
    private final AudioAttributes musicAttributes;
    private final AudioManager.OnAudioFocusChangeListener focusListener = this::onFocusChange;
    private final AudioFocusRequest focusRequest;
    private final SoundPool effects;
    private final int[] tracks = new int[GamePalette.values().length];
    private final int[][] samples = new int[tracks.length][];
    private final SparseBooleanArray loaded = new SparseBooleanArray();
    private final SparseIntArray streams = new SparseIntArray();
    private final Handler musicHandler = new Handler(Looper.getMainLooper());
    private final Runnable fadeMusic = this::advanceMusicFade;
    private GamePalette palette;
    private MediaPlayer music, fadingMusic;
    private int musicTrack;
    private int musicVolume, effectVolume;
    private long fadeStartedAt;
    private boolean foreground, focused;

    GameAudio(Context context) {
        this.context = context;
        preferences = context.getSharedPreferences("minesweeper", Context.MODE_PRIVATE);
        musicVolume = preferences.getInt(MUSIC_VOLUME_KEY, 42);
        effectVolume = preferences.getInt(EFFECT_VOLUME_KEY, 100);
        manager = context.getSystemService(AudioManager.class);
        musicAttributes = new AudioAttributes.Builder()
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

        effects = new SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        effects.setOnLoadCompleteListener((pool, sample, status) -> loaded.put(sample, status == 0));
        loadTheme(GamePalette.CLASSIC, R.raw.background_music, R.raw.sfx_button, R.raw.sfx_cell_tap,
                R.raw.sfx_reveal, R.raw.sfx_flag, R.raw.sfx_mine);
        loadTheme(GamePalette.PINE, R.raw.pine_music, R.raw.pine_button, R.raw.pine_cell_tap,
                R.raw.pine_reveal, R.raw.pine_flag, R.raw.pine_mine);
        loadTheme(GamePalette.CANDY, R.raw.candy_music, R.raw.candy_button, R.raw.candy_cell_tap,
                R.raw.candy_reveal, R.raw.candy_flag, R.raw.candy_mine);
    }

    private void loadTheme(GamePalette theme, int track, int button, int cellTap, int reveal, int flag, int mine) {
        tracks[theme.ordinal()] = track;
        int[] bank = new int[Effect.values().length];
        bank[Effect.BUTTON.ordinal()] = effects.load(context, button, 1);
        bank[Effect.CELL_TAP.ordinal()] = effects.load(context, cellTap, 1);
        bank[Effect.REVEAL.ordinal()] = effects.load(context, reveal, 1);
        bank[Effect.FLAG.ordinal()] = effects.load(context, flag, 1);
        bank[Effect.MINE.ordinal()] = effects.load(context, mine, 1);
        samples[theme.ordinal()] = bank;
    }

    void setPalette(GamePalette palette) {
        if (this.palette == palette) return;
        this.palette = palette;
        stopEffects();
        updateMusic();
    }

    int musicVolume() { return musicVolume; }

    int effectVolume() { return effectVolume; }

    void setMusicVolume(int percent) {
        musicVolume = percent;
        applyMusicVolume(fadingMusic == null ? 1f : Math.min(1f, musicFadeProgress()));
    }

    void setEffectVolume(int percent) {
        effectVolume = percent;
        float volume = percent / 100f;
        for (int i = 0; i < streams.size(); i++) {
            effects.setVolume(streams.valueAt(i), volume, volume);
        }
    }

    void saveVolumes() {
        preferences.edit().putInt(MUSIC_VOLUME_KEY, musicVolume).putInt(EFFECT_VOLUME_KEY, effectVolume).apply();
    }

    private void updateMusic() {
        int track = tracks[palette.ordinal()];
        if (fadingMusic != null || track == musicTrack) return;
        MediaPlayer next = MediaPlayer.create(context, track, musicAttributes,
                AudioManager.AUDIO_SESSION_ID_GENERATE);
        if (next == null) return;
        boolean crossfade = focused && music != null;
        float volume = crossfade ? 0f : musicVolume / 100f;
        next.setLooping(true);
        next.setVolume(volume, volume);
        next.setOnErrorListener((player, what, extra) -> {
            if (player == music) releaseMusic();
            else if (player == fadingMusic) {
                finishMusicFade();
                updateMusic();
            }
            return true;
        });
        if (crossfade) fadingMusic = music;
        else if (music != null) music.release();
        music = next;
        musicTrack = track;
        if (focused) music.start();
        if (crossfade) {
            fadeStartedAt = SystemClock.uptimeMillis();
            musicHandler.post(fadeMusic);
        }
    }

    private float musicFadeProgress() {
        return (SystemClock.uptimeMillis() - fadeStartedAt) / (float) MUSIC_FADE_MILLIS;
    }

    private void advanceMusicFade() {
        float progress = musicFadeProgress();
        if (progress >= 1f) {
            finishMusicFade();
            updateMusic();
            return;
        }
        applyMusicVolume(progress);
        musicHandler.postDelayed(fadeMusic, MUSIC_FADE_STEP_MILLIS);
    }

    private void applyMusicVolume(float progress) {
        if (music == null) return;
        float volume = musicVolume / 100f;
        if (fadingMusic == null) {
            music.setVolume(volume, volume);
            return;
        }
        double angle = progress * Math.PI / 2;
        float fadeIn = volume * (float) Math.sin(angle);
        float fadeOut = volume * (float) Math.cos(angle);
        music.setVolume(fadeIn, fadeIn);
        fadingMusic.setVolume(fadeOut, fadeOut);
    }

    private void finishMusicFade() {
        if (fadingMusic == null) return;
        musicHandler.removeCallbacks(fadeMusic);
        fadingMusic.release();
        fadingMusic = null;
        applyMusicVolume(1f);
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
            finishMusicFade();
            stopEffects();
            updateMusic();
        }
    }

    void play(Effect effect) {
        play(effect, 0, 1f);
    }

    void playReveal(int opened, long waveMillis) {
        if (opened == 0) return;
        if (opened == 1) {
            play(Effect.REVEAL);
            return;
        }
        long span = waveMillis > 0 ? waveMillis : REVEAL_SPACING_MILLIS * Math.min(opened - 1, 8);
        int repeats = Math.min(opened - 1, Math.max(1, Math.round((float) span / REVEAL_SPACING_MILLIS)));
        float rate = (float) (REVEAL_SOUND_MILLIS * repeats) / span;
        play(Effect.REVEAL, repeats, Math.max(.5f, Math.min(2f, rate)));
    }

    void stopReveal() {
        stopSample(samples[palette.ordinal()][Effect.REVEAL.ordinal()]);
    }

    private void play(Effect effect, int repeats, float rate) {
        if (!focused || effectVolume == 0) return;
        int sample = samples[palette.ordinal()][effect.ordinal()];
        if (!loaded.get(sample)) return;
        stopSample(sample);
        float volume = effectVolume / 100f;
        streams.put(sample, effects.play(sample, volume, volume, 1, repeats, rate));
    }

    private void stopSample(int sample) {
        int stream = streams.get(sample);
        if (stream != 0) effects.stop(stream);
        streams.delete(sample);
    }

    private void stopEffects() {
        for (int i = 0; i < streams.size(); i++) effects.stop(streams.valueAt(i));
        streams.clear();
    }

    void release() {
        effects.release();
        releaseMusic();
    }

    private void releaseMusic() {
        if (music != null) {
            music.release();
            music = null;
        }
        musicTrack = 0;
        finishMusicFade();
    }
}
