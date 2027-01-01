package com.supermimo.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.AnimationSet;
import android.view.animation.TranslateAnimation;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Super MiMo — Tela 1: Painel Inicial.
 * Tela de leitura rapida e comandos de um toque: aqui nao ha chat.
 * A conversa fica no botao central do robo (ChatActivity).
 *
 * Regras desta versao:
 *  - O corpo do cartao Radar MiMo nao envia mensagem. So o botao "Ver resumo".
 *  - O botao "Ver detalhes" da Agenda abre uma caixa com os proximos dias.
 *    So vai para a conversa quando o usuario escolhe um compromisso la dentro.
 *  - Todos os avisos usam o padrao elegante do DialogHelper.
 */
public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_PROMPT = "prompt_inicial";
    private static final int REQUEST_LOCAL = 1201;
    private static final int REQUEST_AGENDA = 1202;
    private static final int REQUEST_RADAR = 1203;
    private static final int PERIODO_TOQUE_RESUMO = 1500;

    private MemoryStore store;

    private static final int SIM_PROGRESSO = 45;

    private View statusDot, agendaTrack, agendaFill;
    private TextView txtStatusPill, txtGreeting;
    private TextView txtHour, txtDateFull, txtPlace, txtWeather, txtWeatherDesc;
    private TextView txtPulsoResumo, txtRadarBadge, txtBtnRadar;
    private ImageView btnRadarControl;
    private TextView txtAgendaResumo, txtEventoTitulo, btnVerDetalhes;

    private boolean enviandoResumo = false;
    private long ultimoToqueResumo = 0L;

    // ----- Relogio vivo -----
    private final Handler relogio = new Handler(Looper.getMainLooper());
    private boolean relogioAtivo = false;
    private final Runnable tique = new Runnable() {
        @Override
        public void run() {
            atualizarRelogio();
            if (relogioAtivo) {
                relogio.postDelayed(this, 20000);
            }
        }
    };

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
        txtHour = findViewById(R.id.txtHour);
        txtDateFull = findViewById(R.id.txtDateFull);
        txtPlace = findViewById(R.id.txtPlace);
        txtWeather = findViewById(R.id.txtWeather);
        txtWeatherDesc = findViewById(R.id.txtWeatherDesc);
        txtPulsoResumo = findViewById(R.id.txtPulsoResumo);
        txtRadarBadge = findViewById(R.id.txtRadarBadge);
        txtBtnRadar = findViewById(R.id.txtBtnRadar);
        btnRadarControl = findViewById(R.id.btnRadarControl);
        txtAgendaResumo = findViewById(R.id.txtAgendaResumo);
        txtEventoTitulo = findViewById(R.id.txtEventoTitulo);
        btnVerDetalhes = findViewById(R.id.btnVerDetalhes);

        updateConnectionStatus();
        txtGreeting.setText(buildGreeting());
        atualizarRelogio();

        showSavedPlaceAndWeather();
        startLocationAndWeather();

        atualizarRadar();

        showSavedAgenda();
        startAgenda();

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

        View cardAgora = findViewById(R.id.cardAgora);
        if (cardAgora != null) {
            cardAgora.setOnClickListener(v -> {
                atualizarRelogio();
                refreshPlaceAndWeather(true);
            });
        }
        txtPlace.setOnClickListener(v -> refreshPlaceAndWeather(true));
        txtWeather.setOnClickListener(v -> refreshPlaceAndWeather(true));

        // ---------- Radar MiMo ----------
        // O corpo do cartao NAO envia mensagem. Apenas o botao explicito age.
        View cardPulso = findViewById(R.id.cardPulso);
        if (cardPulso != null) {
            cardPulso.setOnClickListener(null);
            cardPulso.setClickable(false);
            cardPulso.setFocusable(false);
        }

        View botaoResumo = findViewById(R.id.btnVerResumo);
        if (botaoResumo != null) {
            botaoResumo.setOnClickListener(v -> aoTocarEmVerResumo());
        }

        if (btnRadarControl != null) {
            btnRadarControl.setOnClickListener(v -> mostrarControleDoRadar());
        }

        // ---------- Agenda ----------
        findViewById(R.id.cardAgenda).setOnClickListener(v -> {
            if (AgendaHelper.temPermissao(this)) {
                refreshAgenda(true);
            } else {
                pedirPermissaoAgenda();
            }
        });

        txtAgendaResumo.setOnClickListener(v -> {
            if (AgendaHelper.temPermissao(this)) {
                refreshAgenda(true);
            } else {
                pedirPermissaoAgenda();
            }
        });

        // "Ver detalhes" agora abre a caixa da agenda, sem sair do painel.
        btnVerDetalhes.setOnClickListener(v -> abrirCaixaDaAgenda());

        // ---------- Atalhos rapidos ----------
        findViewById(R.id.chipOrganize).setOnClickListener(v -> openChat(
                "Organize meu dia: sugira uma priorização inteligente para hoje."));

        findViewById(R.id.chipApps).setOnClickListener(v -> openChat(
                "Quais aplicativos você pode me ajudar a usar no meu celular?"));

        findViewById(R.id.chipFiles).setOnClickListener(v -> openChat(
                "Como você pode me ajudar a encontrar arquivos no celular?"));

        findViewById(R.id.chipAuto).setOnClickListener(v -> openChat(
                "Que tarefas automáticas você pode fazer por mim no dia a dia?"));

        applyProgress(SIM_PROGRESSO);
        playEntryAnimation();
    }

    @Override
    protected void onResume() {
        super.onResume();
        enviandoResumo = false;
        habilitarBotaoResumo(true);
        updateConnectionStatus();
        txtGreeting.setText(buildGreeting());
        iniciarRelogio();
        atualizarRadar();
        if (LocationHelper.temPermissao(this)) {
            refreshPlaceAndWeather(false);
        }
        if (AgendaHelper.temPermissao(this)) {
            refreshAgenda(false);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        pararRelogio();
    }

    // ==================== RELOGIO, DATA E FUSO ====================

    private void iniciarRelogio() {
        if (relogioAtivo) {
            return;
        }
        relogioAtivo = true;
        relogio.post(tique);
    }

    private void pararRelogio() {
        relogioAtivo = false;
        relogio.removeCallbacks(tique);
    }

    private void atualizarRelogio() {
        try {
            Locale ptBr = new Locale("pt", "BR");
            Date agora = new Date();

            SimpleDateFormat horaFmt = new SimpleDateFormat("HH:mm", ptBr);
            txtHour.setText(horaFmt.format(agora));

            SimpleDateFormat semanaFmt = new SimpleDateFormat("EEEE", ptBr);
            String semana = capitalizar(semanaFmt.format(agora));

            SimpleDateFormat restoFmt = new SimpleDateFormat("d 'de' MMMM 'de' yyyy", ptBr);
            String resto = restoFmt.format(agora);

            String fuso = TimeHelper.fusoCurto();

            if (fuso == null || fuso.isEmpty()) {
                txtDateFull.setText(semana + ", " + resto);
            } else {
                txtDateFull.setText(semana + ", " + resto + " • " + fuso);
            }
        } catch (Exception ignored) {
        }
    }

    private String capitalizar(String texto) {
        if (texto == null || texto.isEmpty()) {
            return "";
        }
        return texto.substring(0, 1).toUpperCase(new Locale("pt", "BR")) + texto.substring(1);
    }

    // ==================== RADAR MIMO ====================

    private void atualizarRadar() {
        try {
            boolean ligado = NotificationHelper.temPermissao(this);

            if (txtRadarBadge != null) {
                txtRadarBadge.setText(ligado ? "Ligado" : "Desligado");
                txtRadarBadge.setTextColor(getResources().getColor(
                        ligado ? R.color.ciano : R.color.texto_suave, getTheme()));
            }

            if (txtPulsoResumo != null) {
                txtPulsoResumo.setText(NotificationHelper.resumoParaPainel(this));
            }

            if (txtBtnRadar != null) {
                txtBtnRadar.setText(ligado ? "Ver resumo" : "Ativar Radar");
            }

            if (btnRadarControl != null) {
                btnRadarControl.setVisibility(ligado ? View.VISIBLE : View.GONE);
            }
        } catch (Exception ignored) {
        }
    }

    private void aoTocarEmVerResumo() {
        long agora = System.currentTimeMillis();

        if (enviandoResumo || (agora - ultimoToqueResumo) < PERIODO_TOQUE_RESUMO) {
            return;
        }

        ultimoToqueResumo = agora;

        if (!NotificationHelper.temPermissao(this)) {
            explicarPermissaoDoRadar();
            return;
        }

        int total = NotificationHelper.contar(this);
        if (total == 0) {
            Toast.makeText(this,
                    "Radar ligado. Assim que chegar uma notificação, ela aparece aqui.",
                    Toast.LENGTH_LONG).show();
            atualizarRadar();
            return;
        }

        enviandoResumo = true;
        habilitarBotaoResumo(false);

        try {
            openChat("Faça um resumo das minhas notificações do celular "
                    + "e diga o que é importante.");
        } catch (Exception e) {
            enviandoResumo = false;
            habilitarBotaoResumo(true);
            Toast.makeText(this, "Não consegui abrir a conversa agora.", Toast.LENGTH_SHORT).show();
        }
    }

    private void habilitarBotaoResumo(boolean habilitado) {
        View botao = findViewById(R.id.btnVerResumo);
        if (botao == null) {
            return;
        }
        botao.setEnabled(habilitado);
        botao.setAlpha(habilitado ? 1.0f : 0.5f);
    }

    private void explicarPermissaoDoRadar() {
        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_radar)
                .titulo("Ligar o Radar MiMo")
                .mensagem("O Radar MiMo lê as notificações que chegam no seu celular "
                        + "para resumir o que importa e avisar você do que é importante.\n\n"
                        + "Tudo fica guardado apenas aqui no aparelho. Nada é enviado "
                        + "para lugar nenhum sem você pedir, e códigos de verificação "
                        + "aparecem sempre escondidos.\n\n"
                        + "Na próxima tela, procure por Super MiMo e ligue o interruptor.")
                .positivo("Abrir configurações", this::abrirConfiguracaoDoRadar)
                .negativo("Agora não", null)
                .exibir();
    }

    private void abrirConfiguracaoDoRadar() {
        try {
            startActivityForResult(NotificationHelper.abrirTelaDePermissao(), REQUEST_RADAR);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
                Toast.makeText(this,
                        "Abra Acesso a notificações e ative o Super MiMo por lá.",
                        Toast.LENGTH_LONG).show();
            } catch (Exception ignored) {
            }
        }
    }

    private void mostrarControleDoRadar() {
        boolean ligado = NotificationHelper.temPermissao(this);

        if (!ligado) {
            DialogHelper.mostrar(this)
                    .icone(R.drawable.ic_radar)
                    .titulo("Radar MiMo")
                    .mensagem("O Radar está desligado.\n\n"
                            + "Quando ligado, ele lê as notificações do seu celular "
                            + "para resumir o que importa. Tudo fica guardado apenas "
                            + "no aparelho.")
                    .positivo("Ativar Radar", this::explicarPermissaoDoRadar)
                    .negativo("Fechar", null)
                    .exibir();
            return;
        }

        int total = NotificationHelper.contar(this);
        int sistema = NotificationHelper.contarSistema(this);
        int apps = NotificationHelper.contarApps(this);
        boolean incluirSistema = NotificationHelper.incluirSistema(this);

        String mensagem;

        if (total == 0) {
            mensagem = "O Radar MiMo está ligado e atento.\n\n"
                    + "Assim que chegar uma notificação, ela aparece aqui no painel "
                    + "e eu posso resumir para você.";
        } else {
            mensagem = "O Radar MiMo está ligado.\n\n"
                    + "Notificações guardadas: " + total + "\n"
                    + "Sendo do sistema: " + sistema + "\n"
                    + "Aplicativos monitorados: " + apps;
        }

        mensagem += "\n\nNotificações do sistema: "
                + (incluirSistema ? "incluídas" : "ignoradas")
                + "\n\nElas trazem atualizações, segurança, bateria, "
                + "armazenamento e avisos importantes do aparelho.";

        final boolean novoValor = !incluirSistema;

        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_radar)
                .titulo("Radar MiMo")
                .mensagem(mensagem)
                .positivo(incluirSistema ? "Ignorar sistema" : "Incluir sistema", () -> {
                    NotificationHelper.setIncluirSistema(MainActivity.this, novoValor);
                    if (!novoValor) {
                        NotificationHelper.limparSistema(MainActivity.this);
                    }
                    atualizarRadar();
                    Toast.makeText(MainActivity.this,
                            novoValor ? "Notificações do sistema incluídas"
                                      : "Notificações do sistema ignoradas",
                            Toast.LENGTH_SHORT).show();
                })
                .neutro("Limpar tudo", () -> {
                    NotificationHelper.limparTudo(MainActivity.this);
                    atualizarRadar();
                    Toast.makeText(MainActivity.this, "Radar limpo", Toast.LENGTH_SHORT).show();
                })
                .negativo("Fechar", null)
                .exibir();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_RADAR) {
            atualizarRadar();
            if (NotificationHelper.temPermissao(this)) {
                Toast.makeText(this, "Radar MiMo ligado.", Toast.LENGTH_SHORT).show();
            }
        }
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

    private void showSavedPlaceAndWeather() {
        String place = store.getPlace();
        String weather = store.getWeather();
        String desc = store.getWeatherDesc();

        txtPlace.setText(place.isEmpty() ? "Descobrindo sua localização…" : place);
        txtWeather.setText(weather.isEmpty() ? "--" : weather);
        txtWeatherDesc.setText(desc);
    }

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
            txtWeatherDesc.setText(store.getWeatherDesc());
            return;
        }

        txtWeather.setText("…");

        WeatherHelper.buscarClima(latitude, longitude, new WeatherHelper.WeatherListener() {
            @Override
            public void onWeather(String temperatura, String descricao) {
                store.setWeather(temperatura, descricao);
                txtWeather.setText(temperatura);
                txtWeatherDesc.setText(descricao);
                txtWeather.setContentDescription("Clima: " + descricao);
            }

            @Override
            public void onError(String erro) {
                String guardado = store.getWeather();
                txtWeather.setText(guardado.isEmpty() ? "--" : guardado);
                txtWeatherDesc.setText(store.getWeatherDesc());
            }
        });
    }

    // ==================== AGENDA ====================

    private void showSavedAgenda() {
        String titulo = store.getNextEventTitle();
        String resumo = store.getNextEventSummary();

        txtEventoTitulo.setText(titulo.isEmpty() ? "Lendo sua agenda…" : titulo);
        txtAgendaResumo.setText(resumo.isEmpty() ? "Buscando seus compromissos" : resumo);
    }

    private void startAgenda() {
        if (AgendaHelper.temPermissao(this)) {
            refreshAgenda(false);
        } else {
            txtEventoTitulo.setText("Toque para autorizar a agenda");
            txtAgendaResumo.setText("Deixe o MiMo ver seus compromissos");
        }
    }

    private void pedirPermissaoAgenda() {
        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_calendar)
                .titulo("Agenda do MiMo")
                .mensagem("Para mostrar seu próximo compromisso aqui no painel, "
                        + "o Super MiMo precisa de permissão para ler sua agenda.\n\n"
                        + "Suas informações ficam apenas no seu celular.")
                .positivo("Autorizar", () ->
                        ActivityCompat.requestPermissions(MainActivity.this,
                                new String[] { Manifest.permission.READ_CALENDAR },
                                REQUEST_AGENDA))
                .negativo("Agora não", null)
                .exibir();
    }

    private void refreshAgenda(boolean avisar) {
        if (!AgendaHelper.temPermissao(this)) {
            txtEventoTitulo.setText("Toque para autorizar a agenda");
            txtAgendaResumo.setText("Deixe o MiMo ver seus compromissos");
            return;
        }

        txtEventoTitulo.setText("Lendo sua agenda…");

        new Thread(() -> {
            final AgendaHelper.ProximoResultado r = AgendaHelper.buscarProximoCompromisso(this);

            runOnUiThread(() -> {
                if (r.semPermissao) {
                    txtEventoTitulo.setText("Toque para autorizar a agenda");
                    txtAgendaResumo.setText("Deixe o MiMo ver seus compromissos");
                    return;
                }

                if (!r.erro.isEmpty()) {
                    String guardado = store.getNextEventTitle();
                    txtEventoTitulo.setText(guardado.isEmpty() ? "Agenda indisponível" : guardado);
                    txtAgendaResumo.setText(guardado.isEmpty()
                            ? "Não consegui ler sua agenda agora" : store.getNextEventSummary());
                    return;
                }

                if (r.evento == null) {
                    String titulo = "Nenhum compromisso pela frente";
                    String resumo = "Dia livre • nada marcado nas próximas semanas";
                    txtEventoTitulo.setText(titulo);
                    txtAgendaResumo.setText(resumo);
                    store.setNextEvent(titulo, "", "", resumo);
                    applyProgress(100);
                    return;
                }

                String titulo = r.evento.titulo.isEmpty() ? "Compromisso sem título" : r.evento.titulo;
                String quando = AgendaHelper.descreverQuando(r.evento);
                String local = r.evento.local;

                StringBuilder texto = new StringBuilder();
                texto.append("Próximo compromisso ").append(quando.isEmpty() ? "em breve" : quando);
                if (r.totalProximos > 1) {
                    int outros = r.totalProximos - 1;
                    texto.append(" • ").append(outros)
                         .append(outros == 1 ? " outro compromisso" : " outros compromissos");
                }

                txtEventoTitulo.setText(titulo);
                txtAgendaResumo.setText(texto.toString());
                store.setNextEvent(titulo, quando, local, texto.toString());

                applyProgress(r.totalProximos > 3 ? 75 : 45);
            });
        }).start();
    }

    // ==================== CAIXA DA AGENDA ====================

    /**
     * Abre a caixa elegante com os compromissos dos proximos 7 dias.
     * O usuario continua no painel: so vai para a conversa se escolher
     * um compromisso ou pedir o resumo da semana.
     */
    private void abrirCaixaDaAgenda() {
        if (!AgendaHelper.temPermissao(this)) {
            pedirPermissaoAgenda();
            return;
        }

        btnVerDetalhes.setEnabled(false);
        btnVerDetalhes.setAlpha(0.5f);

        new Thread(() -> {
            final AgendaHelper.SemanaResultado r =
                    AgendaHelper.buscarProximosDias(this, AgendaHelper.DIAS_DA_CAIXA);

            runOnUiThread(() -> {
                btnVerDetalhes.setEnabled(true);
                btnVerDetalhes.setAlpha(1.0f);

                if (isFinishing()) {
                    return;
                }

                if (r.semPermissao) {
                    pedirPermissaoAgenda();
                    return;
                }

                if (!r.erro.isEmpty()) {
                    DialogHelper.mostrar(this)
                            .icone(R.drawable.ic_calendar)
                            .titulo("Agenda indisponível")
                            .mensagem(r.erro + "\n\nTente novamente em instantes.")
                            .positivo("Entendi", null)
                            .exibir();
                    return;
                }

                AgendaDialogHelper.mostrar(
                        this,
                        r.eventos,
                        (evento, descricao) -> openChat(
                                "Me dê os detalhes e uma pauta preparatória do meu compromisso: "
                                        + descricao + "."),
                        () -> openChat("Faça um resumo da minha semana: o que tenho na agenda "
                                + "nos próximos dias e o que merece mais atenção.")
                );
            });
        }).start();
    }

    // ==================== PERMISSOES ====================

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        boolean concedida = false;
        for (int r : grantResults) {
            if (r == PackageManager.PERMISSION_GRANTED) {
                concedida = true;
                break;
            }
        }

        if (requestCode == REQUEST_LOCAL) {
            if (concedida) {
                refreshPlaceAndWeather(false);
            } else {
                txtPlace.setText("Localização não autorizada");
                txtWeather.setText("--");
            }
            if (!AgendaHelper.temPermissao(this)) {
                txtAgendaResumo.postDelayed(this::pedirPermissaoAgenda, 900);
            }
            return;
        }

        if (requestCode == REQUEST_AGENDA) {
            if (concedida) {
                refreshAgenda(true);
            } else {
                txtEventoTitulo.setText("Agenda não autorizada");
                txtAgendaResumo.setText("Toque aqui para autorizar quando quiser");
            }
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
        int[] ids = {R.id.cardAgora, R.id.cardPulso, R.id.cardAgenda, R.id.shortcutsRow};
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
