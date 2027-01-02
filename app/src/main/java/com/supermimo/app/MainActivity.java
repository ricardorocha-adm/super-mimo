package com.supermimo.app;

import android.Manifest;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_PROMPT = "prompt";

    private static final Locale PT_BR = new Locale("pt", "BR");
    private static final long VALIDADE_CLIMA_MS = 30L * 60L * 1000L;
    private static final String PAINEL_PREFS = "super_mimo_painel";
    private static final String CLIMA_ATUALIZADO_EM = "clima_atualizado_em";

    private MemoryStore store;
    private ExportacaoPainel painelExportacao;

    private TextView txtStatusPill, txtGreeting, txtHour, txtDateFull;
    private TextView txtWeather, txtWeatherDesc, txtPlace;
    private TextView txtRadarBadge, txtPulsoResumo, txtBtnRadar;
    private TextView txtAgendaResumo, txtEventoTitulo;
    private View viewStatusDot, viewProfileBadge, btnRadarControl;
    private View agendaProgressTrack, agendaProgressFill;

    private boolean climaCarregando = false;
    private int climaGeracao = 0;
    private boolean abrirAgendaAoPermitir = false;

    private ActivityResultLauncher<String[]> seletorArquivos;
    private ActivityResultLauncher<String[]> permissaoLocalizacao;
    private ActivityResultLauncher<String> permissaoAgenda;

    private final Handler relogio = new Handler(Looper.getMainLooper());
    private final Runnable tarefaRelogio = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) return;
            atualizarRelogio();
            relogio.postDelayed(this, 30000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new MemoryStore(this);
        BackupExportHelper.aoAbrir(this);
        painelExportacao = new ExportacaoPainel(this);

        txtStatusPill = findViewById(R.id.txtStatusPill);
        txtGreeting = findViewById(R.id.txtGreeting);
        txtHour = findViewById(R.id.txtHour);
        txtDateFull = findViewById(R.id.txtDateFull);
        txtWeather = findViewById(R.id.txtWeather);
        txtWeatherDesc = findViewById(R.id.txtWeatherDesc);
        txtPlace = findViewById(R.id.txtPlace);
        txtRadarBadge = findViewById(R.id.txtRadarBadge);
        txtPulsoResumo = findViewById(R.id.txtPulsoResumo);
        txtBtnRadar = findViewById(R.id.txtBtnRadar);
        txtAgendaResumo = findViewById(R.id.txtAgendaResumo);
        txtEventoTitulo = findViewById(R.id.txtEventoTitulo);
        viewStatusDot = findViewById(R.id.viewStatusDot);
        viewProfileBadge = findViewById(R.id.viewProfileBadge);
        btnRadarControl = findViewById(R.id.btnRadarControl);
        agendaProgressTrack = findViewById(R.id.agendaProgressTrack);
        agendaProgressFill = findViewById(R.id.agendaProgressFill);

        registrarRetornos();
        configurarCliques();
        configurarMenuInferior();
    }

    @Override
    protected void onStart() {
        super.onStart();
        relogio.removeCallbacks(tarefaRelogio);
        relogio.post(tarefaRelogio);
    }

    @Override
    protected void onResume() {
        super.onResume();
        atualizarSaudacao();
        atualizarRelogio();
        atualizarIdentidade();
        atualizarRadar();
        atualizarClima(false);
        atualizarAgenda();
    }

    @Override
    protected void onStop() {
        relogio.removeCallbacks(tarefaRelogio);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (painelExportacao != null) painelExportacao.fechar();
        super.onDestroy();
    }

    // ==================== PERMISSOES ====================

    private void registrarRetornos() {
        seletorArquivos = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(), this::abrirArquivo);

        permissaoLocalizacao = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), r -> {
                    boolean ok = Boolean.TRUE.equals(r.get(Manifest.permission.ACCESS_FINE_LOCATION))
                            || Boolean.TRUE.equals(r.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                    if (ok) atualizarClima(true);
                    else {
                        atualizarClima(false);
                        aviso("Sem a permissão de localização, não consigo atualizar o clima.");
                    }
                });

        permissaoAgenda = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), concedida -> {
                    boolean abrir = abrirAgendaAoPermitir;
                    abrirAgendaAoPermitir = false;
                    atualizarAgenda();
                    if (concedida && abrir) abrirSuaAgenda();
                    else if (!concedida) aviso("Sem a permissão da agenda, não consigo mostrar seus compromissos.");
                });
    }

    private void configurarCliques() {
        findViewById(R.id.txtTitle).setOnClickListener(v -> abrirTela(SpacesActivity.class));
        txtStatusPill.setOnClickListener(v -> abrirTela(SpacesActivity.class));
        findViewById(R.id.btnSettings).setOnClickListener(v -> abrirTela(SettingsActivity.class));
        findViewById(R.id.btnSearch).setOnClickListener(v -> abrirTela(SearchActivity.class));

        findViewById(R.id.cardAgora).setOnClickListener(v -> tocarAgora());
        txtPlace.setOnClickListener(v -> tocarAgora());

        findViewById(R.id.cardPulso).setOnClickListener(v -> resumoRapidoRadar());
        btnRadarControl.setOnClickListener(v -> controleRadar());
        findViewById(R.id.btnVerResumo).setOnClickListener(v -> verNotificacoes());

        View cardAgenda = findViewById(R.id.cardAgenda);
        cardAgenda.setOnClickListener(null);
        cardAgenda.setClickable(false);
        findViewById(R.id.btnVerDetalhes).setOnClickListener(v -> abrirSuaAgenda());

        findViewById(R.id.chipOrganize).setOnClickListener(v -> abrirSuaAgenda());
        findViewById(R.id.chipApps).setOnClickListener(v -> mostrarAplicativos());
        findViewById(R.id.chipFiles).setOnClickListener(v -> menuArquivos());
        findViewById(R.id.chipAuto).setOnClickListener(v -> menuAutomatico());
    }

    // ==================== TOPO ====================

    private void atualizarSaudacao() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String s = h < 6 ? "Boa noite" : h < 12 ? "Bom dia" : h < 18 ? "Boa tarde" : "Boa noite";
        String nome = "Ricardo";
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?i)\\bme\\s+chamo\\s+([\\p{L}][\\p{L}'-]*)")
                    .matcher(txt(store.getProfile()));
            if (m.find()) nome = m.group(1);
        } catch (Exception ignored) { }
        txtGreeting.setText(s + ", " + nome);
    }

    private void atualizarRelogio() {
        Date agora = new Date();
        txtHour.setText(new SimpleDateFormat("HH:mm", PT_BR).format(agora));
        String d = new SimpleDateFormat("EEEE, dd 'de' MMMM 'de' yyyy", PT_BR).format(agora);
        txtDateFull.setText(maiuscula(d));
    }

    private void atualizarIdentidade() {
        String nome = "MiMo Hub";
        try {
            Space s = SpaceStore.get(this).ativo();
            if (s != null && !txt(s.nome).isEmpty()) nome = txt(s.nome);
        } catch (Exception ignored) { }
        boolean chave = store.hasApiKey();
        txtStatusPill.setText("MiMo • " + nome);
        viewStatusDot.setAlpha(chave ? 1f : 0.5f);
        viewProfileBadge.setVisibility(chave ? View.GONE : View.VISIBLE);
    }

    // ==================== AGORA ====================

    private boolean temLocalizacao() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void tocarAgora() {
        if (!temLocalizacao()) {
            permissaoLocalizacao.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION});
        } else atualizarClima(true);
    }

    private void atualizarClima(boolean forcar) {
        if (!temLocalizacao()) {
            climaGeracao++;
            climaCarregando = false;
            txtPlace.setText(txt(store.getPlace()).isEmpty()
                    ? "Toque para autorizar a localização" : txt(store.getPlace()));
            txtWeather.setText(txt(store.getWeather()).isEmpty() ? "--" : txt(store.getWeather()));
            txtWeatherDesc.setText("Localização desativada — toque para autorizar.");
            return;
        }

        txtPlace.setText(txt(store.getPlace()).isEmpty() ? "Localização atual" : txt(store.getPlace()));
        String t = txt(store.getWeather());
        if (!t.isEmpty()) {
            txtWeather.setText(t);
            txtWeatherDesc.setText(txt(store.getWeatherDesc()).isEmpty() ? "Clima agora" : txt(store.getWeatherDesc()));
        } else {
            txtWeather.setText("--");
            txtWeatherDesc.setText("Buscando o clima…");
        }

        SharedPreferences p = getSharedPreferences(PAINEL_PREFS, MODE_PRIVATE);
        long quando = p.getLong(CLIMA_ATUALIZADO_EM, 0L);
        long agora = System.currentTimeMillis();
        boolean recente = quando > 0 && agora >= quando && agora - quando < VALIDADE_CLIMA_MS;
        if (!forcar && !t.isEmpty() && recente) return;
        if (climaCarregando) return;

        climaCarregando = true;
        final int geracao = ++climaGeracao;
        if (forcar) txtWeatherDesc.setText("Atualizando o clima…");

        try {
            LocationHelper.buscarLocalizacao(this, new LocationHelper.LocationListener() {
                @Override public void onLocation(double lat, double lon, String cidade) {
                    runOnUiThread(() -> {
                        if (!climaValido(geracao)) return;
                        store.setLastCoords(lat, lon);
                        if (!txt(cidade).isEmpty()) { store.setPlace(cidade); txtPlace.setText(txt(cidade)); }
                        buscarClima(geracao, lat, lon);
                    });
                }
                @Override public void onError(String erro) {
                    runOnUiThread(() -> {
                        if (!climaValido(geracao)) return;
                        climaCarregando = false;
                        txtWeatherDesc.setText(ou(erro, "Não consegui obter a localização agora."));
                    });
                }
            });
        } catch (Exception e) {
            climaCarregando = false;
            txtWeatherDesc.setText("Não consegui acessar a localização.");
        }
    }

    private void buscarClima(int geracao, double lat, double lon) {
        if (!climaValido(geracao)) return;
        txtWeatherDesc.setText("Atualizando o clima…");
        try {
            WeatherHelper.buscarClima(lat, lon, new WeatherHelper.WeatherListener() {
                @Override public void onWeather(String temp, String desc) {
                    runOnUiThread(() -> {
                        if (!climaValido(geracao)) return;
                        climaCarregando = false;
                        String v = txt(temp).isEmpty() ? "--" : txt(temp);
                        String d = txt(desc).isEmpty() ? "Clima agora" : txt(desc);
                        store.setWeather(v, d);
                        getSharedPreferences(PAINEL_PREFS, MODE_PRIVATE).edit()
                                .putLong(CLIMA_ATUALIZADO_EM, System.currentTimeMillis()).commit();
                        txtWeather.setText(v);
                        txtWeatherDesc.setText(d);
                    });
                }
                @Override public void onError(String erro) {
                    runOnUiThread(() -> {
                        if (!climaValido(geracao)) return;
                        climaCarregando = false;
                        if (txt(store.getWeather()).isEmpty()) txtWeather.setText("--");
                        txtWeatherDesc.setText(ou(erro, "Não consegui atualizar o clima agora."));
                    });
                }
            });
        } catch (Exception e) {
            climaCarregando = false;
            txtWeatherDesc.setText("Não consegui atualizar o clima agora.");
        }
    }

    private boolean climaValido(int geracao) {
        if (geracao != climaGeracao || isFinishing() || isDestroyed()) return false;
        if (!temLocalizacao()) { climaCarregando = false; return false; }
        return true;
    }

    // ==================== RADAR MIMO ====================

    private boolean radarAtivo() {
        try { return NotificationHelper.temPermissao(this); }
        catch (Exception e) { return false; }
    }

    private void atualizarRadar() {
        boolean ativo = radarAtivo();
        txtRadarBadge.setText(ativo ? "Ligado" : "Desligado");
        txtBtnRadar.setText(ativo ? "Ver resumo" : "Ativar Radar");
        btnRadarControl.setVisibility(View.VISIBLE);
        if (!ativo) {
            txtPulsoResumo.setText("Toque para ativar e eu passo a vigiar suas notificações por aqui.");
            return;
        }
        int total = 0, sistema = 0;
        try {
            total = NotificationHelper.contar(this);
            sistema = NotificationHelper.contarSistema(this);
        } catch (Exception ignored) { }
        if (total <= 0) txtPulsoResumo.setText("Radar ligado. Nenhuma notificação capturada ainda.");
        else if (sistema > 0) txtPulsoResumo.setText(total + " notificações • " + sistema + " do sistema");
        else txtPulsoResumo.setText(total + (total == 1 ? " notificação capturada" : " notificações capturadas"));
    }

    private void resumoRapidoRadar() {
        if (!radarAtivo()) { pedirAtivacaoRadar(); return; }
        int total = 0;
        try { total = NotificationHelper.contar(this); } catch (Exception ignored) { }
        String msg = total <= 0
                ? "O Radar está ligado, mas nenhuma notificação foi capturada ainda."
                : "O Radar capturou " + total + (total == 1 ? " notificação até agora." : " notificações até agora.");

        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_radar)
                .titulo("Radar MiMo")
                .mensagem(msg + "\n\nTudo fica guardado apenas no seu aparelho.")
                .positivo("Ver notificações", () -> abrirTela(RadarActivity.class))
                .negativo("Fechar", null)
                .exibir();
    }

    private void controleRadar() {
        if (!radarAtivo()) { pedirAtivacaoRadar(); return; }
        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_radar)
                .titulo("Controle do Radar MiMo")
                .mensagem("O Radar está ligado e acompanhando suas notificações.")
                .lista(new String[]{
                        "Ver notificações capturadas",
                        "Configurar acesso às notificações",
                        "Como o Radar funciona"
                }, posicao -> {
                    if (posicao == 0) {
                        abrirTela(RadarActivity.class);
                    } else if (posicao == 1) {
                        if (!iniciar(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                            aviso("Não consegui abrir as configurações de notificações.");
                    } else {
                        DialogHelper.mostrar(this)
                                .icone(R.drawable.ic_radar)
                                .titulo("Como o Radar funciona")
                                .mensagem("O Radar lê as notificações que chegam no celular e guarda um resumo.\n\n"
                                        + "Códigos de verificação e senhas aparecem escondidos. "
                                        + "Tudo fica guardado apenas no seu aparelho.")
                                .positivo("Entendi", null)
                                .exibir();
                    }
                })
                .negativo("Fechar", null)
                .exibir();
    }

    private void verNotificacoes() {
        if (!radarAtivo()) { pedirAtivacaoRadar(); return; }
        abrirTela(RadarActivity.class);
    }

    private void pedirAtivacaoRadar() {
        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_radar)
                .titulo("Ativar o Radar MiMo")
                .mensagem("O Radar MiMo lê as notificações que chegam no seu celular e guarda um resumo delas.\n\n"
                        + "Códigos de verificação e senhas aparecem escondidos. "
                        + "Tudo fica guardado apenas no seu aparelho.")
                .positivo("Abrir configurações", () -> {
                    if (!iniciar(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                        aviso("Não consegui abrir as configurações de notificações.");
                })
                .negativo("Agora não", null)
                .exibir();
    }

    // ==================== AGENDA ====================

    private void atualizarAgenda() {
        if (!AgendaHelper.temPermissao(this)) {
            txtAgendaResumo.setText("Toque em Ver detalhes e autorize a leitura do calendário.");
            txtEventoTitulo.setText("Compromissos do calendário");
            ocultarProgresso();
            return;
        }
        try {
            AgendaHelper.ProximoResultado r = AgendaHelper.buscarProximoCompromisso(this);
            if (r.semPermissao) {
                txtAgendaResumo.setText("Toque em Ver detalhes e autorize a leitura do calendário.");
                txtEventoTitulo.setText("Compromissos do calendário");
                ocultarProgresso();
                return;
            }
            if (!txt(r.erro).isEmpty()) {
                txtAgendaResumo.setText("Não consegui ler seu calendário agora.");
                txtEventoTitulo.setText("Toque em Ver detalhes para tentar de novo");
                ocultarProgresso();
                return;
            }
            if (r.evento == null) {
                txtAgendaResumo.setText("Nada pela frente nos próximos dias.");
                txtEventoTitulo.setText("Sua agenda está livre");
                ocultarProgresso();
            } else {
                txtAgendaResumo.setText("Próximo compromisso • " + quando(r.evento));
                txtEventoTitulo.setText(r.evento.titulo);
                mostrarProgresso(r.evento);
            }
        } catch (Exception e) {
            txtAge
