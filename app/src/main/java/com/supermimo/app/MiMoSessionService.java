package com.supermimo.app;

import android.os.Bundle;
import android.service.voice.VoiceInteractionSession;
import android.service.voice.VoiceInteractionSessionService;

/**
 * Fabrica de sessoes de assistente do Super MiMo.
 * O Android pede uma sessao cada vez que o usuario aciona o assistente.
 */
public class MiMoSessionService extends VoiceInteractionSessionService {

    @Override
    public VoiceInteractionSession onNewSession(Bundle args) {
        return new MiMoSession(this);
    }
}
