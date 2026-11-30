package com.local.minesweeper;

import android.app.Activity;
import android.media.AudioManager;
import android.os.Bundle;

public final class MainActivity extends Activity {
    private GameAudio audio;
    private GameView game;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        audio = new GameAudio(this);
        game = new GameView(this, audio);
        setContentView(game);
    }

    @Override protected void onResume() {
        super.onResume();
        game.resume();
        audio.resume();
    }

    @Override protected void onPause() {
        audio.pause();
        game.pause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        game.shutdown();
        audio.release();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (!game.back()) super.onBackPressed();
    }
}
