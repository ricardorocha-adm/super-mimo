package com.supermimo.app;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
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
import java.util.TimeZone;

/**
 * Tela inicial do Super MiMo.
 *
 * Esta versao usa os IDs reais do activity_main.xml do projeto:
 * txtHour, txtDateFull, txtWeather, txtPlace, cardPulso,
 * cardAgenda, chipOrganize, chipApps, chipFiles e chipAuto.
 */
public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_PROMPT = "prompt";

    private static final Locale PT_BR = new Locale("pt", "BR");
    private static final long DIA_MS = 24L * 60L * 60L * 1000L;
    private static final long VALIDADE_CLIMA_MS = 30L * 60L * 1000L;

    private static final String PAINEL_PREFS = "super_mimo_painel";
    private static final String CLIMA_ATUALIZADO_EM = "clima_atualizado_em";

    private MemoryStore store;

    private TextView txtStatusPill;
    private TextView txtGreeting;
    private TextView txtHour;
    private TextView txtDateFull;
    private TextView txtWeather;
    private TextView txtWeatherDesc;
    private TextView txtPlace;
    private TextView txtRadarBadge;
    private TextView txtPulsoResumo;
    private TextView txtBtnRadar;
    private TextView txtAgendaResumo;
    private TextView txtEventoTitulo;

    private View viewStatusDot;
    private View viewProfileBadge;
    private View btnRadarControl;
    private View agendaProgressTrack;
    private View agendaProgressFill;

    private boolean climaCarregando = false;
    private int climaGeracao = 0;

    private Compromisso compromissoAtual;
    private Compromisso proximoCompromisso;
    private boolean agendaLida = false;

    private ActivityResultLauncher<String[]> seletorArquivos;
    private ActivityResultLauncher<String[]> permissaoLocalizacao;
    private ActivityResultLauncher<String> permissaoAgenda;

    private final Handler relogioHandler = new Handler(Looper.getMainLooper());

    private final Runnable atualizarRelogioTask = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            atualizarRelogio();
            relogioHandler.postDelayed(this, 30000L);
        }
    };

    private static final class Compromisso {
        final String titulo;
        final String local;
        final long inicio;
        final long fim;
        final boolean diaTodo;

        Compromisso(String titulo, String local, long inicio, long fim, boolean diaTodo) {
            this.titulo = titulo;
            this.local = local;
            this.inicio = inicio;
            this.fim = fim;
            this.diaTodo = diaTodo;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new MemoryStore(this);
        BackupExportHelper.aoAbrir(this);

        associarCampos();
        registrarRetornos();
        configurarCliques();
        configurarMenuInferior();
    }

    @Override
    protected void onStart() {
        super.onStart();
        relogioHandler.removeCallbacks(atualizarRelogioTask);
        relogioHandler.post(atualizarRelogioTask);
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
        relogioHandler.removeCallbacks(atualizarRelogioTask);
        super.onStop();
    }

    // ==================== CAMPOS DO LAYOUT ====================

    private void associarCampos() {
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
    }

    private void registrarRetornos() {
        seletorArquivos = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                this::abrirArquivoSelecionado
        );

        permissaoLocalizacao = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                resultado -> {
                    boolean concedida =
                            Boolean.TRUE.equals(resultado.get(Manifest.permission.ACCESS_FINE_LOCATION))
                            || Boolean.TRUE.equals(resultado.get(Manifest.permission.ACCESS_COARSE_LOCATION));

                    if (concedida) {
                        atualizarClima(true);
                    } else {
                        atualizarClima(false);
                        mostrarToast("Sem a permissão de localização, não consigo atualizar o clima.");
                    }
                }
        );

        permissaoAgenda = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                concedida -> {
                    if (concedida) {
                        atualizarAgenda();
                    } else {
                        mostrarToast("Sem a permissão da agenda, não consigo mostrar seus compromissos.");
                    }
                }
        );
    }

    private void configurarCliques() {
        View titulo = findViewById(R.id.txtTitle);
        titulo.setContentDescription("Abrir espaços do Super MiMo");
        titulo.setOnClickListener(v -> abrirTela(SpacesActivity.class));

        txtStatusPill.setContentDescription("Espaço ativo. Toque para trocar de espaço.");
        txtStatusPill.setOnClickListener(v -> abrirTela(SpacesActivity.class));

        findViewById(R.id.btnSettings).setOnClickListener(v -> abrirTela(SettingsActivity.class));
        findViewById(R.id.btnSearch).setOnClickListener(v -> abrirTela(SearchActivity.class));

        findViewById(R.id.cardAgora).setOnClickListener(v -> aoTocarAgora());
        txtPlace.setOnClickListener(v -> aoTocarAgora());

        findViewById(R.id.cardPulso).setOnClickListener(v -> abrirRadar());
        findViewById(R.id.btnVerResumo).setOnClickListener(v -> abrirRadar());
        btnRadarControl.setOnClickListener(v -> abrirRadar());

        findViewById(R.id.cardAgenda).setOnClickListener(v -> abrirAppAgenda());
        findViewById(R.id.btnVerDetalhes).setOnClickListener(v -> mostrarDetalhesAgenda());

        findViewById(R.id.chipOrganize).setOnClickListener(v ->
                abrirChat("Me ajude a organizar meu dia. Considere meus compromissos e me sugira os próximos passos.")
        );

        findViewById(R.id.chipApps).setOnClickListener(v -> mostrarAplicativos());

        findViewById(R.id.chipFiles).setOnClickListener(v ->
                seletorArquivos.launch(new String[]{"*/*"})
        );

        findViewById(R.id.chipAuto).setOnClickListener(v -> mostrarMenuAutomatico());
    }

    // ==================== SAUDACAO, RELOGIO E IDENTIDADE ====================

    private void atualizarSaudacao() {
        int hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);

        String saudacao;
        if (hora < 12) {
            saudacao = "Bom dia";
        } else if (hora < 18) {
            saudacao = "Boa tarde";
        } else {
            saudacao = "Boa noite";
        }

        String nome = "Ricardo";

        try {
            String perfil = texto(store.getProfile());
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                    .compile("(?i)\\bme\\s+chamo\\s+([\\p{L}][\\p{L}'-]*)")
                    .matcher(perfil);

            if (matcher.find()) {
                nome = matcher.group(1);
            }
        } catch (Exception ignored) {
        }

        txtGreeting.setText(saudacao + ", " + nome);
    }

    private void atualizarRelogio() {
        Date agora = new Date();

        txtHour.setText(new SimpleDateFormat("HH:mm", PT_BR).format(agora));

        String data = new SimpleDateFormat(
                "EEEE, dd 'de' MMMM 'de' yyyy", PT_BR
        ).format(agora);

        txtDateFull.setText(primeiraMaiuscula(data));
    }

    private void atualizarIdentidade() {
        String nomeEspaco = "MiMo Hub";

        try {
            Space ativo = SpaceStore.get(this).ativo();
            if (ativo != null && !texto(ativo.nome).isEmpty()) {
                nomeEspaco = texto(ativo.nome);
            }
        } catch (Exception ignored) {
        }

        boolean chaveConfigurada = store.hasApiKey();

        txtStatusPill.setText("MiMo • " + nomeEspaco);
        viewStatusDot.setAlpha(chaveConfigurada ? 1.0f : 0.5f);
        viewStatusDot.setContentDescription(
                chaveConfigurada ? "Chave MiMo configurada" : "Chave MiMo não configurada"
        );

        viewProfileBadge.setVisibility(chaveConfigurada ? View.GONE : View.VISIBLE);
        viewProfileBadge.setContentDescription(
                chaveConfigurada ? null : "Configure sua chave MiMo"
        );
    }

    // ==================== AGORA: LOCALIZACAO E CLIMA ====================

    private boolean temLocalizacao() {
        return ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;
    }

    private void aoTocarAgora() {
        if (!temLocalizacao()) {
            permissaoLocalizacao.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        } else {
            atualizarClima(true);
        }
    }

    private void atualizarClima(boolean forcar) {
        if (!temLocalizacao()) {
            climaGeracao++;
            climaCarregando = false;

            String lugar = texto(store.getPlace());
            String temperatura = texto(store.getWeather());

            txtPlace.setText(lugar.isEmpty()
                    ? "Toque para autorizar a localização"
                    : lugar);

            txtWeather.setText(temperatura.isEmpty() ? "--" : temperatura);
            txtWeatherDesc.setText("Localização desativada — toque para autorizar.");
            return;
        }

        String lugar = texto(store.getPlace());
        txtPlace.setText(lugar.isEmpty() ? "Localização atual" : lugar);

        String temperatura = texto(store.getWeather());
        String descricao = texto(store.getWeatherDesc());

        if (!temperatura.isEmpty()) {
            txtWeather.setText(temperatura);
            txtWeatherDesc.setText(descricao.isEmpty() ? "Clima agora" : descricao);
        } else {
            txtWeather.setText("--");
            txtWeatherDesc.setText("Buscando o clima…");
        }

        SharedPreferences painel = getSharedPreferences(PAINEL_PREFS, MODE_PRIVATE);
        long atualizadoEm = painel.getLong(CLIMA_ATUALIZADO_EM, 0L);
        long agora = System.currentTimeMillis();

        boolean recente = atualizadoEm > 0L
                && agora >= atualizadoEm
                && agora - atualizadoEm < VALIDADE_CLIMA_MS;

        if (!forcar && !temperatura.isEmpty() && recente) {
            return;
        }

        if (climaCarregando) {
            return;
        }

        climaCarregando = true;
        int geracao = ++climaGeracao;

        if (forcar) {
            txtWeatherDesc.setText("Atualizando o clima…");
        }

        try {
            LocationHelper.buscarLocalizacao(this, new LocationHelper.LocationListener() {
                @Override
                public void onLocation(double latitude, double longitude, String cidade) {
                    runOnUiThread(() -> {
                        if (!respostaClimaValida(geracao)) {
                            return;
                        }

                        store.setLastCoords(latitude, longitude);

                        String nomeCidade = texto(cidade);
                        if (!nomeCidade.isEmpty()) {
                            store.setPlace(nomeCidade);
                            txtPlace.setText(nomeCidade);
                        }

                        buscarPrevisao(geracao, latitude, longitude);
                    });
                }

                @Override
                public void onError(String erro) {
                    runOnUiThread(() -> {
                        if (!respostaClimaValida(geracao)) {
                            return;
                        }
                        climaCarregando = false;
                        txtWeatherDesc.setText(textoOu(
                                erro, "Não consegui obter a localização agora."
                        ));
                    });
                }
            });
        } catch (Exception e) {
            climaCarregando = false;
            txtWeatherDesc.setText("Não consegui acessar a localização.");
        }
    }

    private void buscarPrevisao(int geracao, double latitude, double longitude) {
        if (!respostaClimaValida(geracao)) {
            return;
        }

        txtWeatherDesc.setText("Atualizando o clima…");

        try {
            WeatherHelper.buscarClima(
                    latitude, longitude,
                    new WeatherHelper.WeatherListener() {
                        @Override
                        public void onWeather(String novaTemperatura, String novaDescricao) {
                            runOnUiThread(() -> {
                                if (!respostaClimaValida(geracao)) {
                                    return;
                                }

                                climaCarregando = false;

                                String valor = texto(novaTemperatura);
                                String descricao = texto(novaDescricao);

                                if (valor.isEmpty()) {
                                    valor = "--";
                                }
                                if (descricao.isEmpty()) {
                                    descricao = "Clima agora";
                                }

                                store.setWeather(valor, descricao);

                                getSharedPreferences(PAINEL_PREFS, MODE_PRIVATE)
                                        .edit()
                                        .putLong(CLIMA_ATUALIZADO_EM, System.currentTimeMillis())
                                        .commit();

                                txtWeather.setText(valor);
                                txtWeatherDesc.setText(descricao);
                            });
                        }

                        @Override
                        public void onError(String erro) {
                            runOnUiThread(() -> {
                                if (!respostaClimaValida(geracao)) {
                                    return;
                                }

                                climaCarregando = false;

                                if (texto(store.getWeather()).isEmpty()) {
                                    txtWeather.setText("--");
                                }

                                txtWeatherDesc.setText(textoOu(
                                        erro, "Não consegui atualizar o clima agora."
                                ));
                            });
                        }
                    }
            );
        } catch (Exception e) {
            climaCarregando = false;
            txtWeatherDesc.setText("Não consegui atualizar o clima agora.");
        }
    }

    private boolean respostaClimaValida(int geracao) {
        if (geracao != climaGeracao || isFinishing() || isDestroyed()) {
            return false;
        }

        if (!temLocalizacao()) {
            climaCarregando = false;
            return false;
        }

        return true;
    }

    // ==================== RADAR MIMO ====================

    private boolean radarAtivo() {
        try {
            return NotificationHelper.temPermissao(this);
        } catch (Exception e) {
            return false;
        }
    }

    private void atualizarRadar() {
        boolean ativo = radarAtivo();

        txtRadarBadge.setText(ativo ? "Ligado" : "Desligado");
        txtBtnRadar.setText(ativo ? "Ver resumo" : "Ativar Radar");
        btnRadarControl.setVisibility(ativo ? View.VISIBLE : View.GONE);
        btnRadarControl.setContentDescription(
                ativo ? "Abrir histórico do Radar MiMo" : "Ativar Radar MiMo"
        );

        if (!ativo) {
            txtPulsoResumo.setText(
                    "Toque para ativar e eu passo a vigiar suas notificações por aqui."
            );
            return;
        }

        int total = 0;
        int sistema = 0;

        try {
            total = NotificationHelper.contar(this);
            sistema = NotificationHelper.contarSistema(this);
        } catch (Exception ignored) {
        }

        if (total <= 0) {
            txtPulsoResumo.setText("Radar ligado. Nenhuma notificação capturada ainda.");
        } else if (sistema > 0) {
            txtPulsoResumo.setText(
                    total + (total == 1 ? " notificação" : " notificações")
                            + " • " + sistema + " do sistema"
            );
        } else {
            txtPulsoResumo.setText(
                    total + (total == 1 ? " notificação capturada" : " notificações capturadas")
            );
        }
    }

    private void abrirRadar() {
        if (radarAtivo()) {
            abrirTela(HistoryActivity.class);
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Ativar o Radar MiMo")
                .setMessage(
                        "O Radar MiMo lê as notificações que chegam no seu celular "
                                + "e guarda um resumo delas para consultar depois.\n\n"
                                + "Códigos de verificação e senhas aparecem escondidos. "
                                + "Tudo fica guardado apenas no seu aparelho."
                )
                .setPositiveButton("Abrir configurações", (dialog, which) -> {
                    boolean abriu = tentarIniciar(
                            new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    );
                    if (!abriu) {
                        mostrarToast("Não consegui abrir as configurações de notificações.");
                    }
                })
                .setNegativeButton("Agora não", null)
                .show();
    }

    // ==================== AGENDA ====================

    private boolean temPermissaoAgenda() {
        return ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED;
    }

    private void atualizarAgenda() {
        if (!temPermissaoAgenda()) {
            compromissoAtual = null;
            proximoCompromisso = null;
            agendaLida = false;

            txtAgendaResumo.setText("Toque para autorizar a leitura do calendário.");
            txtEventoTitulo.setText("Compromissos do calendário");
            ocultarProgressoAgenda();
            return;
        }

        try {
            long agora = System.currentTimeMillis();
            long diaTodoAgora = inicioDiaTodoUtcDeHoje();

            List<Compromisso> compromissos = consultarCompromissos(agora);

            Compromisso emAndamento = null;
            Compromisso futuro = null;

            for (Compromisso compromisso : compromissos) {
                if (compromissoEmAndamento(compromisso, agora, diaTodoAgora)) {
                    if (emAndamento == null || compromisso.inicio < emAndamento.inicio) {
                        emAndamento = compromisso;
                    }
                } else if (compromissoFuturo(compromisso, agora, diaTodoAgora)) {
                    if (futuro == null || compromisso.inicio < futuro.inicio) {
                        futuro = compromisso;
                    }
                }
            }

            compromissoAtual = emAndamento;
            proximoCompromisso = futuro;
            agendaLida = true;

            mostrarResumoDaAgenda(emAndamento, futuro, agora);

        } catch (SecurityException e) {
            compromissoAtual = null;
            proximoCompromisso = null;
            agendaLida = false;

            txtAgendaResumo.setText("Toque para autorizar a leitura do calendário.");
            txtEventoTitulo.setText("Compromissos do calendário");
            ocultarProgressoAgenda();

        } catch (Exception e) {
            compromissoAtual = null;
            proximoCompromisso = null;
            agendaLida = false;

            txtAgendaResumo.setText("Não consegui ler seu calendário agora.");
            txtEventoTitulo.setText("Toque para tentar novamente");
            ocultarProgressoAgenda();
        }
    }

    private List<Compromisso> consultarCompromissos(long agora) {
        List<Compromisso> compromissos = new ArrayList<>();

        String[] colunas = {
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_LOCATION
        };

        long inicioConsulta = agora - (7L * DIA_MS);
        long fimConsulta = agora + (30L * DIA_MS);

        Cursor cursor = CalendarContract.Instances.query(
                getContentResolver(), colunas, inicioConsulta, fimConsulta
        );

        if (cursor == null) {
            throw new IllegalStateException("O provedor do calendário não respondeu.");
        }

        try {
            while (cursor.moveToNext()) {
                String titulo = texto(cursor.getString(0));
                long inicio = cursor.getLong(1);
                long fim = cursor.getLong(2);
                boolean diaTodo = cursor.getInt(3) == 1;
                String local = texto(cursor.getString(4));

                if (fim <= inicio) {
                    continue;
                }

                if (titulo.isEmpty()) {
                    titulo = "Compromisso sem título";
                }

                compromissos.add(new Compromisso(titulo, local, inicio, fim, diaTodo));
            }
        } finally {
            cursor.close();
        }

        return compromissos;
    }

    private void mostrarResumoDaAgenda(
            Compromisso emAndamento, Compromisso futuro, long agora
    ) {
        Compromisso destaque = emAndamento != null ? emAndamento : futuro;

        if (destaque == null) {
            txtAgendaResumo.setText("Nada pela frente nos próximos 30 dias.");
            txtEventoTitulo.setText("Sua agenda está livre");
            ocultarProgressoAgenda();
            return;
        }

        String quando = descreverQuando(destaque, agora);

        if (emAndamento != null) {
            txtAgendaResumo.setText("Acontecendo agora • " + quando);
        } else {
            txtAgendaResumo.setText("Próximo compromisso • " + quando);
        }

        txtEventoTitulo.setText(destaque.titulo);
        store.setNextEvent(destaque.titulo, quando, destaque.local, "");

        if (emAndamento != null) {
            mostrarProgressoAgenda(emAndamento, agora);
        } else {
            ocultarProgressoAgenda();
        }
    }

    private boolean compromissoEmAndamento(
            Compromisso compromisso, long agora, long diaTodoAgora
    ) {
        if (compromisso.diaTodo) {
            return compromisso.inicio <= diaTodoAgora
                    && compromisso.fim > diaTodoAgora;
        }
        return compromisso.inicio <= agora && compromisso.fim > agora;
    }

    private boolean compromissoFuturo(
            Compromisso compromisso, long agora, long diaTodoAgora
    ) {
        if (compromisso.diaTodo) {
            return compromisso.inicio > diaTodoAgora;
        }
        return compromisso.inicio > agora;
    }

    private String descreverQuando(Compromisso compromisso, long agora) {
        if (compromisso.diaTodo) {
            long hoje = inicioDiaTodoUtcDeHoje();

            if (compromisso.inicio <= hoje && compromisso.fim > hoje) {
                return "hoje • dia todo";
            }

            if (compromisso.inicio == hoje + DIA_MS) {
                return "amanhã • dia todo";
            }

            return formatarDiaTodoUtc(compromisso.inicio) + " • dia todo";
        }

        if (compromisso.inicio <= agora && compromisso.fim > agora) {
            String fim = mesmoDia(compromisso.fim, agora)
                    ? hora(compromisso.fim)
                    : dataHora(compromisso.fim);
            return "até " + fim;
        }

        if (mesmoDia(compromisso.inicio, agora)) {
            return "hoje às " + hora(compromisso.inicio);
        }

        if (ehAmanha(compromisso.inicio, agora)) {
            return "amanhã às " + hora(compromisso.inicio);
        }

        return dataHora(compromisso.inicio);
    }

    private void mostrarProgressoAgenda(Compromisso compromisso, long agora) {
        if (compromisso.diaTodo || compromisso.fim <= compromisso.inicio) {
            ocultarProgressoAgenda();
            return;
        }

        agendaProgressFill.setVisibility(View.VISIBLE);

        double proporcao = (double) (agora - compromisso.inicio)
                / (double) (compromisso.fim - compromisso.inicio);

        proporcao = Math.max(0.0, Math.min(1.0, proporcao));
        final double progressoFinal = proporcao;

        agendaProgressTrack.post(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }

            int largura = agendaProgressTrack.getWidth();
            if (largura <= 0) {
                return;
            }

            ViewGroup.LayoutParams params = agendaProgressFill.getLayoutParams();
            params.width = (int) Math.round(largura * progressoFinal);
            agendaProgressFill.setLayoutParams(params);
        });
    }

    private void ocultarProgressoAgenda() {
        if (agendaProgressFill == null) {
            return;
        }

        ViewGroup.LayoutParams params = agendaProgressFill.getLayoutParams();
        params.width = 0;
        agendaProgressFill.setLayoutParams(params);
        agendaProgressFill.setVisibility(View.GONE);
    }

    private void mostrarDetalhesAgenda() {
        if (!temPermissaoAgenda()) {
            permissaoAgenda.launch(Manifest.permission.READ_CALENDAR);
            return;
        }

        Compromisso destaque = compromissoAtual != null
                ? compromissoAtual
                : proximoCompromisso;

        if (destaque == null) {
            mostrarToast(agendaLida
                    ? "Não há compromisso selecionado para mostrar."
                    : "Não consegui ler a agenda agora.");
            return;
        }

        String quando = descreverQuando(destaque, System.currentTimeMillis());
        StringBuilder detalhes = new StringBuilder();
        detalhes.append("Quando: ").append(quando);

        if (!destaque.local.isEmpty()) {
            detalhes.append("\nLocal: ").append(destaque.local);
        }

        if (destaque.diaTodo) {
            detalhes.append("\nDia todo");
        } else {
            detalhes.append("\nInício: ").append(dataHora(destaque.inicio));
            detalhes.append("\nTérmino: ").append(dataHora(destaque.fim));
        }

        new AlertDialog.Builder(this)
                .setTitle(destaque.titulo)
                .setMessage(detalhes.toString())
                .setPositiveButton("Fechar", null)
                .setNeutralButton("Abrir agenda", (dialog, which) -> abrirAppAgenda())
                .show();
    }

    private void abrirAppAgenda() {
        if (!temPermissaoAgenda()) {
            permissaoAgenda.launch(Manifest.permission.READ_CALENDAR);
            return;
        }

        Uri calendario = CalendarContract.CONTENT_URI
                .buildUpon()
                .appendPath("time")
                .build();

        if (tentarIniciar(new Intent(Intent.ACTION_VIEW, calendario))) {
            return;
        }

        Intent agenda = new Intent(Intent.ACTION_MAIN);
        agenda.addCategory(Intent.CATEGORY_APP_CALENDAR);

        if (tentarIniciar(agenda)) {
            return;
        }

        mostrarToast("Não encontrei um aplicativo de agenda neste celular.");
    }

    // ==================== ATALHOS ====================

    private void mostrarAplicativos() {
        try {
            PackageManager packageManager = getPackageManager();

            Intent consulta = new Intent(Intent.ACTION_MAIN);
            consulta.addCategory(Intent.CATEGORY_LAUNCHER);

            List<ResolveInfo> encontrados = packageManager.queryIntentActivities(consulta, 0);
            if (encontrados == null) {
                encontrados = new ArrayList<>();
            }

            final Collator collator = Collator.getInstance(PT_BR);
            Collections.sort(encontrados, (a, b) ->
                    collator.compare(rotuloApp(a, packageManager), rotuloApp(b, packageManager))
            );

            List<String> nomes = new ArrayList<>();
            List<Intent> destinos = new ArrayList<>();

            for (ResolveInfo info : encontrados) {
                if (info.activityInfo == null) {
                    continue;
                }

                String pacote = info.activityInfo.packageName;
                if (getPackageName().equals(pacote)) {
                    continue;
                }

                Intent abrir = new Intent(Intent.ACTION_MAIN);
                abrir.addCategory(Intent.CATEGORY_LAUNCHER);
                abrir.setClassName(pacote, info.activityInfo.name);

                nomes.add(rotuloApp(info, packageManager));
                destinos.add(abrir);
            }

            if (nomes.isEmpty()) {
                mostrarToast("Não encontrei aplicativos para abrir.");
                return;
            }

            new AlertDialog.Builder(this)
                    .setTitle("Abrir aplicativo")
                    .setItems(nomes.toArray(new String[0]), (dialog, which) -> {
                        if (!tentarIniciar(destinos.get(which))) {
                            mostrarToast("Não consegui abrir este aplicativo.");
                        }
                    })
                    .setNegativeButton("Fechar", null)
                    .show();

        } catch (Exception e) {
            mostrarToast("Não consegui listar os aplicativos agora.");
        }
    }

    private String rotuloApp(ResolveInfo info, PackageManager packageManager) {
        CharSequence rotulo = info.loadLabel(packageManager);
        if (rotulo == null || rotulo.toString().trim().isEmpty()) {
            return info.activityInfo == null ? "Aplicativo" : info.activityInfo.packageName;
        }
        return rotulo.toString();
    }

    private void abrirArquivoSelecionado(Uri uri) {
        if (uri == null) {
            return;
        }

        try {
            String tipo = getContentResolver().getType(uri);
            if (tipo == null || tipo.trim().isEmpty()) {
                tipo = "*/*";
            }

            Intent abrir = new Intent(Intent.ACTION_VIEW);
            abrir.setDataAndType(uri, tipo);
            abrir.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            if (!tentarIniciar(abrir)) {
                mostrarToast("Não encontrei um aplicativo para abrir este arquivo.");
            }
        } catch (Exception e) {
            mostrarToast("Não consegui abrir o arquivo selecionado.");
        }
    }

    private void mostrarMenuAutomatico() {
        String[] opcoes = {
                "Programar backup de segurança",
                "Organizar meu dia com o MiMo",
                "Configurar Radar MiMo"
        };

        new AlertDialog.Builder(this)
                .setTitle("Automático")
                .setItems(opcoes, (dialog, which) -> {
                    if (which == 0) {
                        abrirTela(SettingsActivity.class);
                        mostrarToast("No cartão Proteção dos seus dados, toque em Programar.");
                    } else if (which == 1) {
                        abrirChat("Me ajude a organizar meu dia e criar uma rotina prática.");
                    } else if (which == 2) {
                        abrirRadar();
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    // ==================== MENU INFERIOR ====================

    /**
     * Reaproveita o NavBarHelper quando ele existe no projeto.
     * A ligacao por reflexao evita que esta tela dependa de uma nova
     * referencia de compilacao para um layout que nao foi alterado.
     */
    private void configurarMenuInferior() {
        View barra = findViewById(R.id.navBar);
        if (barra == null) {
            return;
        }

        try {
            Class<?> tipo = Class.forName("com.supermimo.app.NavBarHelper");
            Object valorAba = null;

            try {
                valorAba = tipo.getField("TAB_HOME").get(null);
            } catch (Exception ignored) {
            }

            for (java.lang.reflect.Constructor<?> construtor : tipo.getConstructors()) {
                Class<?>[] parametros = construtor.getParameterTypes();

                if (parametros.length != 3
                        || !parametros[0].isInstance(this)
                        || !parametros[1].isInstance(barra)) {
                    continue;
                }

                Object terceiro;

                if (parametros[2] == int.class) {
                    terceiro = valorAba instanceof Integer ? valorAba : 0;
                } else if (valorAba != null && parametros[2].isInstance(valorAba)) {
                    terceiro = valorAba;
                } else {
                    continue;
                }

                construtor.newInstance(this, barra, terceiro);
                return;
            }
        } catch (Exception ignored) {
        }

        ligarMenuInferiorAlternativo(barra);
    }

    private void ligarMenuInferiorAlternativo(View barra) {
        ligarPrimeiroItem(
                barra,
                new String[]{"navHome", "btnNavHome", "tabHome", "nav_inicio"},
                null
        );

        ligarPrimeiroItem(
                barra,
                new String[]{"navChat", "btnNavChat", "tabChat", "nav_conversas"},
                ChatActivity.class
        );

        ligarPrimeiroItem(
                barra,
                new String[]{"navSpaces", "btnNavSpaces", "tabSpaces", "nav_espacos"},
                SpacesActivity.class
        );

        ligarPrimeiroItem(
                barra,
                new String[]{"navRadar", "btnNavRadar", "tabRadar", "nav_radar"},
                HistoryActivity.class
        );

        ligarPrimeiroItem(
                barra,
                new String[]{"navSettings", "btnNavSettings", "tabSettings", "nav_ajustes"},
                SettingsActivity.class
        );
    }

    private void ligarPrimeiroItem(View barra, String[] nomesDosIds, Class<?> destino) {
        for (String nome : nomesDosIds) {
            int id = getResources().getIdentifier(nome, "id", getPackageName());
            if (id == 0) {
                continue;
            }

            View item = barra.findViewById(id);
            if (item == null) {
                continue;
            }

            if (destino == null) {
                item.setOnClickListener(v -> {
                    // Ja estamos no painel inicial.
                });
            } else {
                item.setOnClickListener(v -> abrirTela(destino));
            }
            return;
        }
    }

    // ==================== NAVEGACAO E UTILITARIOS ====================

    private void abrirChat(String prompt) {
        Intent intent = new Intent(this, ChatActivity.class);

        if (prompt != null && !prompt.trim().isEmpty()) {
            intent.putExtra(EXTRA_PROMPT, prompt);
        }

        if (!tentarIniciar(intent)) {
            mostrarToast("Não consegui abrir a conversa agora.");
        }
    }

    private void abrirTela(Class<?> destino) {
        if (!tentarIniciar(new Intent(this, destino))) {
            mostrarToast("Não consegui abrir esta tela agora.");
        }
    }

    private boolean tentarIniciar(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private void mostrarToast(String mensagem) {
        Toast.makeText(this, mensagem, Toast.LENGTH_LONG).show();
    }

    private String hora(long instante) {
        return new SimpleDateFormat("HH:mm", PT_BR).format(new Date(instante));
    }

    private String dataHora(long instante) {
        return new SimpleDateFormat("dd/MM 'às' HH:mm", PT_BR).format(new Date(instante));
    }

    private String formatarDiaTodoUtc(long instante) {
        SimpleDateFormat formato = new SimpleDateFormat("dd/MM", PT_BR);
        formato.setTimeZone(TimeZone.getTimeZone("UTC"));
        return formato.format(new Date(instante));
    }

    private boolean mesmoDia(long primeiro, long segundo) {
        Calendar a = Calendar.getInstance();
        Calendar b = Calendar.getInstance();
        a.setTimeInMillis(primeiro);
        b.setTimeInMillis(segundo);

        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private boolean ehAmanha(long instante, long agora) {
        Calendar amanha = Calendar.getInstance();
        amanha.setTimeInMillis(agora);
        amanha.add(Calendar.DATE, 1);
        return mesmoDia(instante, amanha.getTimeInMillis());
    }

    private long inicioDiaTodoUtcDeHoje() {
        Calendar hoje = Calendar.getInstance();
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();

        utc.set(
                hoje.get(Calendar.YEAR),
                hoje.get(Calendar.MONTH),
                hoje.get(Calendar.DAY_OF_MONTH),
                0, 0, 0
        );

        return utc.getTimeInMillis();
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.trim();
    }

    private static String textoOu(String valor, String padrao) {
        String limpo = texto(valor);
        return limpo.isEmpty() ? padrao : limpo;
    }

    private static String primeiraMaiuscula(String valor) {
        if (valor == null || valor.isEmpty()) {
            return "";
        }
        return valor.substring(0, 1).toUpperCase(PT_BR) + valor.substring(1);
    }
}
