package com.supermimo.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.AnimationSet;
import android.view.animation.TranslateAnimation;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.util.Calendar;

/**
 * Super MiMo — Tela 1: Painel Inicial.
 * Tela apenas de leitura rapida e comandos de um toque: aqui nao ha chat.
 * A conversa fica no botao central do robo (ChatActivity).
 *
 * Os numeros exibidos (notificacoes, agenda, passos e sono) sao SIMULADOS
 * e realistas, conforme combinado: primeiro validamos o visual, e as
 * integracoes reais com o aparelho entram na etapa seguinte.
 */
public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_PROMPT = "prompt_inicial";

    private MemoryStore store;

    // ----- Dados simulados (serao substituidos por dados reais) -----
    private static final String SIM_LOCAL = "San Pedro do Atacama, Chile";
    private static final String SIM_CLIMA = "22°C";
    private static final String SIM_PULSO = "3 notificações importantes resumidas • Tudo em dia por aqui";
    private static final String SIM_AGENDA = "Próximo compromisso às 16:30 • 2 tarefas preparatórias";
    private static final String SIM_EVENTO = "Passeio pelo Vale da Lua (Atacama)";
    private static final int SIM_PROGRESSO = 45;
    private static final String SIM_PASSOS = "7.840";
    private static final String SIM_SONO = "7h30";

    private View statusDot, agendaTrack, agendaFill;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new MemoryStore(this);

        statusDot = findViewById(R.id.viewStatusDot);
        agendaTrack = findViewById(R.id.agendaProgressTrack);
        agendaFill = findViewById(R.id.agendaProgressFill);

        TextView txtStatusPill = findViewById(R.id.txtStatusPill);
        TextView txtGreeting = findViewById(R.id.txtGreeting);
        TextView txtPlace = findViewById(R.id.txtPlace);
        TextView txtWeather = findViewById(R.id.txtWeather);
        TextView txtPulso = findViewById(R.id.txtPulsoResumo);
        TextView txtAgenda = findViewById(R.id.txtAgendaResumo);
        TextView txtEvento = findViewById(R.id.txtEventoTitulo);
        TextView txtPassos = findViewById(R.id.txtPassos);
        TextView txtSono = findViewById(R.id.txtSono);

        // ---------- Cabecalho ----------
        if (isOnline()) {
            statusDot.setBackgroundResource(R.drawable.bg_dot_green);
            txtStatusPill.setText("MiMo • Conectado ao Xiaomi 17 Ultra");
        } else {
            statusDot.setBackgroundResource(R.drawable.bg_dot_gray);
            txtStatusPill.setText("MiMo • Sem internet • Funções locais");
        }

        txtGreeting.setText(buildGreeting());
        txtPlace.setText(SIM_LOCAL);
        txtWeather.setText(SIM_CLIMA);

        // ---------- Dados simulados dos cartoes ----------
        txtPulso.setText(SIM_PULSO);
        txtAgenda.setText(SIM_AGENDA);
        txtEvento.setText(SIM_EVENTO);
        txtPassos.setText(SIM_PASSOS);
        txtSono.setText(SIM_SONO);

        // ---------- Menu inferior ----------
        View navBar = findViewById(R.id.navBar);
        if (navBar != null) {
            new NavBarHelper(this, navBar, NavBarHelper.TAB_HOME);
        }

        // ---------- Acoes ----------
        findViewById(R.id.btnSearch).setOnClickListener(v ->
                startActivity(new Intent(this, SearchActivity.class)));

        findViewById(R.id.btnSettings).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        findViewById(R.id.btnVerResumo).setOnClickListener(v -> openChat(
                "Me mostre o resumo das notificações importantes de hoje."));

        findViewById(R.id.btnVerDetalhes).setOnClickListener(v -> openChat(
                "Me dê os detalhes e a pauta do compromisso: " + SIM_EVENTO + "."));

        findViewById(R.id.cardPulso).setOnClickListener(v -> openChat(
                "O que aconteceu no meu celular hoje? Me dê o resumo."));

        findViewById(R.id.cardAgenda).setOnClickListener(v -> openChat(
                "Como está minha agenda de hoje e qual é o próximo passo?"));

        findViewById(R.id.boxPassos).setOnClickListener(v -> openChat(
                "Como estão meus passos e minha atividade hoje?"));

        findViewById(R.id.boxSono).setOnClickListener(v -> openChat(
                "Como foi meu sono e o que posso melhorar?"));

        // ---------- Atalhos rapidos ----------
        findViewById(R.id.chipOrganize).setOnClickListener(v -> openChat(
                "Organize meu dia: sugira uma priorização inteligente para hoje."));

        findViewById(R.id.chipApps).setOnClickListener(v -> openChat(
                "Quais aplicativos você pode me ajudar a usar no meu celular?"));

        findViewById(R.id.chipFiles).setOnClickListener(v -> openChat(
                "Como você pode me ajudar a encontrar arquivos no celular?"));

        findViewById(R.id.chipAuto).setOnClickListener(v -> openChat(
                "Que tarefas automáticas você pode fazer por mim no dia a dia?"));

        // ---------- Barra de progresso e entrada animada ----------
        applyProgress(SIM_PROGRESSO);
        playEntryAnimation();
    }

    @Override
    protected void onResume() {
        super.onResume();
        TextView txtStatusPill = findViewById(R.id.txtStatusPill);
        if (isOnline()) {
            statusDot.setBackgroundResource(R.drawable.bg_dot_green);
            txtStatusPill.setText("MiMo • Conectado ao Xiaomi 17 Ultra");
        } else {
            statusDot.setBackgroundResource(R.drawable.bg_dot_gray);
            txtStatusPill.setText("MiMo • Sem internet • Funções locais");
        }
    }

    // ==================== SAUDACAO ====================

    private String buildGreeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String prefix;
        if (hour >= 5 && hour < 12) {
            prefix = "Bom dia";
        } else if (hour >= 12 && hour < 18) {
            prefix = "Boa tarde";
        } else {
            prefix = "Boa noite";
        }
        String name = extractName();
        return name.isEmpty() ? prefix + "!" : prefix + ", " + name;
    }

    private String extractName() {
        String profile = store.getProfile();
        if (!profile.isEmpty()) {
            try {
                String lower = profile.toLowerCase();
                int idx = lower.indexOf("me chamo ");
                if (idx >= 0) {
                    String rest = profile.substring(idx + 9).trim();
                    StringBuilder name = new StringBuilder();
                    for (char c : rest.toCharArray()) {
                        if (Character.isLetter(c)) {
                            name.append(c);
                        } else {
                            break;
                        }
                    }
                    if (name.length() > 0) {
                        String n = name.toString();
                        return n.substring(0, 1).toUpperCase() + n.substring(1);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        // Dado simulado: usado enquanto o perfil nao informa o nome.
        return "Ricardo";
    }

    // ==================== NAVEGACAO ====================

    private void openChat(String prompt) {
        Intent i = new Intent(this, ChatActivity.class);
        if (prompt != null && !prompt.isEmpty()) {
            i.putExtra(EXTRA_PROMPT, prompt);
        }
        startActivity(i);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    // ==================== BARRA DE PROGRESSO ====================

    private void applyProgress(int percent) {
        if (agendaTrack == null || agendaFill == null) {
            return;
        }
        final int p = Math.max(0, Math.min(100, percent));
        agendaTrack.post(() -> {
            int total = agendaTrack.getWidth();
            ViewGroup.LayoutParams lp = agendaFill.getLayoutParams();
            lp.width = (int) (total * (p / 100.0f));
            agendaFill.setLayoutParams(lp);
        });
    }

    // ==================== ENTRADA ANIMADA ====================

    private void playEntryAnimation() {
        int[] ids = {R.id.cardPulso, R.id.cardAgenda, R.id.cardRotina, R.id.shortcutsRow};
        int delay = 60;
        for (int id : ids) {
            View v = findViewById(id);
            if (v == null) {
                continue;
            }
            AnimationSet set = new AnimationSet(true);
            AlphaAnimation fade = new AlphaAnimation(0f, 1f);
            fade.setDuration(420);
            TranslateAnimation slide = new TranslateAnimation(0f, 0f, 24f, 0f);
            slide.setDuration(420);
            set.addAnimation(fade);
            set.addAnimation(slide);
            set.setStartOffset(delay);
            v.startAnimation(set);
            delay += 90;
        }
    }

    // ==================== CONEXAO ====================

    private boolean isOnline() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                    getSystemService(CONNECTIVITY_SERVICE);
            android.net.NetworkInfo net = cm.getActiveNetworkInfo();
            return net != null && net.isConnected();
        } catch (Exception e) {
            return true;
        }
    }
}
