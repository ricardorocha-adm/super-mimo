package com.supermimo.app;

import android.content.Intent;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.ScaleAnimation;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Tela principal do Super MiMo — identidade Blue Dark.
 * Layout original preservado. Historico na barra lateral (versao blindada:
 * nada aqui consegue fechar o app). Ciclo completo de foco, voz masculina
 * natural, busca global e linha do tempo.
 */
public class MainActivity extends AppCompatActivity {

    private MemoryStore store;
    private MiMoApi api;
    private MiMoVoiceApi voiceApi;
    private GoogleCloudVoiceApi googleCloudVoice;
    private ChatAdapter adapter;
    private RecyclerView chatList;
    private ScrollView mainScroll;
    private EditText edtMessage;
    private TextView txtTyping;
    private TextView txtGreeting;
    private TextView txtSubtitle;
    private TextView txtStatusPill;
    private View viewStatusDot;
    private ImageButton btnSound;
    private TextToSpeech tts;
    private MediaPlayer mediaPlayer;
    private boolean ttsReady = false;
    private boolean waiting = false;
    private boolean avisoVozMostrado = false;

    // Barra lateral de historico (toda protegida contra erros!)
    private View sidebarScrim;
    private LinearLayout sidebarPanel;
    private LinearLayout sidebarList;
    private TextView sidebarSub;
    private boolean sidebarOpen = false;
    private boolean sidebarOk = false;
    private float edgeDownX, edgeDownY;

    private ActivityResultLauncher<Intent> speechLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new MemoryStore(this);
        api = new MiMoApi();
        voiceApi = new MiMoVoiceApi();
        googleCloudVoice = new GoogleCloudVoiceApi();

        chatList = findViewById(R.id.chatList);
        mainScroll = findViewById(R.id.mainScroll);
        edtMessage = findViewById(R.id.edtMessage);
        txtTyping = findViewById(R.id.txtTyping);
        txtGreeting = findViewById(R.id.txtGreeting);
        txtSubtitle = findViewById(R.id.txtSubtitle);
        txtStatusPill = findViewById(R.id.txtStatusPill);
        viewStatusDot = findViewById(R.id.viewStatusDot);
        btnSound = findViewById(R.id.btnSound);
        ImageButton btnSettings = findViewById(R.id.btnSettings);
        ImageButton btnSend = findViewById(R.id.btnSend);
        ImageButton btnMic = findViewById(R.id.btnMic);
        ImageButton btnSearch = findViewById(R.id.btnSearch);
        ImageButton btnCamera = findViewById(R.id.btnCamera);
        ImageButton btnAttach = findViewById(R.id.btnAttach);

        TextView chipOrganize = findViewById(R.id.chipOrganize);
        TextView chipApps = findViewById(R.id.chipApps);
        TextView chipChat = findViewById(R.id.chipChat);
        TextView chipFiles = findViewById(R.id.chipFiles);
        TextView btnCheck1 = findViewById(R.id.btnCheck1);
        TextView tabHome = findViewById(R.id.tabHome);
        TextView tabAgents = findViewById(R.id.tabAgents);
        TextView tabHistory = findViewById(R.id.tabHistory);
        TextView tabSpaces = findViewById(R.id.tabSpaces);

        // ---------- Saudacao dinamica ----------
        updateGreeting();

        // ---------- Mascote com respiracao suave ----------
        startMascotPulse();

        // ---------- Pilula de status ----------
        updateStatusPill();

        // ---------- Lista de conversa ----------
        adapter = new ChatAdapter();
        chatList.setLayoutManager(new LinearLayoutManager(this));
        chatList.setAdapter(adapter);

        adapter.setMessages(store.loadChat());
        if (adapter.getMessages().isEmpty()) {
            addWelcomeMessage();
        }

        // ---------- Voz local (reserva) ----------
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("pt", "BR"));
                ttsReady = (result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED);
                if (ttsReady) {
                    tts.setSpeechRate(1.0f);
                    tts.setPitch(1.0f);
                }
            }
        });

        // ---------- Botao de som ----------
        updateSoundIcon();
        btnSound.setOnClickListener(v -> {
            boolean newState = !store.isSoundOn();
            store.setSoundOn(newState);
            updateSoundIcon();
            if (!newState) {
                stopSpeaking();
            }
            Toast.makeText(this,
                    newState ? "Voz do Mimo ativada 🔊" : "Voz do Mimo desativada 🔇",
                    Toast.LENGTH_SHORT).show();
        });

        // ---------- Ajustes e busca ----------
        btnSettings.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        btnSearch.setOnClickListener(v ->
                startActivity(new Intent(this, SearchActivity.class)));

        // ---------- Camera e anexo ----------
        btnCamera.setOnClickListener(v ->
                Toast.makeText(this, "Câmera com visão chega no Pacote 3 📷", Toast.LENGTH_SHORT).show());
        btnAttach.setOnClickListener(v ->
                Toast.makeText(this, "Anexos chegam no Pacote 3 📎", Toast.LENGTH_SHORT).show());

        // ---------- Quick Actions ----------
        chipOrganize.setOnClickListener(v -> sendQuickPrompt(
                "Organize meu dia: sugira uma priorização inteligente para hoje."));
        chipApps.setOnClickListener(v -> sendQuickPrompt(
                "Quais aplicativos você pode me ajudar a usar no meu celular?"));
        chipChat.setOnClickListener(v -> {
            focusInput(true);
            Toast.makeText(this, "Pode falar comigo 💬", Toast.LENGTH_SHORT).show();
        });
        chipFiles.setOnClickListener(v -> sendQuickPrompt(
                "Como você pode me ajudar a encontrar arquivos no celular?"));
        btnCheck1.setOnClickListener(v -> sendQuickPrompt(
                "Me dê um resumo do que conversamos e do que tenho pendente."));

        // ---------- Barra inferior (original!) ----------
        tabHome.setOnClickListener(v -> scrollToBottom());
        tabAgents.setOnClickListener(v ->
                Toast.makeText(this, "Biblioteca de Agentes chega no Pacote 5 🤖", Toast.LENGTH_SHORT).show());
        tabHistory.setOnClickListener(v -> openSidebar());
        tabSpaces.setOnClickListener(v ->
                Toast.makeText(this, "Espaços de trabalho chegam já já 🗂", Toast.LENGTH_SHORT).show());

        // ---------- Barra lateral de historico (protegida!) ----------
        try {
            setupSidebar();
            sidebarOk = true;
        } catch (Exception e) {
            sidebarOk = false;
            Toast.makeText(this,
                    "Não consegui abrir o histórico lateral desta vez 😅",
                    Toast.LENGTH_LONG).show();
        }

        // ---------- Enviar mensagem ----------
        btnSend.setOnClickListener(v -> sendMessage());

        // ---------- Microfone ----------
        speechLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        ArrayList<String> texts = result.getData()
                                .getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                        if (texts != null && !texts.isEmpty()) {
                            edtMessage.setText(texts.get(0));
                            sendMessage();
                        }
                    }
                });

        btnMic.setOnClickListener(v -> startVoiceInput());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatusPill();
        updateSoundIcon();
        updateGreeting();
    }

    @Override
    public void onBackPressed() {
        if (sidebarOpen) {
            closeSidebar();
        } else {
            super.onBackPressed();
        }
    }

    // ==================== BARRA LATERAL DE HISTORICO (BLINDADA) ====================

    // Cor segura: se a cor nao existir, usa um padrao — NUNCA fecha o app!
    private int safeColor(int colorId, int fallback) {
        try {
            return ContextCompat.getColor(this, colorId);
        } catch (Exception e) {
            return fallback;
        }
    }

    // Fundo "clicavel" seguro: usa o do tema, se existir — senao fica sem!
    private void applySelectable(View v) {
        try {
            TypedValueCompat out = new TypedValueCompat();
            boolean found = getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out.value, true);
            if (found && out.value.resourceId != 0) {
                v.setBackgroundResource(out.value.resourceId);
            }
        } catch (Exception ignored) {
            // Sem efeitinho de toque, tudo bem! O importante e o app abrir! 💙
        }
    }

    private static class TypedValueCompat {
        final android.util.TypedValue value = new android.util.TypedValue();
    }

    private void setupSidebar() {
        int panelWidth = dp(300);
        int pad = dp(20);
        float r = dp(28);

        int cSurface = safeColor(R.color.surface_dark, 0xFF121A2E);
        int cCiano = safeColor(R.color.ciano, 0xFF00C2FF);
        int cAzul = safeColor(R.color.azul, 0xFF2F7BFF);
        int cTextoClaro = safeColor(R.color.texto_claro, 0xFFF0F4FF);
        int cTextoSuave = safeColor(R.color.texto_suave, 0xFF8A94AD);

        // Fundo escurecido (clique fecha)
        sidebarScrim = new View(this);
        sidebarScrim.setBackgroundColor(0x99000000);
        sidebarScrim.setAlpha(0f);
        sidebarScrim.setVisibility(View.GONE);
        sidebarScrim.setOnClickListener(v -> closeSidebar());
        addContentView(sidebarScrim, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Painel lateral
        sidebarPanel = new LinearLayout(this);
        sidebarPanel.setOrientation(LinearLayout.VERTICAL);
        sidebarPanel.setFitsSystemWindows(true);
        sidebarPanel.setPadding(pad, dp(28), pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(cSurface);
        bg.setCornerRadii(new float[]{0, 0, r, r, r, r, 0, 0});
        sidebarPanel.setBackground(bg);
        sidebarPanel.setVisibility(View.GONE);

        TextView title = new TextView(this);
        title.setText("🕘 Histórico");
        title.setTextColor(cCiano);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        sidebarPanel.addView(title);

        sidebarSub = new TextView(this);
        sidebarSub.setText("Nossas conversas com o Mimo 💙");
        sidebarSub.setTextColor(cTextoSuave);
        sidebarSub.setTextSize(13);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(14);
        sidebarPanel.addView(sidebarSub, subLp);

        ScrollView scroll = new ScrollView(this);
        sidebarList = new LinearLayout(this);
        sidebarList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(sidebarList);
        sidebarPanel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView btnFull = new TextView(this);
        btnFull.setText("🕘  Ver linha do tempo completa →");
        btnFull.setTextColor(cAzul);
        btnFull.setTextSize(14);
        btnFull.setTypeface(null, Typeface.BOLD);
        btnFull.setPadding(dp(10), dp(14), dp(10), dp(6));
        applySelectable(btnFull);
        btnFull.setOnClickListener(v -> {
            closeSidebar();
            startActivity(new Intent(this, HistoryActivity.class));
        });
        sidebarPanel.addView(btnFull);

        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(
                panelWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
        addContentView(sidebarPanel, panelLp);
    }

    private void openSidebar() {
        if (!sidebarOk) {
            Toast.makeText(this,
                    "Histórico lateral indisponível 😅 Toque em 🔍 para buscar!",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (sidebarOpen) {
            return;
        }
        try {
            populateHistory();
            hideKeyboard();
            sidebarScrim.setVisibility(View.VISIBLE);
            sidebarScrim.animate().alpha(1f).setDuration(200).start();
            sidebarPanel.setVisibility(View.VISIBLE);
            sidebarPanel.setTranslationX(-dp(310));
            sidebarPanel.animate().translationX(0f).setDuration(250).start();
            sidebarOpen = true;
        } catch (Exception e) {
            sidebarOpen = false;
            sidebarScrim.setVisibility(View.GONE);
            sidebarPanel.setVisibility(View.GONE);
            Toast.makeText(this, "Não consegui abrir o histórico agora 😅", Toast.LENGTH_LONG).show();
        }
    }

    private void closeSidebar() {
        if (!sidebarOpen) {
            return;
        }
        try {
            sidebarScrim.animate().alpha(0f).setDuration(200)
                    .withEndAction(() -> sidebarScrim.setVisibility(View.GONE)).start();
            sidebarPanel.animate().translationX(-dp(310)).setDuration(250)
                    .withEndAction(() -> sidebarPanel.setVisibility(View.GONE)).start();
        } catch (Exception ignored) {
        }
        sidebarOpen = false;
    }

    private void populateHistory() {
        sidebarList.removeAllViews();
        List<MemoryStore.ChatMessage> msgs = store.loadChat();

        int cTextoClaro = safeColor(R.color.texto_claro, 0xFFF0F4FF);
        int cTextoSuave = safeColor(R.color.texto_suave, 0xFF8A94AD);

        if (msgs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Nenhuma conversa ainda 💙\nVolte ao início e vamos começar!");
            empty.setTextColor(cTextoSuave);
            empty.setTextSize(14);
            empty.setPadding(dp(10), dp(12), dp(10), 0);
            sidebarList.addView(empty);
            sidebarSub.setText("Nossas conversas com o Mimo 💙");
            return;
        }

        sidebarSub.setText("💬 " + msgs.size() + " mensagens • mais recentes primeiro");

        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM • HH:mm", new Locale("pt", "BR"));

        int start = Math.max(0, msgs.size() - 40);
        for (int i = msgs.size() - 1; i >= start; i--) {
            MemoryStore.ChatMessage m = msgs.get(i);
            boolean isUser = "user".equals(m.role);

            TextView item = new TextView(this);
            String who = isUser ? "💙 Você" : "🤖 Mimo";
            String when = m.timestamp > 0 ? " • " + fmt.format(new Date(m.timestamp)) : "";
            item.setText(who + when + "\n" + m.text);
            item.setTextColor(cTextoClaro);
            item.setTextSize(13);
            item.setMaxLines(3);
            item.setEllipsize(android.text.TextUtils.TruncateAt.END);
            int p = dp(10);
            item.setPadding(p, p, p, p);
            applySelectable(item);

            final MemoryStore.ChatMessage msg = m;
            item.setOnClickListener(v -> showSidebarMessage(msg));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            sidebarList.addView(item, lp);
        }
    }

    private void showSidebarMessage(MemoryStore.ChatMessage m) {
        try {
            boolean isUser = "user".equals(m.role);
            String when = "";
            if (m.timestamp > 0) {
                SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", new Locale("pt", "BR"));
                when = "\n\n🕘 " + fmt.format(new Date(m.timestamp));
            }
            new AlertDialog.Builder(this)
                    .setTitle(isUser ? "Você 💙" : "Mimo 🤖")
                    .setMessage(m.text + when)
                    .setPositiveButton("Fechar", null)
                    .show();
        } catch (Exception e) {
            Toast.makeText(this, "Não consegui abrir essa mensagem 😅", Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            View v = getCurrentFocus();
            if (imm != null && v != null) {
                imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            }
        } catch (Exception ignored) {
        }
    }

    // ---------- Deslizar da borda esquerda abre o historico (protegido!) ----------
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        try {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                edgeDownX = ev.getX();
                edgeDownY = ev.getY();
            } else if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                float dx = ev.getX() - edgeDownX;
                float dy = Math.abs(ev.getY() - edgeDownY);
                if (sidebarOk && !sidebarOpen && edgeDownX < dp(40) && dx > dp(80) && dy < dp(60)) {
                    openSidebar();
                    return true;
                }
            }
        } catch (Exception ignored) {
            // Gesto nunca vai derrubar o app! 💙
        }
        return super.dispatchTouchEvent(ev);
    }

    // ==================== FIM DA BARRA LATERAL ====================

    // ---------- Boas-vindas ----------
    private void addWelcomeMessage() {
        String welcome = "Olá, Ricardo! 💙 Eu sou o Mimo, seu assistente pessoal. "
                + "Pode perguntar qualquer coisa, mandar uma tarefa ou só bater um papo. "
                + "Para me deixar do seu jeito, toque na engrenagem lá em cima e me conte sobre você!";
        adapter.addMessage(new MemoryStore.ChatMessage("assistant", welcome));
        store.saveChat(adapter.getMessages());
    }

    // ---------- Saudacao dinamica ----------
    private void updateGreeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String greeting;
        if (hour >= 5 && hour < 12) {
            greeting = "Bom dia";
        } else if (hour >= 12 && hour < 18) {
            greeting = "Boa tarde";
        } else {
            greeting = "Boa noite";
        }
        String name = extractName();
        if (name.isEmpty()) {
            txtGreeting.setText(greeting + " 👋");
            txtSubtitle.setText("Como posso ajudar você hoje?");
        } else {
            txtGreeting.setText(greeting + ", " + name);
            txtSubtitle.setText("Como posso ajudar você, " + name + "?");
        }
    }

    private String extractName() {
        String profile = store.getProfile();
        if (profile.isEmpty()) {
            return "";
        }
        try {
            String lower = profile.toLowerCase();
            int idx = lower.indexOf("me chamo ");
            if (idx >= 0) {
                String rest = profile.substring(idx + 9).trim();
                StringBuilder name = new StringBuilder();
                for (char c : rest.toCharArray()) {
                    if (Character.isLetter(c) || c == 'ã' || c == 'é' || c == 'í' || c == 'ó' || c == 'ú' || c == 'â' || c == 'ê' || c == 'ô') {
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
        return "";
    }

    // ---------- Mascote com respiracao suave ----------
    private void startMascotPulse() {
        View mascot = findViewById(R.id.imgMascot);
        AnimationSet set = new AnimationSet(true);

        ScaleAnimation scale = new ScaleAnimation(
                1.0f, 1.05f, 1.0f, 1.05f,
                Animation.RELATIVE_TO_SELF, 0.5f,
                Animation.RELATIVE_TO_SELF, 0.5f);
        scale.setDuration(1800);
        scale.setRepeatMode(Animation.REVERSE);
        scale.setRepeatCount(Animation.INFINITE);

        AlphaAnimation alpha = new AlphaAnimation(0.92f, 1.0f);
        alpha.setDuration(1800);
        alpha.setRepeatMode(Animation.REVERSE);
        alpha.setRepeatCount(Animation.INFINITE);

        set.addAnimation(scale);
        set.addAnimation(alpha);
        mascot.startAnimation(set);
    }

    // ---------- Pilula de status ----------
    private void updateStatusPill() {
        boolean online = isOnline();
        if (online) {
            viewStatusDot.setBackgroundResource(R.drawable.bg_dot_green);
            txtStatusPill.setText("Mimo • Conectado ao Xiaomi 17 Ultra");
        } else {
            viewStatusDot.setBackgroundResource(R.drawable.bg_dot_gray);
            txtStatusPill.setText("Mimo • Sem internet • Funções locais");
        }
    }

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

    // ---------- Foco automatico A PROVA DE HYPEROS ----------
    private void focusInput(boolean showKeyboard) {
        edtMessage.setFocusableInTouchMode(true);
        edtMessage.requestFocus();
        edtMessage.setSelection(edtMessage.getText().length());
        if (showKeyboard) {
            edtMessage.setShowSoftInputOnFocus(true);
            showKeyboardWithRetry(300);
            showKeyboardWithRetry(900);
            showKeyboardWithRetry(1500);
        }
    }

    private void showKeyboardWithRetry(int delayMs) {
        edtMessage.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm == null) {
                return;
            }
            if (!isKeyboardVisible()) {
                edtMessage.requestFocus();
                imm.showSoftInput(edtMessage, 0);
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

    // ---------- Envio de mensagem ----------
    private void sendMessage() {
        String text = edtMessage.getText().toString().trim();
        if (text.isEmpty() || waiting) {
            return;
        }

        if (!store.hasApiKey()) {
            Toast.makeText(this,
                    "Configure sua chave da API nos Ajustes ⚙️",
                    Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }

        edtMessage.setText("");
        adapter.addMessage(new MemoryStore.ChatMessage("user", text));
        store.saveChat(adapter.getMessages());
        scrollToBottom();

        focusInput(true);

        waiting = true;
        txtTyping.setVisibility(View.VISIBLE);
        txtSubtitle.setText("Pensando... 💭");
        scrollToBottom();

        api.sendMessage(store.getApiKey(), buildSystemPrompt(),
                adapter.getMessages(), new MiMoApi.Listener() {
                    @Override
                    public void onSuccess(String answer) {
                        runOnUiThread(() -> {
                            waiting = false;
                            txtTyping.setVisibility(View.GONE);
                            updateGreeting();
                            adapter.addMessage(new MemoryStore.ChatMessage("assistant", answer));
                            store.saveChat(adapter.getMessages());
                            scrollToBottom();
                            speak(answer);
                            focusInput(true);
                        });
                    }

                    @Override
                    public void onError(String error) {
                        runOnUiThread(() -> {
                            waiting = false;
                            txtTyping.setVisibility(View.GONE);
                            updateGreeting();
                            adapter.addMessage(new MemoryStore.ChatMessage("assistant",
                                    "⚠️ " + error));
                            scrollToBottom();
                            focusInput(true);
                        });
                    }
                });
    }

    private void sendQuickPrompt(String prompt) {
        edtMessage.setText(prompt);
        sendMessage();
    }

    // ---------- Personalidade: o carinhoso Mimo ----------
    private String buildSystemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("Seu nome e Mimo (carinhosamente). Voce e o assistente pessoal do app Super MiMo, ")
          .append("criado para ser prestativo, elegante, direto e caloroso — no melhor estilo da Xiaomi. ")
          .append("Responda sempre em portugues do Brasil, de forma clara e objetiva, com simpatia e naturalidade. ")
          .append("Use seu proprio nome 'Mimo' ao se referir a si mesmo. ")
          .append("Quando pedirem uma acao no celular que voce ainda nao executa, ")
          .append("explique com simpatia que essa funcao chegara em breve numa atualizacao.");

        String profile = store.getProfile();
        if (!profile.isEmpty()) {
            sb.append("\n\nSobre o usuario (siga sempre): ").append(profile);
        }

        String memory = store.getMemory();
        if (!memory.isEmpty()) {
            sb.append("\n\nMemorias e preferencias do usuario: ").append(memory);
        }

        return sb.toString();
    }

    // ---------- Resposta falada ----------
    private void speak(String text) {
        if (!store.isSoundOn()) {
            return;
        }

        String toSpeak = text;
        if (toSpeak.length() > 900) {
            toSpeak = toSpeak.substring(0, 900);
        }

        String mode = store.getVoiceMode();
        if ("gcloud".equals(mode) && isOnline() && store.hasGoogleCloudKey()) {
            speakWithGoogleCloud(toSpeak);
        } else if ("mimo".equals(mode) && isOnline() && store.hasApiKey()) {
            speakWithMiMoVoice(toSpeak);
        } else {
            speakWithGoogle(toSpeak);
        }
    }

    // ---------- Voz masculina natural do Google Cloud ----------
    private void speakWithGoogleCloud(String text) {
        String clean = text.replaceAll("[*_#`]", "");
        googleCloudVoice.synthesize(store.getGoogleCloudKey(), clean,
                store.getGoogleCloudVoice(), new GoogleCloudVoiceApi.VoiceListener() {
                    @Override
                    public void onSuccess(byte[] audioBytes) {
                        runOnUiThread(() -> playAudioBytes(audioBytes, "mp3"));
                    }

                    @Override
                    public void onError(String error) {
                        if (!avisoVozMostrado) {
                            avisoVozMostrado = true;
                            runOnUiThread(() -> Toast.makeText(MainActivity.this,
                                    "Voz Google Cloud falhou — usando reserva. Veja o motivo em Ajustes → Testar voz.",
                                    Toast.LENGTH_LONG).show());
                        }
                        runOnUiThread(() -> {
                            if (store.hasApiKey() && isOnline()) {
                                speakWithMiMoVoice(text);
                            } else {
                                speakWithGoogle(text);
                            }
                        });
                    }
                });
    }

    private void speakWithMiMoVoice(String text) {
        String clean = text.replaceAll("[*_#`]", "");
        String voiceId = store.getVoiceId();
        voiceApi.synthesize(store.getApiKey(), clean, voiceId, new MiMoVoiceApi.VoiceListener() {
            @Override
            public void onSuccess(byte[] audioBytes) {
                runOnUiThread(() -> playAudioBytes(audioBytes, "wav"));
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> speakWithGoogle(text));
            }
        });
    }

    private void playAudioBytes(byte[] audioBytes, String extension) {
        try {
            stopSpeaking();

            File temp = new File(getCacheDir(), "mimo_voice." + extension);
            FileOutputStream fos = new FileOutputStream(temp);
            fos.write(audioBytes);
            fos.close();

            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(temp.getAbsolutePath());
            mediaPlayer.prepare();
            mediaPlayer.start();
            mediaPlayer.setOnCompletionListener(mp -> stopSpeaking());
        } catch (Exception e) {
            speakWithGoogle("Não consegui tocar o áudio agora, pode me perguntar de novo?");
        }
    }

    // ---------- Voz do Google local ----------
    private void speakWithGoogle(String text) {
        if (ttsReady && tts != null) {
            if (store.isGoogleMaleVoice()) {
                tts.setPitch(0.85f);
            } else {
                tts.setPitch(1.0f);
            }
            tts.setSpeechRate(1.0f);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mimo_reply");
        }
    }

    private void stopSpeaking() {
        try {
            if (mediaPlayer != null) {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
                mediaPlayer = null;
            }
        } catch (Exception ignored) {
        }
        try {
            if (tts != null) {
                tts.stop();
            }
        } catch (Exception ignored) {
        }
    }

    private void updateSoundIcon() {
        if (store.isSoundOn()) {
            btnSound.setImageResource(R.drawable.ic_sound_on);
            btnSound.setAlpha(1.0f);
        } else {
            btnSound.setImageResource(R.drawable.ic_sound_off);
            btnSound.setAlpha(0.6f);
        }
    }

    // ---------- Entrada por voz ----------
    private void startVoiceInput() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale com o Mimo");
            speechLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this,
                    "Reconhecimento de voz não disponível neste aparelho.",
                    Toast.LENGTH_LONG).show();
        }
    }

    // ---------- Rolagem automatica ----------
    private void scrollToBottom() {
        chatList.post(() -> {
            int count = adapter.getItemCount();
            if (count > 0) {
                chatList.scrollToPosition(count - 1);
            }
        });
        if (mainScroll != null) {
            mainScroll.post(() -> mainScroll.fullScroll(View.FOCUS_DOWN));
            mainScroll.postDelayed(() -> mainScroll.fullScroll(View.FOCUS_DOWN), 250);
            mainScroll.postDelayed(() -> mainScroll.fullScroll(View.FOCUS_DOWN), 600);
        }
    }

    @Override
    protected void onDestroy() {
        stopSpeaking();
        if (tts != null) {
            tts.shutdown();
        }
        super.onDestroy();
    }
}
