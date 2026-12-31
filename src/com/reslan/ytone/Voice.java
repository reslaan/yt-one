package com.reslan.ytone;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.List;

/** Listens once, with the recognizer of the phone. */
final class Voice implements RecognitionListener {
    interface Heard {
        /** @param how "part" while speaking, "done", or what went wrong: "nothing", "offline", "failed" */
        void heard(String how, String words);
    }

    private final SpeechRecognizer recognizer;
    private Heard to;

    private Voice(Context context, Heard to) {
        this.to = to;
        recognizer = SpeechRecognizer.createSpeechRecognizer(context);
        recognizer.setRecognitionListener(this);
    }

    /** @return null when the phone has no recognizer */
    static Voice listen(Context context, String language, Heard to) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return null;
        Voice v = new Voice(context, to);
        v.recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true));
        return v;
    }

    void stop() {
        if (to == null) return;
        to = null;
        recognizer.destroy();
    }

    private void end(String how, String words) {
        Heard last = to;
        if (last == null) return;
        stop();
        last.heard(how, words);
    }

    private static String first(Bundle b) {
        List<String> all = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return all == null || all.isEmpty() || all.get(0) == null ? "" : all.get(0);
    }

    @Override public void onResults(Bundle results) {
        String words = first(results);
        end(words.isEmpty() ? "nothing" : "done", words);
    }

    @Override public void onPartialResults(Bundle results) {
        String words = first(results);
        if (to != null && !words.isEmpty()) to.heard("part", words);
    }

    @Override public void onError(int error) {
        boolean silent = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT;
        boolean offline = error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT;
        Diary.note("voice error " + error);
        end(silent ? "nothing" : offline ? "offline" : "failed", "");
    }

    @Override public void onReadyForSpeech(Bundle params) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float level) {}
    @Override public void onBufferReceived(byte[] buffer) {}
    @Override public void onEndOfSpeech() {}
    @Override public void onEvent(int type, Bundle params) {}
}
