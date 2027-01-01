package com.supermimo.app;

import android.content.Intent;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;

/**
 * Servico de reconhecimento de voz do Super MiMo.
 * O Android exige este servico para que um aplicativo possa aparecer na
 * lista de assistentes digitais do aparelho. A ditacao usada dentro da
 * conversa continua sendo a do sistema; aqui apenas cumprimos o requisito.
 */
public class MiMoRecognitionService extends RecognitionService {

    @Override
    protected void onStartListening(Intent recognizerIntent, Callback listener) {
        try {
            listener.error(SpeechRecognizer.ERROR_CLIENT);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onCancel(Callback listener) {
    }

    @Override
    protected void onStopListening(Callback listener) {
    }
}
