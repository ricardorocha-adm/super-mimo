package com.supermimo.app;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

/**
 * Menu inferior do Super MiMo: 5 botoes fixos.
 * Inicio • Espacos • [MiMo central] • Agentes • Historico
 * Ilumina em ciano apenas a aba ativa e navega entre as telas.
 *
 * Espacos e Agentes ainda nao existem: em vez de abrir uma tela,
 * mostram um aviso elegante explicando o que vem por ai.
 * Avisos em texto limpo, sem emojis.
 */
public class NavBarHelper {

    public static final int TAB_HOME = 0;
    public static final int TAB_SPACES = 1;
    public static final int TAB_MIMO = 2;
    public static final int TAB_AGENTS = 3;
    public static final int TAB_HISTORY = 4;

    private final Activity activity;
    private final int current;

    public NavBarHelper(Activity activity, View root, int current) {
        this.activity = activity;
        this.current = current;

        View navHome = root.findViewById(R.id.navHome);
        View navSpaces = root.findViewById(R.id.navSpaces);
        View navMimo = root.findViewById(R.id.navMimo);
        View navAgents = root.findViewById(R.id.navAgents);
        View navHistory = root.findViewById(R.id.navHistory);

        ImageView iHome = root.findViewById(R.id.navHomeIcon);
        ImageView iSpaces = root.findViewById(R.id.navSpacesIcon);
        ImageView iAgents = root.findViewById(R.id.navAgentsIcon);
        ImageView iHistory = root.findViewById(R.id.navHistoryIcon);

        TextView lHome = root.findViewById(R.id.navHomeLabel);
        TextView lSpaces = root.findViewById(R.id.navSpacesLabel);
        TextView lAgents = root.findViewById(R.id.navAgentsLabel);
        TextView lHistory = root.findViewById(R.id.navHistoryLabel);

        int ativo = ContextCompat.getColor(activity, R.color.ciano);
        int inativo = ContextCompat.getColor(activity, R.color.texto_suave);

        lHome.setTextColor(current == TAB_HOME ? ativo : inativo);
        lSpaces.setTextColor(current == TAB_SPACES ? ativo : inativo);
        lAgents.setTextColor(current == TAB_AGENTS ? ativo : inativo);
        lHistory.setTextColor(current == TAB_HISTORY ? ativo : inativo);

        iHome.setAlpha(current == TAB_HOME ? 1.0f : 0.65f);
        iSpaces.setAlpha(current == TAB_SPACES ? 1.0f : 0.65f);
        iAgents.setAlpha(current == TAB_AGENTS ? 1.0f : 0.65f);
        iHistory.setAlpha(current == TAB_HISTORY ? 1.0f : 0.65f);

        navHome.setOnClickListener(v -> {
            if (current != TAB_HOME) {
                go(MainActivity.class);
            }
        });

        navSpaces.setOnClickListener(v -> mostrarAviso(
                "Espaços",
                "Em breve você vai poder organizar as conversas por assunto: "
                        + "trabalho, viagens, estudos, projetos.\n\n"
                        + "Cada espaço terá sua própria memória e seu próprio contexto, "
                        + "para o MiMo entender melhor cada área da sua vida."));

        navMimo.setOnClickListener(v -> {
            if (current != TAB_MIMO) {
                go(ChatActivity.class);
            }
        });

        navAgents.setOnClickListener(v -> mostrarAviso(
                "Agentes",
                "Em breve você vai poder escolher especialistas dentro do Super MiMo: "
                        + "um para estudos, um para trabalho, um para organização pessoal.\n\n"
                        + "Cada agente terá um jeito próprio de pensar e responder."));

        navHistory.setOnClickListener(v -> {
            if (current != TAB_HISTORY) {
                go(HistoryActivity.class);
            }
        });
    }

    /** Aviso elegante para recursos que ainda estao por vir. */
    private void mostrarAviso(String titulo, String mensagem) {
        try {
            new AlertDialog.Builder(activity)
                    .setTitle(titulo)
                    .setMessage(mensagem)
                    .setPositiveButton("Entendi", null)
                    .show();
        } catch (Exception ignored) {
        }
    }

    private void go(Class<?> target) {
        try {
            activity.startActivity(new Intent(activity, target));
            activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } catch (Exception e) {
            mostrarAviso("Tela indisponível",
                    "Não consegui abrir esta tela agora. Tente novamente em instantes.");
        }
    }
}
