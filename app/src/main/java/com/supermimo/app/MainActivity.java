package com.supermimo.app;

import android.Manifest;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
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
    private BackupExportHelper.Painel painelExportacao;

    private TextView txtStatusPill, txtGreeting, txtHour, txtDateFull;
    private TextView txtWeather, txtWeatherDesc, txtPlace;
    private TextView txtRadarBadge, txtPulsoResumo, txtBtnRadar;
    private TextView txtAgendaResumo, txtEventoTitulo;
    private View viewStatusDot, viewProfileBadge, btnRadarControl;
    private View agendaProgressTrack, agendaProgressFill;

    private boolean climaCarregando = false;
    private int climaGeracao = 0;
    private boolean abrirAgendaAoPermitir = false;
    private AgendaHelper.Evento eventoDestaque;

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
        painelExportacao = new BackupExportHelper.Painel(this);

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

    // ==================== RETORNOS DE PERMISSAO ====================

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

        findViewById(R.id.cardPulso).setOnClickListener(v -> tocarCardRadar());
        btnRadarControl.setOnClickListener(v -> tocarControleRadar());
        findViewById(R.id.btnVerResumo).setOnClickListener(v -> {
            if (radarAtivo()) abrirTela(HistoryActivity.class);
            else pedirAtivacaoRadar();
        });

        findViewById(R.id.cardAgenda).setOnClickListener(v -> abrirSuaAgenda());
        findViewById(R.id.btnVerDetalhes).setOnClickListener(v -> abrirSuaAgenda());

        findViewById(R.id.chipOrganize).setOnClickListener(v -> abrirSuaAgenda());
        findViewById(R.id.chipApps).setOnClickListener(v -> mostrarAplicativos());
        findViewById(R.id.chipFiles).setOnClickListener(v -> menuArquivos());
        findViewById(R.id.chipAuto).setOnClickListener(v -> menuAutomatico());
    }

    // ==================== SAUDACAO / RELOGIO / IDENTIDADE ====================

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

    // ==================== AGORA (MANTIDO) ====================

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

    // ==================== RADAR ====================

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

    private void tocarCardRadar() {
        if (!radarAtivo()) { pedirAtivacaoRadar(); return; }
        int total = 0;
        try { total = NotificationHelper.contar(this); } catch (Exception ignored) { }
        String msg = total <= 0
                ? "O Radar está ligado, mas nenhuma notificação foi capturada ainda."
                : "O Radar capturou " + total + (total == 1 ? " notificação." : " notificações.");
        caixa("Radar MiMo", msg + "\n\nTudo fica guardado apenas no seu aparelho.",
                "Ver linha do tempo", () -> abrirTela(HistoryActivity.class));
    }

    private void tocarControleRadar() {
        if (!radarAtivo()) { pedirAtivacaoRadar(); return; }
        String[] itens = {"Ver resumo na linha do tempo", "Configurar notificações do Radar"};
        caixaLista("Controle do Radar MiMo", "O Radar está ligado e acompanhando suas notificações.", itens, which -> {
            if (which == 0) abrirTela(HistoryActivity.class);
            else if (!iniciar(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                aviso("Não consegui abrir as configurações de notificações.");
        });
    }

    private void pedirAtivacaoRadar() {
        caixa("Ativar o Radar MiMo",
                "O Radar MiMo lê as notificações que chegam no seu celular e guarda um resumo delas.\n\n"
                        + "Códigos de verificação e senhas aparecem escondidos. Tudo fica guardado no aparelho.",
                "Abrir configurações", () -> {
                    if (!iniciar(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                        aviso("Não consegui abrir as configurações de notificações.");
                });
    }

    // ==================== AGENDA (CODIGO APROVADO DO PROJETO) ====================

    private void atualizarAgenda() {
        if (!AgendaHelper.temPermissao(this)) {
            eventoDestaque = null;
            txtAgendaResumo.setText("Toque para autorizar a leitura do calendário.");
            txtEventoTitulo.setText("Compromissos do calendário");
            ocultarProgresso();
            return;
        }
        try {
            AgendaHelper.ProximoResultado r = AgendaHelper.buscarProximoCompromisso(this);
            if (r.semPermissao) {
                txtAgendaResumo.setText("Toque para autorizar a leitura do calendário.");
                txtEventoTitulo.setText("Compromissos do calendário");
                ocultarProgresso();
                return;
            }
            if (!txt(r.erro).isEmpty()) {
                eventoDestaque = null;
                txtAgendaResumo.setText("Não consegui ler seu calendário agora.");
                txtEventoTitulo.setText("Toque para tentar novamente");
                ocultarProgresso();
                return;
            }
            eventoDestaque = r.evento;
            if (r.evento == null) {
                txtAgendaResumo.setText("Nada pela frente nos próximos dias.");
                txtEventoTitulo.setText("Sua agenda está livre");
                ocultarProgresso();
            } else {
                String quando = quando(r.evento);
                txtAgendaResumo.setText("Próximo compromisso • " + quando);
                txtEventoTitulo.setText(r.evento.titulo);
                mostrarProgresso(r.evento);
            }
        } catch (Exception e) {
            eventoDestaque = null;
            txtAgendaResumo.setText("Não consegui ler seu calendário agora.");
            txtEventoTitulo.setText("Toque para tentar novamente");
            ocultarProgresso();
        }
    }

    /** Abre a caixa "Sua agenda" usando o helper aprovado do projeto. */
    private void abrirSuaAgenda() {
        if (!AgendaHelper.temPermissao(this)) {
            abrirAgendaAoPermitir = true;
            permissaoAgenda.launch(Manifest.permission.READ_CALENDAR);
            return;
        }
        try {
            AgendaHelper.SemanaResultado r =
                    AgendaHelper.buscarProximosDias(this, AgendaHelper.DIAS_DA_CAIXA);

            if (r.semPermissao) {
                abrirAgendaAoPermitir = true;
                permissaoAgenda.launch(Manifest.permission.READ_CALENDAR);
                return;
            }

            AgendaDialogHelper.mostrar(this, r.eventos,
                    (evento, descricaoCompleta) -> abrirChat(
                            "Prepare meu compromisso: " + evento.titulo + " — " + descricaoCompleta
                                    + ". Me ajude a me organizar para ele, Ricardo."),
                    () -> abrirChat("Faça um resumo da minha semana com base nos compromissos da minha agenda, "
                            + "destacando o que é mais importante e como devo me preparar, Ricardo."));
        } catch (Exception e) {
            aviso("Não consegui abrir sua agenda agora.");
        }
    }

    private String quando(AgendaHelper.Evento e) {
        if (e.diaTodo) return "dia todo";
        long agora = System.currentTimeMillis();
        String hora = new SimpleDateFormat("HH:mm", PT_BR).format(new Date(e.inicioMillis));
        Calendar hoje = Calendar.getInstance();
        Calendar dia = Calendar.getInstance();
        dia.setTimeInMillis(e.inicioMillis);
        boolean mesmoDia = hoje.get(Calendar.YEAR) == dia.get(Calendar.YEAR)
                && hoje.get(Calendar.DAY_OF_YEAR) == dia.get(Calendar.DAY_OF_YEAR);
        if (e.inicioMillis <= agora && e.fimMillis > agora) return "acontecendo agora";
        if (mesmoDia) return "hoje às " + hora;
        return new SimpleDateFormat("dd/MM 'às' HH:mm", PT_BR).format(new Date(e.inicioMillis));
    }

    private void mostrarProgresso(AgendaHelper.Evento e) {
        long agora = System.currentTimeMillis();
        if (e.diaTodo || e.fimMillis <= e.inicioMillis
                || agora < e.inicioMillis || agora > e.fimMillis) {
            ocultarProgresso();
            return;
        }
        agendaProgressFill.setVisibility(View.VISIBLE);
        final double f = Math.max(0d, Math.min(1d,
                (double) (agora - e.inicioMillis) / (double) (e.fimMillis - e.inicioMillis)));
        agendaProgressTrack.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            int w = agendaProgressTrack.getWidth();
            if (w <= 0) return;
            ViewGroup.LayoutParams lp = agendaProgressFill.getLayoutParams();
            lp.width = (int) Math.round(w * f);
            agendaProgressFill.setLayoutParams(lp);
        });
    }

    private void ocultarProgresso() {
        if (agendaProgressFill == null) return;
        ViewGroup.LayoutParams lp = agendaProgressFill.getLayoutParams();
        lp.width = 0;
        agendaProgressFill.setLayoutParams(lp);
        agendaProgressFill.setVisibility(View.GONE);
    }

    // ==================== ATALHOS ====================

    private void mostrarAplicativos() {
        try {
            PackageManager pm = getPackageManager();
            Intent consulta = new Intent(Intent.ACTION_MAIN);
            consulta.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> lista = pm.queryIntentActivities(consulta, 0);
            if (lista == null) lista = new ArrayList<>();
            final Collator c = Collator.getInstance(PT_BR);
            Collections.sort(lista, (a, b) -> c.compare(rotulo(a, pm), rotulo(b, pm)));

            View raiz = getLayoutInflater().inflate(R.layout.dialog_apps, null);
            LinearLayout corpo = raiz.findViewById(R.id.appsDialogLista);
            ScrollView scroll = raiz.findViewById(R.id.appsDialogScroll);
            TextView fechar = raiz.findViewById(R.id.btnAppsFechar);

            Dialog d = novoDialogo(raiz);
            int n = 0;
            for (ResolveInfo info : lista) {
                if (info.activityInfo == null) continue;
                String pacote = info.activityInfo.packageName;
                String atividade = info.activityInfo.name;
                if (getPackageName().equals(pacote)) continue;

                View linha = getLayoutInflater().inflate(R.layout.dialog_app_item, null);
                ImageView ic = linha.findViewById(R.id.imgAppIcon);
                TextView nm = linha.findViewById(R.id.txtAppNome);
                try { ic.setImageDrawable(pm.getApplicationIcon(pacote)); }
                catch (Exception e) { ic.setImageResource(R.drawable.ic_apps); }
                nm.setText(rotulo(info, pm));
                linha.setOnClickListener(v -> {
                    d.dismiss();
                    Intent i = new Intent(Intent.ACTION_MAIN);
                    i.addCategory(Intent.CATEGORY_LAUNCHER);
                    i.setClassName(pacote, atividade);
                    if (!iniciar(i)) aviso("Não consegui abrir este aplicativo.");
                });
                corpo.addView(linha);
                n++;
            }
            if (n == 0) textoSimples(corpo, "Não encontrei aplicativos para abrir.");
            fechar.setOnClickListener(v -> d.dismiss());
            d.show();
            ajustarScroll(scroll, 420);
        } catch (Exception e) {
            aviso("Não consegui listar os aplicativos agora.");
        }
    }

    private String rotulo(ResolveInfo i, PackageManager pm) {
        CharSequence r = i.loadLabel(pm);
        return (r == null || r.toString().trim().isEmpty())
                ? (i.activityInfo == null ? "Aplicativo" : i.activityInfo.packageName)
                : r.toString();
    }

    private void menuArquivos() {
        caixaLista("Arquivos", "O que você quer fazer?",
                new String[]{"Abrir um arquivo do celular", "Exportar ou programar backup", "Ver conversas guardadas"},
                which -> {
                    if (which == 0) seletorArquivos.launch(new String[]{"*/*"});
                    else if (which == 1) painelExportacao.abrirMenuExportacao();
                    else abrirTela(HistoryActivity.class);
                });
    }

    private void menuAutomatico() {
        caixaLista("Automático", "O que o MiMo pode fazer sozinho por você?",
                new String[]{"Programar backup automático", "Configurar o Radar MiMo", "Organizar meu dia com o MiMo"},
                which -> {
                    if (which == 0) painelExportacao.abrirMenuProgramacao();
                    else if (which == 1) tocarControleRadar();
                    else abrirChat("Me ajude a organizar meu dia e criar uma rotina prática, Ricardo.");
                });
    }

    private void abrirArquivo(Uri uri) {
        if (uri == null) return;
        try {
            String tipo = getContentResolver().getType(uri);
            if (tipo == null || tipo.trim().isEmpty()) tipo = "*/*";
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, tipo);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (!iniciar(i)) aviso("Não encontrei um aplicativo para abrir este arquivo.");
        } catch (Exception e) {
            aviso("Não consegui abrir o arquivo selecionado.");
        }
    }

    // ==================== CAIXAS NO VISUAL DO APP ====================

    private interface Acao { void executar(); }
    private interface Escolha { void escolher(int qual); }

    private void caixa(String titulo, String mensagem, String rotuloPositivo, Acao positivo) {
        LinearLayout raiz = baseCaixa(titulo, mensagem);
        LinearLayout rodape = new LinearLayout(this);
        rodape.setOrientation(LinearLayout.HORIZONTAL);
        rodape.setGravity(android.view.Gravity.END);
        TextView fechar = botao("Fechar", false);
        TextView ok = botao(rotuloPositivo, true);
        rodape.addView(fechar);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(46));
        lp.leftMargin = dp(10);
        rodape.addView(ok, lp);
        raiz.addView(rodape);

        Dialog d = novoDialogo(raiz);
        fechar.setOnClickListener(v -> d.dismiss());
        ok.setOnClickListener(v -> { d.dismiss(); if (positivo != null) positivo.executar(); });
        d.show();
    }

    private void caixaLista(String titulo, String mensagem, String[] itens, Escolha escolha) {
        LinearLayout raiz = baseCaixa(titulo, mensagem);
        Dialog d = novoDialogo(raiz);
        for (int i = 0; i < itens.length; i++) {
            final int qual = i;
            TextView linha = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            linha.setLayoutParams(lp);
            linha.setText(itens[i]);
            linha.setTextColor(ContextCompat.getColor(this, R.color.texto_claro));
            linha.setTextSize(14);
            linha.setBackgroundResource(R.drawable.bg_agenda_item);
            linha.setPadding(dp(14), dp(13), dp(14), dp(13));
            linha.setOnClickListener(v -> { d.dismiss(); escolha.escolher(qual); });
            raiz.addView(linha);
        }
        LinearLayout rodape = new LinearLayout(this);
        rodape.setGravity(android.view.Gravity.END);
        LinearLayout.LayoutParams lpr = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpr.topMargin = dp(14);
        rodape.setLayoutParams(lpr);
        TextView fechar = botao("Fechar", false);
        rodape.addView(fechar);
        raiz.addView(rodape);
        fechar.setOnClickListener(v -> d.dismiss());
        d.show();
    }

    private LinearLayout baseCaixa(String titulo, String mensagem) {
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackgroundResource(R.drawable.bg_dialog_panel);
        raiz.setPadding(dp(18), dp(18), dp(18), dp(18));

        TextView t = new TextView(this);
        t.setText(titulo);
        t.setTextColor(ContextCompat.getColor(this, R.color.texto_claro));
        t.setTextSize(19);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        raiz.addView(t);

        if (mensagem != null && !mensagem.isEmpty()) {
            TextView m = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            m.setLayoutParams(lp);
            m.setText(mensagem);
            m.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));
            m.setTextSize(13);
            m.setLineSpacing(dp(2), 1f);
            raiz.addView(m);
        }
        return raiz;
    }

    private TextView botao(String texto, boolean cheio) {
        TextView b = new TextView(this);
        b.setText(texto);
        b.setGravity(android.view.Gravity.CENTER);
        b.setTextSize(14);
        if (cheio) {
            b.setTypeface(b.getTypeface(), Typeface.BOLD);
            b.setTextColor(Color.parseColor("#052430"));
            b.setBackgroundResource(R.drawable.bg_pill_cyan_filled);
        } else {
            b.setTextColor(ContextCompat.getColor(this, R.color.ciano));
            b.setBackgroundResource(R.drawable.bg_pill_cyan_ghost);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(46));
        b.setLayoutParams(lp);
        b.setPadding(dp(24), 0, dp(24), 0);
        return b;
    }

    private void textoSimples(LinearLayout onde, String texto) {
        TextView v = new TextView(this);
        v.setText(texto);
        v.setTextColor(ContextCompat.getColor(this, R.color.texto_suave));
        v.setTextSize(14);
        v.setPadding(dp(4), dp(12), dp(4), dp(12));
        onde.addView(v);
    }

    private Dialog novoDialogo(View conteudo) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(conteudo);
        d.setCancelable(true);
        d.setCanceledOnTouchOutside(false);
        Window w = d.getWindow();
        if (w != null) w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        return d;
    }

    private void ajustarScroll(ScrollView s, int maxDp) {
        s.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (s.getHeight() > dp(maxDp)) {
                ViewGroup.LayoutParams lp = s.getLayoutParams();
                lp.height = dp(maxDp);
                s.setLayoutParams(lp);
            }
        });
    }

    // ==================== MENU INFERIOR ====================

    private void configurarMenuInferior() {
        View barra = findViewById(R.id.navBar);
        if (barra == null) return;
        try {
            Class<?> tipo = Class.forName("com.supermimo.app.NavBarHelper");
            Object aba = null;
            try { aba = tipo.getField("TAB_HOME").get(null); } catch (Exception ignored) { }
            for (java.lang.reflect.Constructor<?> c : tipo.getConstructors()) {
                Class<?>[] p = c.getParameterTypes();
                if (p.length != 3 || !p[0].isInstance(this) || !p[1].isInstance(barra)) continue;
                Object terceiro;
                if (p[2] == int.class) terceiro = (aba instanceof Integer) ? aba : 0;
                else if (aba != null && p[2].isInstance(aba)) terceiro = aba;
                else continue;
                c.newInstance(this, barra, terceiro);
                return;
            }
        } catch (Exception ignored) { }
    }

    // ==================== UTILITARIOS ====================

    private void abrirChat(String prompt) {
        Intent i = new Intent(this, ChatActivity.class);
        if (prompt != null && !prompt.trim().isEmpty()) i.putExtra(EXTRA_PROMPT, prompt);
        if (!iniciar(i)) aviso("Não consegui abrir a conversa agora.");
    }

    private void abrirTela(Class<?> destino) {
        if (!iniciar(new Intent(this, destino))) aviso("Não consegui abrir esta tela agora.");
    }

    private boolean iniciar(Intent i) {
        try { startActivity(i); return true; }
        catch (ActivityNotFoundException e) { return false; }
        catch (Exception e) { return false; }
    }

    private void aviso(String m) { Toast.makeText(this, m, Toast.LENGTH_LONG).show(); }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static String txt(String s) { return s == null ? "" : s.trim(); }

    private static String ou(String s, String padrao) {
        String v = txt(s);
        return v.isEmpty() ? padrao : v;
    }

    private static String maiuscula(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.substring(0, 1).toUpperCase(PT_BR) + s.substring(1);
    }
}
