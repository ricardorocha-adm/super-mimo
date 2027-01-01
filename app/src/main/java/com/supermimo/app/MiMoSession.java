package com.supermimo.app;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.service.voice.VoiceInteractionSession;

/**
 * Sessao de assistente do Super MiMo.
 * Quando o usuario aciona o MiMo como assistente do celular,
 * esta sessao abre direto a tela de conversa.
 */
public class MiMoSession extends VoiceInteractionSession {

    public MiMoSession(Context context) {
        super(context);
    }

    @Override
    public void onShow(Bundle args, int showFlags) {
        super.onShow(args, showFlags);

        Intent intent = new Intent(getContext(), ChatActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        try {
            startAssistantActivity(intent);
        } catch (Exception e) {
            try {
                getContext().startActivity(intent);
            } catch (Exception ignored) {
            }
        }

        try {
            hide();
        } catch (Exception ignored) {
        }
    }
}
