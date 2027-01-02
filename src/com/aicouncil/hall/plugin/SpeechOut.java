package com.aicouncil.hall.plugin;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** 语音合成：调用系统自带 TextToSpeech 引擎把文字合成为 WAV 文件，离线可用、无第三方库。 */
public class SpeechOut {

    public static void write(final Context ctx, String text, final File out) throws Exception {
        String clean = text == null ? "" : text
                .replace("```", " ").replace("**", "")
                .replaceAll("[#>`*_\\[\\]()|~]", " ")
                .replaceAll("\\s+", " ").trim();
        if (clean.isEmpty()) throw new IOException("没有可朗读的文字");
        if (clean.length() > 1400) clean = clean.substring(0, 1400) + "。";
        final String speech = clean;
        final CountDownLatch done = new CountDownLatch(1);
        final int[] err = {0};
        final TextToSpeech[] holder = new TextToSpeech[1];

        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override public void run() {
                try {
                    TextToSpeech tts = new TextToSpeech(ctx.getApplicationContext(), new TextToSpeech.OnInitListener() {
                        @Override public void onInit(int status) {
                            TextToSpeech t = holder[0];
                            if (status != TextToSpeech.SUCCESS || t == null) { err[0] = 1; done.countDown(); return; }
                            try {
                                t.setLanguage(Locale.CHINA);
                                t.setSpeechRate(0.95f);
                                t.setPitch(1f);
                                t.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                                    @Override public void onStart(String utteranceId) { }
                                    @Override public void onDone(String utteranceId) { done.countDown(); }
                                    @Override public void onError(String utteranceId) { err[0] = 2; done.countDown(); }
                                    @Override public void onError(String utteranceId, int errorCode) { err[0] = 2; done.countDown(); }
                                });
                                int r = t.synthesizeToFile(speech, null, out, "nexusforge-tts");
                                if (r != TextToSpeech.SUCCESS) { err[0] = 3; done.countDown(); }
                            } catch (Throwable x) { err[0] = 4; done.countDown(); }
                        }
                    });
                    holder[0] = tts;
                } catch (Throwable x) { err[0] = 5; done.countDown(); }
            }
        });

        boolean finished = done.await(45, TimeUnit.SECONDS);
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override public void run() {
                try { if (holder[0] != null) holder[0].shutdown(); } catch (Throwable ignored) { }
            }
        });
        if (!finished || err[0] != 0 || !out.exists() || out.length() < 200) {
            throw new IOException("系统语音引擎不可用或合成超时");
        }
    }
}
