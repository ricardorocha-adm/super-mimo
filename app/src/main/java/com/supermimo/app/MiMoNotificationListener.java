package com.supermimo.app;

import android.app.Notification;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * O "ouvido" do Radar MiMo.
 * Funciona em segundo plano, capturando as notificacoes que chegam no
 * celular e entregando ao NotificationHelper, que guarda tudo aqui dentro.
 *
 * Nada e enviado para a internet. O usuario ve o resumo no painel e,
 * quando pergunta na conversa, o MiMo usa esses dados para responder.
 */
public class MiMoNotificationListener extends NotificationListenerService {

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null) {
                return;
            }

            String pacote = sbn.getPackageName();
            Notification n = sbn.getNotification();
            if (n == null || pacote == null) {
                return;
            }

            // Notificacoes permanentes e de servico nao interessam.
            if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0
                    || (n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0) {
                return;
            }

            // Agrupa repeticoes: só a notificacao principal interessa.
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
                return;
            }

            Bundle extras = n.extras;
            if (extras == null) {
                return;
            }

            CharSequence tituloCs = extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence textoCs = extras.getCharSequence(Notification.EXTRA_TEXT);

            String titulo = tituloCs == null ? "" : tituloCs.toString();
            String texto = textoCs == null ? "" : textoCs.toString();

            if (titulo.trim().isEmpty() && texto.trim().isEmpty()) {
                return;
            }

            if (NotificationHelper.deveIgnorar(pacote, titulo)) {
                return;
            }

            String nomeApp = nomeDoAplicativo(this, pacote);

            NotificationHelper.guardar(getApplicationContext(), pacote, nomeApp, titulo, texto);

        } catch (Exception ignored) {
            // O Radar nunca pode derrubar o sistema: falhas sao silenciosas.
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        // Mantido vazio de proposito: o Radar guarda o historico,
        // mesmo depois que o usuario limpa a barra de notificacoes.
    }

    /** Descobre o nome bonito do aplicativo a partir do pacote. */
    private String nomeDoAplicativo(Context context, String pacote) {
        try {
            PackageManager pm = context.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pacote, 0);
            CharSequence label = pm.getApplicationLabel(info);
            return label == null ? pacote : label.toString();
        } catch (Exception e) {
            return pacote;
        }
    }
}
