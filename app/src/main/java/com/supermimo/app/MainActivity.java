package com.supermimo.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Super MiMo — Tela 1: Painel inicial.
 *
 * Cartao Radar MiMo limpo, com a legenda abaixo do titulo.
 * Compromissos com dia da semana, "acontecendo agora" e "dia todo".
 * Cada cartao do painel abre o app correspondente.
 */
public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_PROMPT = "prompt";

    private MemoryStore store;
    private EditText edtMainInput;
    private TextView txtHeroDate, txtSpaceStatus;
    private TextView txtWeatherValue, txtWeatherStatus;
    private TextView txtAgendaValue, txtAgendaStatus;
    private TextView txtRadarStatus, txtSpaceBannerSub, txtAssistantStatus;
    private View dotWeather, dotAgenda, dotRadar, dotSpace;
    private FrameLayout voiceAvatar;
    private android.widget.ImageView imgRadarGear;

    private ActivityResultLauncher<Intent> assistantLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new MemoryStore(this);
        BackupExportHelper.aoAbrir(this);
        requestAppPermissions();

        txtHeroDate = findViewById(R.id.txtHeroDate);
        txtSpaceStatus = findViewById(R.id.txtSpaceStatus);
        txtWeatherValue = findViewById(R.id.txtWeatherValue);
        txtWeatherStatus = findViewById(R.id.txtWeatherStatus);
        txtAgendaValue = findViewById(R.id.txtAgendaValue);
        txtAgendaStatus = findViewById(R.id.txtAgendaStatus);
        txtRadarStatus = findViewById(R.id.txtRadarStatus);
        txtSpaceBannerSub = findViewById(R.id.txtSpaceBannerSub);
        txtAssistantStatus = findViewById(R.id.txtAssistantStatus);
        dotWeather = findViewById(R.id.dotWeather);
        dotAgenda = findViewById(R.id.dotAgenda);
        dotRadar = findViewById(R.id.dotRadar);
        dotSpace = findViewById(R.id.dotSpace);
        voiceAvatar = findViewById(R.id.voiceAvatar);
        imgRadarGear = findViewById(R.id.imgRadarGear);
        edtMainInput = findViewById(R.id.edtMainInput);

        assistantLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK) {
                        Toast.makeText(this,
                                "Pronto! Agora é só segurar o botão ligar do seu celular.",
                                Toast.LENGTH_LONG).show();
                    } else {
                        AssistantHelper.showManualInstructions(this);
                    }
                    refreshAssistantStatus();
                });

        refreshDate();
        refreshPlace();
        refreshWeatherCard();
        refreshAgendaCard();
        refreshRadarCard();
        refreshAssistantStatus();
        refreshSpaceBanner();

        if (voiceAvatar != null) {
            voiceAvatar.setOnClickListener(v ->
                    openChat("Como você está hoje? Me dê um resumo rápido do meu dia."));
        }

        findViewById(R.id.cardWeather).setOnClickListener(v -> onWeatherTap());
        findViewById(R.id.cardAgenda).setOnClickListener(v -> onAgendaTap());
        findViewById(R.id.cardRadar).setOnClickListener(v -> onRadarTap());
        if (imgRadarGear != null) {
            imgRadarGear.setOnClickListener(v -> startActivity(
                    new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        }
        findViewById(R.id.cardAgents).setOnClickListener(v ->
                Toast.makeText(this, "Agentes chegam na próxima etapa", Toast.LENGTH_SHORT).show());
        findViewById(R.id.cardSpaces).setOnClickListener(v ->
                startActivity(new Intent(this, SpacesActivity.class)));

        View assistantChip = findViewById(R.id.chipAssistant);
        if (assistantChip != null) {
            assistantChip.setOnClickListener(v -> AssistantHelper.requestAssistantRole(this));
        }

        findViewById(R.id.mainBtnMic).setOnClickListener(v -> {
            edtMainInput.setFocusableInTouchMode(true);
            edtMainInput.requestFocus();
            edtMainInput.setSelection(edtMainInput.getText().length());
            showKeyboardWithRetry(150);
            showKeyboardWithRetry(600);
            showKeyboardWithRetry(1200);
        });
        findViewById(R.id.mainBtnSend).setOnClickListener(v -> sendFromMain());

        View navBar = findViewById(R.id.navBar);
        new NavBarHelper(this, navBar, NavBarHelper.TAB_HOME);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDate();
        refreshPlace();
        refreshWeatherCard();
        refreshAgendaCard();
        refreshRadarCard();
        refreshAssistantStatus();
        refreshSpaceBanner();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AssistantHelper.REQUEST_ASSISTANT_ROLE) {
            if (resultCode == RESULT_OK) {
                Toast.makeText(this,
                        "Pronto! O Super MiMo agora é o seu assistente digital.",
                        Toast.LENGTH_LONG).show();
            } else {
                AssistantHelper.showManualInstructions(this);
            }
            refreshAssistantStatus();
        }
    }

    // ==================== TECLADO ====================

    private void showKeyboardWithRetry(int delayMs) {
        edtMainInput.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && !isKeyboardVisible()) {
                edtMainInput.requestFocus();
                imm.showSoftInput(edtMainInput, 0);
            }
        }, delayMs);
    }

    private boolean isKeyboardVisible() {
        View content = findViewById(android.R.id.content);
        if (content == null) {
            return false;
        }
        Rect r = new Rect();
        content.getWindowVisibleDisplayFrame(r);
        int screenHeight = content.getHeight();
        return (screenHeight - r.bottom) > (screenHeight * 0.15);
    }

    // ==================== PERMISSOES ====================

    private void requestAppPermissions() {
        List<String> permissoes = new ArrayList<>();
        if (!LocationHelper.temPermissao(this)) {
            permissoes.add(Manifest.permission.ACCESS_FINE_LOCATION);
            permissoes.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!AgendaHelper.temPermissao(this)) {
            permissoes.add(Manifest.permission.READ_CALENDAR);
        }
        if (Build.VERSION.SDK_INT >= 33
                && ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            permissoes.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!permissoes.isEmpty()) {
            ActivityCompat.requestPermissions(this, permissoes.toArray(new String[0]), 1001);
        }
    }

    // ==================== DATA E LOCAL ====================

    private void refreshDate() {
        try {
            Locale ptBr = new Locale("pt", "BR");
            SimpleDateFormat fmt = new SimpleDateFormat("EEEE, dd 'de' MMMM", ptBr);
            String dia = fmt.format(new Date());
            if (!dia.isEmpty()) {
                dia = dia.substring(0, 1).toUpperCase(ptBr) + dia.substring(1);
            }
            txtHeroDate.setText(dia);
        } catch (Exception e) {
            txtHeroDate.setText("Hoje");
        }
    }

    private void refreshPlace() {
        String place = store.getPlace();
        if (place.isEmpty()) {
            txtSpaceStatus.setText("Localização ainda não autorizada");
            setDot(dotSpace, false);
        } else {
            txtSpaceStatus.setText(place);
            setDot(dotSpace, true);
        }
    }

    // ==================== CLIMA ====================

    private void refreshWeatherCard() {
        String temp = store.getWeather();
        String desc = store.getWeatherDesc();

        if (!temp.isEmpty()) {
            txtWeatherValue.setText(temp);
            txtWeatherStatus.setText(desc.isEmpty() ? "agora" : desc);
            setDot(dotWeather, true);
            return;
        }

        if (!LocationHelper.temPermissao(this)) {
            txtWeatherValue.setText("Toque para ativar");
            txtWeatherStatus.setText("preciso da sua localização");
            setDot(dotWeather, false);
            return;
        }

        txtWeatherValue.setText("Atualizando...");
        txtWeatherStatus.setText("");
        setDot(dotWeather, false);

        LocationHelper.buscarLocalizacao(this, new LocationHelper.LocationListener() {
            @Override
            public void onLocation(double latitude, double longitude, String cidade) {
                store.setLastCoords(latitude, longitude);
                if (cidade != null && !cidade.isEmpty()) {
                    store.setPlace(cidade);
                    runOnUiThread(() -> refreshPlace());
                }
                WeatherHelper.buscarClima(latitude, longitude, new WeatherHelper.WeatherListener() {
                    @Override
                    public void onWeather(String temperatura, String descricao) {
                        store.setWeather(temperatura, descricao);
                        runOnUiThread(() -> {
                            txtWeatherValue.setText(temperatura);
                            txtWeatherStatus.setText(descricao);
                            setDot(dotWeather, true);
                        });
                    }

                    @Override
                    public void onError(String erro) {
                        runOnUiThread(() -> {
                            txtWeatherValue.setText("--°");
                            txtWeatherStatus.setText("sem conexão agora");
                        });
                    }
                });
            }

            @Override
            public void onError(String erro) {
                runOnUiThread(() -> {
                    txtWeatherValue.setText("--°");
                    txtWeatherStatus.setText(erro);
                });
            }
        });
    }

    private void onWeatherTap() {
        if (!LocationHelper.temPermissao(this)) {
            ActivityCompat.requestPermissions(this, new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, 1002);
        } else {
            refreshWeatherCard();
        }
    }

    // ==================== AGENDA ====================

    private void refreshAgendaCard() {
        if (!AgendaHelper.temPermissao(this)) {
            txtAgendaValue.setText("Toque para ativar");
            txtAgendaStatus.setText("preciso ler seu calendário");
            setDot(dotAgenda, false);
            return;
        }

        AgendaHelper.ProximoResultado r = AgendaHelper.buscarProximoCompromisso(this);

        if (r.semPermissao) {
            txtAgendaValue.setText("Toque para ativar");
            txtAgendaStatus.setText("preciso ler seu calendário");
            setDot(dotAgenda, false);
            return;
        }

        if (!r.erro.isEmpty()) {
            txtAgendaValue.setText("Não consegui ler");
            txtAgendaStatus.setText("toque para tentar de novo");
            setDot(dotAgenda, false);
            return;
        }

        if (r.acontecendo != null) {
            AgendaHelper.Evento e = r.acontecendo;
            store.setNextEvent(e.titulo, "acontecendo agora", e.local, "");

            txtAgendaValue.setText(e.titulo);
            txtAgendaStatus.setText(e.descricaoQuando()
                    + (e.local.isEmpty() ? "" : " • " + e.local));
            setDot(dotAgenda, true);
            return;
        }

        if (r.proximos != null && !r.proximos.isEmpty()) {
            AgendaHelper.Evento e = r.proximos.get(0);
            store.setNextEvent(e.titulo, e.descricaoQuando(), e.local, "");

            txtAgendaValue.setText(e.titulo);
            txtAgendaStatus.setText(e.descricaoQuando()
                    + (e.local.isEmpty() ? "" : " • " + e.local));

            if (r.proximos.size() > 1) {
                int outros = r.totalProximos - 1;
                txtAgendaStatus.append("  (+" + outros + " na fila)");
            }
            setDot(dotAgenda, true);
            return;
        }

        store.setNextEvent("", "", "", "");
        txtAgendaValue.setText("Nada pela frente");
        txtAgendaStatus.setText("sua agenda está livre");
        setDot(dotAgenda, true);
    }

    private void onAgendaTap() {
        if (!AgendaHelper.temPermissao(this)) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.READ_CALENDAR}, 1003);
        } else {
            abrirAppDaAgenda();
        }
    }

    private void abrirAppDaAgenda() {
        Intent intents[] = new Intent[]{
                new Intent(Intent.ACTION_VIEW,
                        android.provider.CalendarContract.CONTENT_URI.buildUpon()
                                .appendPath("time").build()),
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
        };

        for (Intent i : intents) {
            try {
                startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }

        try {
            startActivity(new Intent(android.provider.Settings.ACTION_DATE_SETTINGS));
        } catch (Exception ignored) {
            Toast.makeText(this, "Não encontrei um app de agenda neste celular.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== RADAR MIMO ====================

    private void refreshRadarCard() {
        boolean ativo = NotificationHelper.temPermissao(this);

        if (!ativo) {
            txtRadarStatus.setText("Toque para ligar");
            setDot(dotRadar, false);
            return;
        }

        int total = NotificationHelper.contar(this);
        int sistema = NotificationHelper.contarSistema(this);

        if (total == 0) {
            txtRadarStatus.setText("Ligado — nada por aqui ainda");
            setDot(dotRadar, true);
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append(total).append(total == 1 ? " notificação" : " notificações");
        if (sistema > 0) {
            sb.append(" • ").append(sistema)
              .append(sistema == 1 ? " do sistema" : " do sistema");
        }
        txtRadarStatus.setText(sb.toString());
        setDot(dotRadar, true);
    }

    private void onRadarTap() {
        if (!NotificationHelper.temPermissao(this)) {
            DialogHelper.mostrar(this)
                    .icone(R.drawable.ic_radar)
                    .titulo("Ligar o Radar MiMo")
                    .mensagem("O Radar MiMo lê as notificações que chegam no seu celular e "
                            + "guarda um resumo delas, para eu te contar o que é importante.\n\n"
                            + "Códigos de verificação e senhas aparecem escondidos. "
                            + "Tudo fica guardado apenas no seu aparelho.")
                    .positivo("Continuar", () -> startActivity(
                            new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
                    .negativo("Agora não", null)
                    .exibir();
        } else {
            startActivity(new Intent(this, HistoryActivity.class));
        }
    }

    // ==================== ASSISTENTE E ESPACOS ====================

    private void refreshAssistantStatus() {
        if (txtAssistantStatus == null) {
            return;
        }
        boolean ativo = AssistantHelper.ehAssistentePadrao(this);
        txtAssistantStatus.setText(ativo ? "Ativado no botão ligar" : "Toque para ativar");
    }

    private void refreshSpaceBanner() {
        try {
            SpaceStore spaceStore = SpaceStore.get(this);
            MemoryStore memoria = new MemoryStore(this);
            Space ativo = spaceStore.ativo();

            int total = memoria.contarMensagens(ativo.id);

            if (txtSpaceBannerSub != null) {
                if (ativo.ehHub()) {
                    txtSpaceBannerSub.setText(total == 0
                            ? "Caixa de entrada — tudo chega por aqui"
                            : "MiMo Hub — " + total
                            + (total == 1 ? " mensagem guardada" : " mensagens guardadas"));
                } else {
                    txtSpaceBannerSub.setText("Espaço " + ativo.nome + " — " + total
                            + (total == 1 ? " mensagem guardada" : " mensagens guardadas"));
                }
            }
        } catch (Exception ignored) {
        }
    }

    // ==================== UTILITARIOS ====================

    private void setDot(View dot, boolean online) {
        if (dot != null) {
            dot.setBackgroundResource(online ? R.drawable.bg_dot_green : R.drawable.bg_dot_gray);
        }
    }

    private void sendFromMain() {
        String text = edtMainInput.getText().toString().trim();
        edtMainInput.setText("");
        openChat(text.isEmpty() ? null : text);
    }

    private void openChat(String prompt) {
        Intent i = new Intent(this, ChatActivity.class);
        if (prompt != null && !prompt.isEmpty()) {
            i.putExtra(EXTRA_PROMPT, prompt);
        }
        startActivity(i);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }
}
