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
 * Entende melhor aplicativos de mensagem:
 *  - WhatsApp, Telegram e Instagram mandam varias notificacoes juntas,
 *    inclusive as de GRUPO, que chegam em formato diferente;
 *  - resumos sem conteudo ("3 mensagens novas") continuam sendo ignorados,
 *    porque nao ajudam em nada;
 *  - resumos com conteudo de verdade ("Joao: bora almocar?") sao guardados,
 *    com o nome do grupo junto.
 *
 * Nada e enviado para a internet sem o usuario pedir.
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

            Bundle extras = n.extras;
            if (extras == null) {
                return;
            }

            CharSequence tituloCs = extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence textoCs = extras.getCharSequence(Notification.EXTRA_TEXT);
            CharSequence textoGrandeCs = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
            CharSequence resumoCs = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT);
            CharSequence subtextoCs = extras.getCharSequence(Notification.EXTRA_SUB_TEXT);
            CharSequence infoCs = extras.getCharSequence(Notification.EXTRA_INFO_TEXT);

            String titulo = tituloCs == null ? "" : tituloCs.toString().trim();
            String texto = melhorTexto(textoCs, textoGrandeCs);
            String subtexto = primeiroPreenchido(subtextoCs, resumoCs, infoCs);

            // Notificacao "guarda-chuva" de grupo: só serve se tiver conteudo real.
            boolean ehResumoDeGrupo = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
            if (ehResumoDeGrupo) {
                if (!temConteudoReal(texto)) {
                    return;
                }
                // Aproveita o resumo, mas deixando claro que vem de grupo.
                if (!subtexto.isEmpty() && !titulo.contains(subtexto)) {
                    titulo = titulo.isEmpty() ? subtexto : titulo;
                }
            }

            if (titulo.isEmpty() && texto.isEmpty()) {
                return;
            }

            // Se o app mandou um subtexto com o nome do grupo, aproveitamos.
            if (!subtexto.isEmpty() && !subtexto.equalsIgnoreCase(titulo)
                    && !texto.contains(subtexto)) {
                titulo = titulo.isEmpty() ? subtexto : titulo + " • " + subtexto;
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

    /**
     * Escolhe o melhor texto disponivel. O texto grande costuma trazer
     * a mensagem completa, inclusive em grupos do WhatsApp.
     */
    private String melhorTexto(CharSequence simples, CharSequence grande) {
        String g = grande == null ? "" : grande.toString().trim();
        if (!g.isEmpty()) {
            return g;
        }
        String s = simples == null ? "" : simples.toString().trim();
        return s;
    }

    /** Devolve o primeiro texto preenchido entre varias opcoes. */
    private String primeiroPreenchido(CharSequence... opcoes) {
        for (CharSequence c : opcoes) {
            if (c != null) {
                String t = c.toString().trim();
                if (!t.isEmpty()) {
                    return t;
                }
            }
        }
        return "";
    }

    /**
     * Verifica se o texto tem conteudo de verdade, e nao apenas
     * avisos genericos como "3 mensagens novas".
     */
    private boolean temConteudoReal(String texto) {
        if (texto == null || texto.trim().isEmpty()) {
            return false;
        }
        String t = texto.trim().toLowerCase(new java.util.Locale("pt", "BR"));

        String[] inuteis = {
                "mensagens novas", "novas mensagens", "new messages",
                "mensagem nova", "nova mensagem", "notifications", "notificacoes"
        };
        for (String i : inuteis) {
            if (t.equals(i) || t.matches("\\d+\\s*" + i + ".*")) {
                return false;
            }
        }
        return t.length() > 3;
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
