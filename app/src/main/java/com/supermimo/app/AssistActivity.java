package com.supermimo.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Tela invisivel chamada pelo Android quando o Super MiMo esta escolhido
 * como assistente digital padrao. Abre a conversa do MiMo e fecha na hora.
 */
public class AssistActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            Intent chat = new Intent(this, ChatActivity.class);
            chat.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(chat);
        } catch (Exception e) {
            try {
                Intent inicio = new Intent(this, MainActivity.class);
                inicio.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(inicio);
            } catch (Exception ignored) {
            }
        }
        finish();
    }
}
