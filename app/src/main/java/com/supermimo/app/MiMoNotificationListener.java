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
 * Captura:
 *  - mensagens de aplicativos, inclusive de grupos, quando ha conteudo;
 *  - notificacoes importantes do sistema, como atualizacoes de seguranca,
 *    bateria, armazenamento e permissoes;
 *
 * Ignora:
 *  - resumos genericos sem conteudo ("3 mensagens novas");
 *  - ruido puro, como musica tocando, GPS ativo e downloads em andamento.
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
                if (!subtexto.isEmpty() && titulo.isEmpty()) {
                    titulo = subtexto;
                }
            }

            if (titulo.isEmpty() && texto.isEmpty()) {
                return;
            }

            // Aproveita o subtexto, que costuma trazer o nome do grupo.
            if (!subtexto.isEmpty() && !subtexto.equalsIgnoreCase(titulo)
                    && !titulo.contains(subtexto) && !texto.contains(subtexto)) {
                titulo = titulo.isEmpty() ? subtexto : titulo + " • " + subtexto;
            }

            Context ctx = getApplicationContext();

            if (NotificationHelper.deveIgnorar(ctx, pacote, titulo, texto)) {
                return;
            }

            String nomeApp = nomeDoAplicativo(this, pacote);

            NotificationHelper.guardar(ctx, pacote, nomeApp, titulo, texto);

        } catch (Exception ignored) {
            // O Radar nunca pode derrubar o sistema: falhas sao silenciosas.
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        // Mantido vazio de proposito: o Radar guarda o historico,
        // mesmo depois que o usuario limpa a barra de notificacoes.
    }

    /** Escolhe o melhor texto disponivel. */
    private String melhorTexto(CharSequence simples, CharSequence grande) {
        String g = grande == null ? "" : grande.toString().trim();
        if (!g.isEmpty()) {
            return g;
        }
        return simples == null ? "" : simples.toString().trim();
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

    /** Verifica se o texto tem conteudo de verdade. */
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
