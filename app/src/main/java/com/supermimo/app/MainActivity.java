package com.supermimo.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.AnimationSet;
import android.view.animation.TranslateAnimation;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import java.util.Calendar;

/**
 * Super MiMo — Tela 1: Painel Inicial.
 * Tela de leitura rapida e comandos de um toque: aqui nao ha chat.
 * A conversa fica no botao central do robo (ChatActivity).
 *
 * Localizacao e clima agora sao REAIS:
 * usam o GPS do aparelho e a Open-Meteo (gratuita e sem chave).
 * Se algo falhar, o MiMo mostra o ultimo dado guardado, sem inventar nada.
 * Os demais cartoes (pulso, agenda, passos e sono) seguem simulados
 * e serao conectados ao aparelho nas proximas etapas.
 */
public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_PROMPT = "prompt_inicial";
    private static final int REQUEST_LOCAL = 1201;

    private MemoryStore store;

    // ----- Dados ainda simulados (proximas etapas) -----
    private static final String SIM_PULSO = "3 notificações importantes resumidas • Tudo em dia por aqui";
    private static final String SIM_AGENDA = "Próximo compromisso às 16:30 • 2 tarefas preparatórias";
    private static final String SIM_EVENTO = "Passeio pelo Vale da Lua (Atacama)";
    private static final int SIM_PROGRESSO = 45;
    private static final String SIM_PASSOS = "7.840";
    private static final String SIM_SONO = "7h30";

    private View statusDot, agendaTrack, agendaFill;
    private TextView txtStatusPill, txtGreeting, txtPlace, txtWeather;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new MemoryStore(this);

        statusDot = findViewById(R.id.viewStatusDot);
        agendaTrack = findViewById(R.id.agendaProgressTrack);
        agendaFill = findViewById(R.id.agendaProgressFill);

        txtStatusPill = findViewById(R.id.txtStatusPill);
        txtGreeting = findViewById(R.id.txtGreeting);
        txtPlace = findViewById(R.id.txtPlace);
        txtWeather = findViewById(R.id.txtWeather);

        TextView txtPulso = findViewById(R.id.txtPulsoResumo);
        TextView txtAgenda = findViewById(R.id.txtAgendaResumo);
        TextView txtEvento = findViewById(R.id.txtEventoTitulo);
        TextView txtPassos = findViewById(R.id.txtPassos);
        TextView txtSono = findViewById(R.id.txtSono);

        updateConnectionStatus();
        txtGreeting.setText(buildGreeting());

        // Primeiro mostramos o que ja esta guardado, depois buscamos o novo.
        showSavedPlaceAndWeather();
        startLocationAndWeather();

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

        // Tocar no local ou no clima atualiza na hora
        View placeRow = findViewById(R.id.txtPlace);
        placeRow.setOnClickListener(v -> refreshPlaceAndWeather(true));
        txtWeather.setOnClickListener(v -> refreshPlaceAndWeather(true));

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
        updateConnectionStatus();
        txtGreeting.setText(buildGreeting());
    }

    // ==================== STATUS DE CONEXAO ====================

    private void updateConnectionStatus() {
        if (isOnline()) {
            statusDot.setBackgroundResource(R.drawable.bg_dot_green);
            txtStatusPill.setText("MiMo • Conectado ao Xiaomi 17 Ultra");
        } else {
            statusDot.setBackgroundResource(R.drawable.bg_dot_gray);
            txtStatusPill.setText("MiMo • Sem internet • Funções locais");
        }
    }

    // ==================== LOCALIZACAO E CLIMA ====================

    /** Mostra o que ja estava guardado, para a tela nunca ficar vazia. */
    private void showSavedPlaceAndWeather() {
        String place = store.getPlace();
        String weather = store.getWeather();

        txtPlace.setText(place.isEmpty() ? "Descobrindo sua localização…" : place);
        txtWeather.setText(weather.isEmpty() ? "--" : weather);
    }

    /** Pede permissao (se precisar) e busca localizacao e clima. */
    private void startLocationAndWeather() {
        if (LocationHelper.temPermissao(this)) {
            refreshPlaceAndWeather(false);
        } else {
            txtPlace.setText("Toque para autorizar a localização");
            txtWeather.setText("--");
            ActivityCompat.requestPermissions(this, new String[] {
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQUEST_LOCAL);
        }
    }

    /** Busca a posicao atual e, em seguida, o clima de verdade. */
    private void refreshPlaceAndWeather(boolean avisar) {
        if (!LocationHelper.temPermissao(this)) {
            txtPlace.setText("Toque para autorizar a localização");
            ActivityCompat.requestPermissions(this, new String[] {
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQUEST_LOCAL);
            return;
        }

        txtPlace.setText("Descobrindo sua localização…");

        LocationHelper.buscarLocalizacao(this, new LocationHelper.LocationListener() {
            @Override
            public void onLocation(double latitude, double longitude, String cidade) {
                store.setLastCoords(latitude, longitude);

                if (cidade != null && !cidade.isEmpty()) {
                    store.setPlace(cidade);
                    txtPlace.setText(cidade);
                } else if (store.getPlace().isEmpty()) {
                    txtPlace.setText("Localização encontrada");
                } else {
                    txtPlace.setText(store.getPlace());
                }

                buscarClima(latitude, longitude);
            }

            @Override
            public void onError(String erro) {
                String guardado = store.getPlace();
                txtPlace.setText(guardado.isEmpty() ? "Localização indisponível" : guardado);

                // Mesmo sem posicao nova, tentamos o clima da ultima conhecida.
                double lat = store.getLastLat();
                double lon = store.getLastLon();
                if (lat != 0 || lon != 0) {
                    buscarClima(lat, lon);
                } else if (avisar) {
                    txtWeather.setText("--");
                }
            }
        });
    }

    private void buscarClima(double latitude, double longitude) {
        if (!isOnline()) {
            String guardado = store.getWeather();
            txtWeather.setText(guardado.isEmpty() ? "--" : guardado);
            return;
        }

        txtWeather.setText("…");

        WeatherHelper.buscarClima(latitude, longitude, new WeatherHelper.WeatherListener() {
            @Override
            public void onWeather(String temperatura, String descricao) {
                store.setWeather(temperatura, descricao);
                txtWeather.setText(temperatura);
                txtWeather.setContentDescription("Clima: " + descricao);
            }

            @Override
            public void onError(String erro) {
                String guardado = store.getWeather();
                txtWeather.setText(guardado.isEmpty() ? "--" : guardado);
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode != REQUEST_LOCAL) {
            return;
        }

        boolean concedida = false;
        for (int r : grantResults) {
            if (r == PackageManager.PERMISSION_GRANTED) {
                concedida = true;
                break;
            }
        }

        if (concedida) {
            refreshPlaceAndWeather(false);
        } else {
            txtPlace.setText("Localização não autorizada");
            txtWeather.setText("--");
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
